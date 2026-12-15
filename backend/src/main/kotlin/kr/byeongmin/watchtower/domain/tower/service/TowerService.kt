package kr.byeongmin.watchtower.domain.tower.service

import kr.byeongmin.watchtower.domain.member.accessor.MemberAccessor
import kr.byeongmin.watchtower.domain.member.entity.Member
import kr.byeongmin.watchtower.domain.tower.accessor.DetectionConditionAccessor
import kr.byeongmin.watchtower.domain.tower.accessor.TowerAccessor
import kr.byeongmin.watchtower.domain.tower.accessor.TowerSnapshotAccessor
import kr.byeongmin.watchtower.domain.tower.dto.DetectionConditionResponseDto
import kr.byeongmin.watchtower.domain.tower.dto.TowerCreateRequestDto
import kr.byeongmin.watchtower.domain.tower.dto.TowerResponseDto
import kr.byeongmin.watchtower.domain.tower.dto.TowerSnapshotResponseDto
import kr.byeongmin.watchtower.domain.tower.dto.TowerUpdateRequestDto
import kr.byeongmin.watchtower.domain.tower.entity.Tower
import kr.byeongmin.watchtower.domain.tower.policy.TowerPolicy
import kr.byeongmin.watchtower.domain.tower.vo.TowerUrl
import kr.byeongmin.watchtower.global.config.TimeProvider
import kr.byeongmin.watchtower.global.entity.persistedId
import kr.byeongmin.watchtower.global.port.dns.DnsResolver
import kr.byeongmin.watchtower.global.port.favicon.FaviconProvider
import kr.byeongmin.watchtower.global.port.storage.ObjectStorage
import kr.byeongmin.watchtower.global.utils.getOrThrowNotFound
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.server.ResponseStatusException

/**
 * 특정 사이트 공격이 될수도 있으니 요청은 스케줄러에게 맡기고 유저는 스케줄러에 만족하도록 상태만 바꿔주도록 설계해야함
 */
@Service
class TowerService(
    private val towerAccessor: TowerAccessor,
    private val detectionConditionAccessor: DetectionConditionAccessor,
    private val towerSnapshotAccessor: TowerSnapshotAccessor,
    private val memberAccessor: MemberAccessor,
    private val faviconProvider: FaviconProvider,
    private val dnsResolver: DnsResolver,
    private val crawlRequestProducerService: CrawlRequestProducerService,
    private val objectStorage: ObjectStorage,
    private val timeProvider: TimeProvider,
) {
    @Transactional
    fun createTower(memberId: Long, towerCreateRequestDto: TowerCreateRequestDto) {
        // 외부 크롤러는 이 검사에 절대 의지하지 말고 매번 요청마다 검사->요청 단계를 밟아야함
        validateIsExternalIp(towerCreateRequestDto.url)

        // 동시성 이슈로 한도가 초과될수도 있어서 락을 검
        val member = memberAccessor.getMemberForUpdate(memberId)

        val newTower = towerCreateRequestDto.to(member)

        val detectionConditions = towerCreateRequestDto.conditions.map { it.to(newTower) }
        newTower.throwIfNothingToDetect()
        newTower.throwIfTextChangeWithKeywords()
        checkIsTowerQuotaExceeded(memberId, member)
        throwIfCreationLimitExceeded(memberId)
        newTower.throwIfConditionQuotaExceeded()

        faviconProvider.findUrl(newTower.url.value)?.let {
            newTower.faviconUrl = it
        }

        val savedTower = towerAccessor.saveTower(
            tower = newTower,
            conditions = detectionConditions,
        )

        // 첫 크롤링 요청을 큐에 넣지 못하면 예외로 트랜잭션을 롤백해 타워 등록도 취소함
        sendCrawlRequest(savedTower, member)
    }

    private fun sendCrawlRequest(tower: Tower, triggeredBy: Member) {
        crawlRequestProducerService.requestCrawls(listOf(tower), triggeredBy)
    }

    private fun validateIsExternalIp(towerUrl: TowerUrl) {
        towerUrl.validateIsExternalIp(dnsResolver)
    }

    private fun checkIsTowerQuotaExceeded(memberId: Long, member: Member) {
        val creatorTowerCount = towerAccessor.countOwnedTowers(memberId)
        if (!member.isTowerAddable(creatorTowerCount)) {
            throw ResponseStatusException(HttpStatus.CONFLICT, "등록할 수 있는 타워 수를 넘었어요.")
        }
    }

    private fun throwIfCreationLimitExceeded(memberId: Long) {
        if (!towerAccessor.isWithinCreationLimit(memberId)) {
            throw ResponseStatusException(
                HttpStatus.TOO_MANY_REQUESTS,
                "타워는 ${TowerPolicy.CREATION_LIMIT_PERIOD.toHours()}시간에 " +
                    "${TowerPolicy.MAX_CREATION_QUANTITY_PER_PERIOD}개까지 등록할 수 있어요. 나중에 다시 등록해 주세요.",
            )
        }
    }

    @Transactional(readOnly = true)
    fun getTower(memberId: Long, towerId: Long): TowerResponseDto {
        val existTower = towerAccessor.getOwnedTower(towerId = towerId, memberId = memberId)

        return toTowerResponse(existTower)
    }

    @Transactional
    fun updateTower(memberId: Long, towerId: Long, towerUpdateRequestDto: TowerUpdateRequestDto): TowerResponseDto {
        val existTower = towerAccessor.getOwnedTowerForUpdate(towerId = towerId, memberId = memberId)

        existTower.throwIfNotMemberChangeable()
        existTower.name = towerUpdateRequestDto.name
        existTower.fetchInterval = towerUpdateRequestDto.fetchInterval
        existTower.includeInStat = towerUpdateRequestDto.includeInStat
        existTower.detectTextChange = towerUpdateRequestDto.detectTextChange
        existTower.detectImageChange = towerUpdateRequestDto.detectImageChange
        existTower.ignoreDateTime = towerUpdateRequestDto.ignoreDateTime
        existTower.changeDetectionAreaSelector(towerUpdateRequestDto.detectionAreaSelector)

        existTower.deleteConditions()
        val newConditions = towerUpdateRequestDto.conditions.map { it.to(existTower) }
        existTower.throwIfNothingToDetect()
        existTower.throwIfTextChangeWithKeywords()
        existTower.throwIfConditionQuotaExceeded()
        detectionConditionAccessor.saveAll(newConditions)

        return toTowerResponse(existTower)
    }

    private fun toTowerResponse(tower: Tower): TowerResponseDto {
        val latestAiSummary = towerSnapshotAccessor.findLatestChangeAiSummary(tower.persistedId)
        return TowerResponseDto.from(tower, latestAiSummary)
    }

    @Transactional
    fun deleteTower(memberId: Long, towerId: Long) {
        val existTower = towerAccessor.getOwnedTower(towerId = towerId, memberId = memberId)
        existTower.delete()
    }

    /** 같은 타워를 동시에 재시도해 크롤링 요청이 두 번 들어가지 않도록 락을 검. 큐에 넣지 못하면 롤백되어 실패 상태로 남음 */
    @Transactional
    fun retryCrawl(memberId: Long, towerId: Long): TowerResponseDto {
        val existTower = towerAccessor.getOwnedTowerForUpdate(towerId = towerId, memberId = memberId)

        existTower.markCrawlRetryRequested(timeProvider.now())
        sendCrawlRequest(existTower, existTower.createdBy)

        return toTowerResponse(existTower)
    }

    @Transactional
    fun pauseTower(memberId: Long, towerId: Long): TowerResponseDto {
        val existTower = towerAccessor.getOwnedTowerForUpdate(towerId = towerId, memberId = memberId)

        existTower.pause()

        return toTowerResponse(existTower)
    }

    @Transactional
    fun resumeTower(memberId: Long, towerId: Long): TowerResponseDto {
        val existTower = towerAccessor.getOwnedTowerForUpdate(towerId = towerId, memberId = memberId)

        existTower.resume()

        return toTowerResponse(existTower)
    }

    @Transactional(readOnly = true)
    fun getDetectionConditions(memberId: Long, towerId: Long): List<DetectionConditionResponseDto> {
        val existCondition = detectionConditionAccessor.getOwnedDetectionConditions(
            towerId = towerId,
            memberId = memberId,
        )

        return existCondition.map { DetectionConditionResponseDto.from(it) }
    }

    @Transactional(readOnly = true)
    fun getTowerChangedSnapshots(memberId: Long, towerId: Long): List<TowerSnapshotResponseDto> {
        val tower = towerAccessor.getOwnedTower(towerId, memberId)
        val snapshots = towerSnapshotAccessor.findChangedSnapshots(tower)

        return snapshots.map { TowerSnapshotResponseDto.from(it) }
    }

    @Transactional(readOnly = true)
    fun getCurrentHighlightedScreenshotBytes(memberId: Long, towerId: Long, snapshotId: Long): ByteArray {
        val tower = towerAccessor.getOwnedTower(towerId, memberId)
        val snapshot = towerSnapshotAccessor.getSnapshot(tower, snapshotId)
        val objectName = snapshot.currentHighlightedScreenshotObjectName
            .getOrThrowNotFound("변화를 표시한 스크린샷이 없어요.")

        return objectStorage.getObject(objectName)
    }

    @Transactional(readOnly = true)
    fun getPreviousHighlightedScreenshotBytes(memberId: Long, towerId: Long, snapshotId: Long): ByteArray {
        val tower = towerAccessor.getOwnedTower(towerId, memberId)
        val snapshot = towerSnapshotAccessor.getSnapshot(tower, snapshotId)
        val objectName = snapshot.previousHighlightedScreenshotObjectName
            .getOrThrowNotFound("사라진 곳을 표시한 스크린샷이 없어요.")

        return objectStorage.getObject(objectName)
    }
}
