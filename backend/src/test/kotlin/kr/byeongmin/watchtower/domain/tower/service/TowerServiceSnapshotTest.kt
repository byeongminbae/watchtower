package kr.byeongmin.watchtower.domain.tower.service

import kr.byeongmin.watchtower.domain.tower.accessor.TowerAccessor
import kr.byeongmin.watchtower.domain.tower.accessor.TowerSnapshotAccessor
import kr.byeongmin.watchtower.domain.tower.entity.Tower
import kr.byeongmin.watchtower.domain.tower.entity.TowerSnapshot
import kr.byeongmin.watchtower.domain.tower.vo.ScreenshotObjectName
import kr.byeongmin.watchtower.global.port.storage.ObjectStorage
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.whenever
import org.springframework.http.HttpStatus
import org.springframework.web.server.ResponseStatusException
import java.time.LocalDateTime
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class TowerServiceSnapshotTest {
    private val towerAccessor = mock<TowerAccessor>()
    private val towerSnapshotAccessor = mock<TowerSnapshotAccessor>()
    private val objectStorage = mock<ObjectStorage>()
    private val now = LocalDateTime.of(2026, 11, 3, 1, 0)

    private val towerService = TowerService(
        towerAccessor = towerAccessor,
        detectionConditionAccessor = mock(),
        towerSnapshotAccessor = towerSnapshotAccessor,
        memberAccessor = mock(),
        faviconProvider = mock(),
        dnsResolver = mock(),
        crawlRequestProducerService = mock(),
        objectStorage = objectStorage,
        timeProvider = mock(),
    )

    private val ownerId = 21L
    private val strangerId = 99L
    private val towerId = 7L
    private val tower = mock<Tower>()

    @BeforeEach
    fun setUp() {
        whenever(towerAccessor.getOwnedTower(towerId, ownerId))
            .thenReturn(tower)
        whenever(towerAccessor.getOwnedTower(towerId, strangerId))
            .thenThrow(ResponseStatusException(HttpStatus.NOT_FOUND))
    }

    @Test
    fun `소유한 타워를 찾을 수 없으면 변경이 감지된 스냅샷을 조회할 수 없음`() {
        // when
        val exception = assertFailsWith<ResponseStatusException> {
            towerService.getTowerChangedSnapshots(strangerId, towerId)
        }

        // then
        assertEquals(HttpStatus.NOT_FOUND, exception.statusCode)
        verifyNoInteractions(towerSnapshotAccessor)
    }

    @Test
    fun `회원은 자신의 타워에서 변경이 감지된 스냅샷을 조회할 수 있음`() {
        // given
        val snapshotId = 11L
        val snapshot = mock<TowerSnapshot> {
            on { id } doReturn snapshotId
            on { createdAt } doReturn now
        }
        whenever(towerSnapshotAccessor.findChangedSnapshots(tower))
            .thenReturn(listOf(snapshot))

        // when
        val response = towerService.getTowerChangedSnapshots(ownerId, towerId)

        // then
        assertEquals(1, response.size)
        assertEquals(snapshotId, response.first().id)
        assertEquals(now, response.first().detectedAt)
    }

    @Test
    fun `스냅샷 목록에는 칠한 스크린샷이 있는지만 담고 스크린샷 저장소는 조회하지 않음`() {
        // given
        val highlightedSnapshot = mock<TowerSnapshot> {
            on { id } doReturn 11L
            on { createdAt } doReturn now
            on { currentHighlightedScreenshotObjectName } doReturn
                ScreenshotObjectName("towers/7/2026-11-04T01:00:00.000Z-highlighted.png")
        }
        val textOnlyChangedSnapshot = mock<TowerSnapshot> {
            on { id } doReturn 12L
            on { createdAt } doReturn now
            on { currentHighlightedScreenshotObjectName } doReturn null
        }
        whenever(towerSnapshotAccessor.findChangedSnapshots(tower))
            .thenReturn(listOf(highlightedSnapshot, textOnlyChangedSnapshot))

        // when
        val response = towerService.getTowerChangedSnapshots(ownerId, towerId)

        // then
        assertEquals(listOf(true, false), response.map { it.hasHighlightedScreenshot })
        verifyNoInteractions(objectStorage)
    }

    @Test
    fun `회원은 자신의 타워 스냅샷에서 바뀐 영역을 칠한 스크린샷을 받을 수 있음`() {
        // given
        val objectName = ScreenshotObjectName("towers/7/2026-11-04T01:00:00.000Z-highlighted.png")
        val png = byteArrayOf(1, 2, 3)
        val snapshot = mock<TowerSnapshot> {
            on { currentHighlightedScreenshotObjectName } doReturn objectName
        }
        whenever(towerSnapshotAccessor.getSnapshot(tower, 11L)).thenReturn(snapshot)
        whenever(objectStorage.getObject(objectName)).thenReturn(png)

        // when
        val result = towerService.getCurrentHighlightedScreenshotBytes(ownerId, towerId, 11L)

        // then
        assertContentEquals(png, result)
    }

    @Test
    fun `소유한 타워를 찾을 수 없으면 칠한 스크린샷을 받을 수 없음`() {
        // when
        val exception = assertFailsWith<ResponseStatusException> {
            towerService.getCurrentHighlightedScreenshotBytes(strangerId, towerId, 11L)
        }

        // then
        assertEquals(HttpStatus.NOT_FOUND, exception.statusCode)
        verifyNoInteractions(towerSnapshotAccessor, objectStorage)
    }

    @Test
    fun `화면이 바뀌지 않아 칠한 스크린샷이 없는 스냅샷은 스크린샷을 찾을 수 없음`() {
        // given
        val snapshot = mock<TowerSnapshot> {
            on { currentHighlightedScreenshotObjectName } doReturn null
        }
        whenever(towerSnapshotAccessor.getSnapshot(tower, 11L)).thenReturn(snapshot)

        // when
        val exception = assertFailsWith<ResponseStatusException> {
            towerService.getCurrentHighlightedScreenshotBytes(ownerId, towerId, 11L)
        }

        // then
        assertEquals(HttpStatus.NOT_FOUND, exception.statusCode)
        verifyNoInteractions(objectStorage)
    }

    @Test
    fun `회원은 자신의 타워 스냅샷에서 사라진 곳을 칠한 스크린샷을 받을 수 있음`() {
        // given
        val objectName = ScreenshotObjectName("towers/7/2026-11-04T01:00:00.000Z-previous-highlighted.png")
        val png = byteArrayOf(4, 5, 6)
        val snapshot = mock<TowerSnapshot> {
            on { previousHighlightedScreenshotObjectName } doReturn objectName
        }
        whenever(towerSnapshotAccessor.getSnapshot(tower, 11L)).thenReturn(snapshot)
        whenever(objectStorage.getObject(objectName)).thenReturn(png)

        // when
        val result = towerService.getPreviousHighlightedScreenshotBytes(ownerId, towerId, 11L)

        // then
        assertContentEquals(png, result)
    }

    @Test
    fun `소유한 타워를 찾을 수 없으면 사라진 곳을 칠한 스크린샷을 받을 수 없음`() {
        // when
        val exception = assertFailsWith<ResponseStatusException> {
            towerService.getPreviousHighlightedScreenshotBytes(strangerId, towerId, 11L)
        }

        // then
        assertEquals(HttpStatus.NOT_FOUND, exception.statusCode)
        verifyNoInteractions(towerSnapshotAccessor, objectStorage)
    }

    @Test
    fun `변경이 감지된 스냅샷이 없으면 스냅샷 목록은 비어 있음`() {
        // given
        whenever(towerSnapshotAccessor.findChangedSnapshots(tower))
            .thenReturn(emptyList())

        // when
        val response = towerService.getTowerChangedSnapshots(ownerId, towerId)

        // then
        assertEquals(0, response.size)
    }
}
