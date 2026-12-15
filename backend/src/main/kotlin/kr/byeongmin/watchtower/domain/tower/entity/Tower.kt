package kr.byeongmin.watchtower.domain.tower.entity

import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.FetchType
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.ManyToOne
import jakarta.persistence.OneToMany
import jakarta.persistence.SequenceGenerator
import kr.byeongmin.watchtower.domain.member.entity.Member
import kr.byeongmin.watchtower.domain.tower.enums.CrawlerResultCode
import kr.byeongmin.watchtower.domain.tower.enums.TowerStatus
import kr.byeongmin.watchtower.domain.tower.policy.TowerPolicy
import kr.byeongmin.watchtower.domain.tower.vo.CssSelector
import kr.byeongmin.watchtower.domain.tower.vo.DetectionContent
import kr.byeongmin.watchtower.domain.tower.vo.HighlightableAreas
import kr.byeongmin.watchtower.domain.tower.vo.Keyword
import kr.byeongmin.watchtower.domain.tower.vo.TextDiff
import kr.byeongmin.watchtower.domain.tower.vo.TowerName
import kr.byeongmin.watchtower.domain.tower.vo.TowerUrl
import kr.byeongmin.watchtower.global.entity.Base
import org.hibernate.annotations.BatchSize
import org.hibernate.annotations.DynamicUpdate
import org.hibernate.annotations.JdbcTypeCode
import org.hibernate.type.SqlTypes
import org.springframework.http.HttpStatus
import org.springframework.web.server.ResponseStatusException
import java.awt.Rectangle
import java.time.Duration
import java.time.LocalDateTime

@Entity
@DynamicUpdate
class Tower private constructor(
    @ManyToOne(fetch = FetchType.LAZY)
    val createdBy: Member,
    val url: TowerUrl,
    var name: TowerName,
    status: TowerStatus,
    @JdbcTypeCode(SqlTypes.INTERVAL_SECOND)
    var fetchInterval: Duration,
    var includeInStat: Boolean,
    var detectTextChange: Boolean,
    var detectImageChange: Boolean,
    var ignoreDateTime: Boolean,
    detectionAreaSelector: CssSelector?,
    var faviconUrl: String? = null,
    var lastNotifiedAt: LocalDateTime? = null,
) : Base() {
    @Id
    @GeneratedValue(
        strategy = GenerationType.SEQUENCE,
        generator = "tower_seq",
    )
    @SequenceGenerator(
        name = "tower_seq",
        sequenceName = "tower_id_seq",
        allocationSize = 30,
    )
    override val id: Long? = null

    var detectionAreaSelector: CssSelector? = detectionAreaSelector
        protected set

    @Enumerated(EnumType.STRING)
    var status: TowerStatus = status
        protected set

    var jobTimeoutAt: LocalDateTime? = null
        protected set

    var lastFetchedAt: LocalDateTime? = null
        protected set

    @Enumerated(EnumType.STRING)
    var lastCrawlerResultCode: CrawlerResultCode? = null
        protected set

    @OneToMany(mappedBy = "tower", fetch = FetchType.LAZY)
    val snapshots: MutableList<TowerSnapshot> = mutableListOf()

    @OneToMany(mappedBy = "tower", fetch = FetchType.LAZY)
    @BatchSize(size = 100)
    val conditions: MutableList<DetectionCondition> = mutableListOf()

    private val activeConditions: List<DetectionCondition>
        get() {
            return conditions.filter { !it.isDeleted() }
        }

    override fun delete() {
        super.delete()
        snapshots.forEach {
            if (!it.isDeleted()) {
                it.delete()
            }
        }
        deleteConditions()
    }

    fun deleteConditions() {
        activeConditions.forEach { it.delete() }
    }

    /** 엔티티 연관관계 편의 메서드에서만 사용해야함 */
    internal fun addSnapshot(snapshot: TowerSnapshot) {
        snapshots.add(snapshot)
    }

    /** 엔티티 연관관계 편의 메서드에서만 사용해야함 */
    internal fun addCondition(condition: DetectionCondition) {
        conditions.add(condition)
    }

    fun throwIfNothingToDetect() {
        if (!detectTextChange && !detectImageChange && activeConditions.isEmpty()) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, "텍스트 변화, 이미지 변화, 감지 조건 중 하나 이상은 켜야 해요.")
        }
    }

    fun throwIfTextChangeWithKeywords() {
        if (detectTextChange && findKeywords().isNotEmpty()) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, "모든 텍스트 변화와 키워드 조건은 함께 쓸 수 없어요.")
        }
    }

    fun findTextDiffToSummarize(previous: DetectionContent, current: DetectionContent): TextDiff? {
        if (!previous.hasDifferentText(current)) {
            return null
        }
        if (detectTextChange) {
            return TextDiff.of(previous.text, current.text)
        }

        val keywords = findKeywords()
        if (keywords.isEmpty()) {
            return null
        }
        return TextDiff.of(previous.text, current.text).findChangesContaining(keywords.map { it.value })
    }

    fun findKeywords(): List<Keyword> {
        return activeConditions.filterIsInstance<KeywordCondition>().map { it.keyword }
    }

    fun detectsChange(previous: DetectionContent, current: DetectionContent): Boolean {
        if (!previous.hasSameDetectionArea(current)) {
            // 선택한 감시 영역을 바꾼 뒤의 첫 비교는 서로 다른 범위를 잰 내용이라 판정하지 않음
            return false
        }
        if (isTextChangeDetected(previous, current)) {
            return true
        }
        if (isImageChangeDetected(previous, current)) {
            return true
        }
        return activeConditions.any { it.isConditionSatisfied(previous = previous, current = current) }
    }

    fun findChangedAreas(
        previous: DetectionContent,
        current: DetectionContent,
        currentAreas: HighlightableAreas,
    ): List<Rectangle> {
        return buildList {
            if (isTextChangeDetected(previous, current)) {
                addAll(currentAreas.textAreas)
            }
            if (isImageChangeDetected(previous, current)) {
                addAll(currentAreas.imageAreas)
            }
            activeConditions.forEach { addAll(it.findAppearedAreas(previous, current, currentAreas)) }
        }
    }

    fun findDisappearedAreas(
        previous: DetectionContent,
        current: DetectionContent,
        previousAreas: HighlightableAreas,
    ): List<Rectangle> {
        return activeConditions.flatMap { it.findDisappearedAreas(previous, current, previousAreas) }
    }

    private fun isTextChangeDetected(previous: DetectionContent, current: DetectionContent): Boolean {
        return detectTextChange && previous.hasDifferentText(current)
    }

    private fun isImageChangeDetected(previous: DetectionContent, current: DetectionContent): Boolean {
        return detectImageChange && previous.hasDifferentImage(current)
    }

    fun recordCrawlResult(
        crawlingEndedAt: LocalDateTime,
        crawlerResultCode: CrawlerResultCode,
        isCrawlingSucceed: Boolean,
    ) {
        this.lastFetchedAt = crawlingEndedAt
        this.lastCrawlerResultCode = crawlerResultCode
        if (!status.isCrawlResultApplicable()) {
            return // 크롤링 중에 정지된 타워는 정지 상태를 유지하고 수집 시각만 기록함
        }

        this.status = if (isCrawlingSucceed) {
            TowerStatus.READY
        } else {
            TowerStatus.ERROR
        }
    }

    fun markCrawlRequested() {
        if (status != TowerStatus.READY) {
            throw ResponseStatusException(HttpStatus.CONFLICT, "크롤링 대기 중인 타워만 크롤링을 요청할 수 있어요.")
        }
        this.status = TowerStatus.RUNNING
    }

    fun markCrawlRetryRequested(now: LocalDateTime) {
        if (status != TowerStatus.ERROR) {
            throw ResponseStatusException(HttpStatus.CONFLICT, "크롤링에 실패한 타워만 다시 시도할 수 있어요.")
        }
        if (lastFetchedAt?.isAfter(now.minus(TowerPolicy.CRAWL_RETRY_INTERVAL)) == true) {
            throw ResponseStatusException(
                HttpStatus.TOO_MANY_REQUESTS,
                "마지막 확인이 끝나고 ${TowerPolicy.CRAWL_RETRY_INTERVAL.toMinutes()}분 뒤에 다시 시도할 수 있어요.",
            )
        }
        this.status = TowerStatus.RUNNING
    }

    fun scheduleJobTimeout(jobStartedAt: LocalDateTime) {
        this.jobTimeoutAt = jobStartedAt.plus(TowerPolicy.JOB_TIMEOUT)
    }

    fun changeStatusByAdmin(status: TowerStatus) {
        if (!status.isAdminChangeable()) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, "관리자가 바꿀 수 없는 타워 상태예요.")
        }
        this.status = status
    }

    fun throwIfNotMemberChangeable() {
        if (!status.isMemberChangeable()) {
            throw ResponseStatusException(HttpStatus.FORBIDDEN, "관리자가 정지한 타워는 바꿀 수 없어요.")
        }
    }

    fun pause() {
        if (!status.isPausable()) {
            throw ResponseStatusException(HttpStatus.CONFLICT, "이미 일시정지했거나 관리자가 정지한 타워는 일시정지할 수 없어요.")
        }
        this.status = TowerStatus.PAUSED
    }

    fun resume() {
        if (!status.isResumable()) {
            throw ResponseStatusException(HttpStatus.CONFLICT, "일시정지한 타워만 다시 시작할 수 있어요.")
        }
        this.status = TowerStatus.READY
    }

    fun throwIfConditionQuotaExceeded() {
        if (activeConditions.size > createdBy.plan.maxConditionQuantity) {
            throw ResponseStatusException(
                HttpStatus.CONFLICT,
                "타워 하나에 조건을 ${createdBy.plan.maxConditionQuantity}개까지 등록할 수 있어요.",
            )
        }
    }

    fun changeDetectionAreaSelector(detectionAreaSelector: CssSelector?) {
        this.detectionAreaSelector = detectionAreaSelector
    }

    companion object {
        /** 소유자의 등록 한도는 별도로 검사해야 함 */
        fun of(
            createdBy: Member,
            name: TowerName,
            url: TowerUrl,
            fetchInterval: Duration,
            includeInStat: Boolean,
            detectTextChange: Boolean,
            detectImageChange: Boolean,
            ignoreDateTime: Boolean,
            detectionAreaSelector: CssSelector?,
        ): Tower {
            return Tower(
                createdBy = createdBy,
                name = name,
                url = url,
                fetchInterval = fetchInterval,
                includeInStat = includeInStat,
                detectTextChange = detectTextChange,
                detectImageChange = detectImageChange,
                ignoreDateTime = ignoreDateTime,
                detectionAreaSelector = detectionAreaSelector,
                status = TowerStatus.RUNNING,
            )
        }
    }
}
