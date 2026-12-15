package kr.byeongmin.watchtower.domain.tower.controller

import io.swagger.v3.oas.annotations.Operation
import jakarta.validation.Valid
import kr.byeongmin.watchtower.domain.tower.dto.DetectionConditionResponseDto
import kr.byeongmin.watchtower.domain.tower.dto.HotTowerResponseDto
import kr.byeongmin.watchtower.domain.tower.dto.TowerCreateRequestDto
import kr.byeongmin.watchtower.domain.tower.dto.TowerResponseDto
import kr.byeongmin.watchtower.domain.tower.dto.TowerSnapshotResponseDto
import kr.byeongmin.watchtower.domain.tower.dto.TowerUpdateRequestDto
import kr.byeongmin.watchtower.domain.tower.policy.TowerPolicy
import kr.byeongmin.watchtower.domain.tower.service.HotTowerService
import kr.byeongmin.watchtower.domain.tower.service.TowerService
import kr.byeongmin.watchtower.global.security.MemberId
import org.springframework.http.CacheControl
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.time.Duration

@RestController
@RequestMapping("/api/v1/towers")
class TowerController(private val towerService: TowerService, private val hotTowerService: HotTowerService) {
    @Operation(summary = "타워 등록")
    @PostMapping
    fun createTower(@MemberId memberId: Long, @Valid @RequestBody towerCreateRequestDto: TowerCreateRequestDto) {
        towerService.createTower(memberId = memberId, towerCreateRequestDto = towerCreateRequestDto)
    }

    @Operation(summary = "실시간 인기 URL 조회")
    @GetMapping("/trending")
    fun getTrendingTowers(): List<HotTowerResponseDto> {
        return hotTowerService.getTrendingTowers()
    }

    @Operation(summary = "타워 단건 상세 조회")
    @GetMapping("/{towerId}")
    fun getTower(@MemberId memberId: Long, @PathVariable towerId: Long): TowerResponseDto {
        return towerService.getTower(memberId = memberId, towerId = towerId)
    }

    @Operation(summary = "타워 수정(일시정지/재개 포함)")
    @PutMapping("/{towerId}")
    fun updateTower(
        @MemberId memberId: Long,
        @PathVariable towerId: Long,
        @Valid @RequestBody towerUpdateRequestDto: TowerUpdateRequestDto,
    ): TowerResponseDto {
        return towerService.updateTower(
            memberId = memberId,
            towerId = towerId,
            towerUpdateRequestDto = towerUpdateRequestDto,
        )
    }

    @Operation(summary = "타워 삭제")
    @DeleteMapping("/{towerId}")
    fun deleteTower(@MemberId memberId: Long, @PathVariable towerId: Long) {
        towerService.deleteTower(memberId = memberId, towerId = towerId)
    }

    @Operation(summary = "크롤링에 실패한 타워 재시도")
    @PostMapping("/{towerId}/crawl-retry")
    fun retryCrawl(@MemberId memberId: Long, @PathVariable towerId: Long): TowerResponseDto {
        return towerService.retryCrawl(memberId = memberId, towerId = towerId)
    }

    @Operation(summary = "타워 감시 일시정지")
    @PostMapping("/{towerId}/pause")
    fun pauseTower(@MemberId memberId: Long, @PathVariable towerId: Long): TowerResponseDto {
        return towerService.pauseTower(memberId = memberId, towerId = towerId)
    }

    @Operation(summary = "일시정지한 타워 감시 재개")
    @PostMapping("/{towerId}/resume")
    fun resumeTower(@MemberId memberId: Long, @PathVariable towerId: Long): TowerResponseDto {
        return towerService.resumeTower(memberId = memberId, towerId = towerId)
    }

    @Operation(summary = "타워 조건 목록 조회")
    @GetMapping("/{towerId}/conditions")
    fun getDetectionConditions(
        @MemberId memberId: Long,
        @PathVariable towerId: Long,
    ): List<DetectionConditionResponseDto> {
        return towerService.getDetectionConditions(memberId = memberId, towerId = towerId)
    }

    @Operation(summary = "변경이 감지된 스냅샷 조회")
    @GetMapping("/{towerId}/snapshots")
    fun getTowerChangedSnapshots(
        @MemberId memberId: Long,
        @PathVariable towerId: Long,
    ): List<TowerSnapshotResponseDto> {
        return towerService.getTowerChangedSnapshots(memberId = memberId, towerId = towerId)
    }

    @Operation(summary = "스냅샷에서 바뀐 영역을 칠한 스크린샷 조회")
    @GetMapping("/{towerId}/snapshots/{snapshotId}/screenshot")
    fun getCurrentHighlightedScreenshot(
        @MemberId memberId: Long,
        @PathVariable towerId: Long,
        @PathVariable snapshotId: Long,
    ): ResponseEntity<ByteArray> {
        val png = towerService.getCurrentHighlightedScreenshotBytes(
            memberId = memberId,
            towerId = towerId,
            snapshotId = snapshotId,
        )
        return createCacheablePngResponse(png)
    }

    @Operation(summary = "직전 화면에서 키워드가 사라진 영역을 칠한 스크린샷 조회")
    @GetMapping("/{towerId}/snapshots/{snapshotId}/previous-screenshot")
    fun getPreviousHighlightedScreenshot(
        @MemberId memberId: Long,
        @PathVariable towerId: Long,
        @PathVariable snapshotId: Long,
    ): ResponseEntity<ByteArray> {
        val png = towerService.getPreviousHighlightedScreenshotBytes(
            memberId = memberId,
            towerId = towerId,
            snapshotId = snapshotId,
        )
        return createCacheablePngResponse(png)
    }

    private fun createCacheablePngResponse(png: ByteArray): ResponseEntity<ByteArray> {
        val cacheDuration = Duration.ofDays(TowerPolicy.SNAPSHOT_RETENTION_PERIOD.days.toLong())

        return ResponseEntity.ok()
            .contentType(MediaType.IMAGE_PNG)
            .cacheControl(CacheControl.maxAge(cacheDuration).cachePrivate())
            .body(png)
    }
}
