package kr.byeongmin.watchtower.domain.tower.service

import kr.byeongmin.watchtower.domain.member.accessor.MemberAccessor
import kr.byeongmin.watchtower.domain.member.entity.Member
import kr.byeongmin.watchtower.domain.tower.accessor.TowerAccessor
import kr.byeongmin.watchtower.domain.tower.accessor.TowerRequestHistoryAccessor
import kr.byeongmin.watchtower.domain.tower.dto.CrawlResultMessageDto
import kr.byeongmin.watchtower.domain.tower.dto.CrawlResultMessageDto.PageContent
import kr.byeongmin.watchtower.domain.tower.dto.TowerCreateRequestDto
import kr.byeongmin.watchtower.domain.tower.entity.Tower
import kr.byeongmin.watchtower.domain.tower.entity.TowerRequestHistory
import kr.byeongmin.watchtower.domain.tower.enums.CrawlerResultCode
import kr.byeongmin.watchtower.domain.tower.enums.TowerStatus
import kr.byeongmin.watchtower.domain.tower.vo.HighlightableAreasObjectName
import kr.byeongmin.watchtower.domain.tower.vo.ScreenshotObjectName
import kr.byeongmin.watchtower.domain.tower.vo.TextHash
import kr.byeongmin.watchtower.domain.tower.vo.TextObjectName
import kr.byeongmin.watchtower.domain.tower.vo.TowerName
import kr.byeongmin.watchtower.domain.tower.vo.TowerUrl
import kr.byeongmin.watchtower.global.config.TimeProvider
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.spy
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.whenever
import java.time.Duration
import java.time.LocalDateTime
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CrawlResultServiceTest {
    private val towerAccessor = mock<TowerAccessor>()
    private val towerRequestHistoryAccessor = mock<TowerRequestHistoryAccessor>()
    private val memberAccessor = mock<MemberAccessor>()
    private val towerSnapshotService = mock<TowerSnapshotService>()
    private val jobEndedAt = LocalDateTime.of(2026, 11, 3, 1, 0, 6)
    private val timeProvider = mock<TimeProvider> {
        on { now() } doReturn jobEndedAt
    }
    private val crawlResultService = CrawlResultService(
        towerAccessor = towerAccessor,
        towerRequestHistoryAccessor = towerRequestHistoryAccessor,
        memberAccessor = memberAccessor,
        towerSnapshotService = towerSnapshotService,
        timeProvider = timeProvider,
    )

    private val owner = mock<Member>()
    private val jobStartedAt = LocalDateTime.of(2026, 11, 3, 1, 0, 0, 123_456_000)
    private val crawlingStartedAt = LocalDateTime.of(2026, 11, 3, 1, 0, 1)
    private val crawlingEndedAt = LocalDateTime.of(2026, 11, 3, 1, 0, 5)
    private val pageContent = PageContent(
        textHash = TextHash("a".repeat(64)),
        dateTimeIgnoredTextHash = TextHash("d".repeat(64)),
        detectionAreaSelector = null,
        textObjectName = TextObjectName("towers/7/2026-11-03T01:00:01.000Z.txt"),
        screenshotObjectName = ScreenshotObjectName("towers/7/2026-11-03T01:00:01.000Z.png"),
        highlightableAreasObjectName = HighlightableAreasObjectName(
            "towers/7/2026-11-03T01:00:01.000Z-highlightable-areas.json",
        ),
        imageHash = null,
    )
    private val tower: Tower = spy(
        TowerCreateRequestDto(
            name = TowerName("타워"),
            url = TowerUrl.from("https://example.com"),
            fetchInterval = Duration.ofMinutes(10),
            includeInStat = true,
        ).to(owner),
    ) {
        on { id } doReturn 7L
    }

    private fun fetchedResult(pageHttpStatusCode: Int = 200, triggeredByMemberId: Long? = null): CrawlResultMessageDto {
        return CrawlResultMessageDto(
            towerId = 7L,
            requestedUrl = TowerUrl.from("https://example.com"),
            finalUrl = "https://example.com/moved",
            jobStartedAt = jobStartedAt,
            crawlingStartedAt = crawlingStartedAt,
            crawlingEndedAt = crawlingEndedAt,
            triggeredByMemberId = triggeredByMemberId,
            crawlerResultCode = CrawlerResultCode.FETCHED,
            pageHttpStatusCode = pageHttpStatusCode,
            pageContent = pageContent,
        )
    }

    private fun failedResult(crawlerResultCode: CrawlerResultCode): CrawlResultMessageDto {
        return CrawlResultMessageDto(
            towerId = 7L,
            requestedUrl = TowerUrl.from("https://example.com"),
            finalUrl = null,
            jobStartedAt = jobStartedAt,
            crawlingStartedAt = crawlingStartedAt,
            crawlingEndedAt = crawlingEndedAt,
            triggeredByMemberId = null,
            crawlerResultCode = crawlerResultCode,
            pageHttpStatusCode = null,
            pageContent = null,
        )
    }

    @Test
    fun `크롤링 중인 타워가 2xx 로 페이지를 받은 결과는 타워에 반영하고 요청 이력을 저장한 뒤 받은 페이지로 새 버전 기록을 맡김`() {
        // given
        whenever(towerAccessor.findTower(7L)).thenReturn(tower)
        whenever(memberAccessor.findMember(21L)).thenReturn(owner)

        // when
        crawlResultService.applyCrawlResult(fetchedResult(triggeredByMemberId = 21L))

        // then
        val savedHistory = argumentCaptor<TowerRequestHistory>()
        verify(towerRequestHistoryAccessor).save(savedHistory.capture())
        assertEquals(TowerStatus.READY, tower.status)
        assertEquals(crawlingEndedAt, tower.lastFetchedAt)
        assertEquals(jobStartedAt, savedHistory.firstValue.jobStartedAt)
        assertEquals(jobEndedAt, savedHistory.firstValue.jobEndedAt)
        assertEquals("https://example.com/moved", savedHistory.firstValue.finalUrl)
        assertEquals(crawlingStartedAt, savedHistory.firstValue.crawlingStartedAt)
        assertEquals(crawlingEndedAt, savedHistory.firstValue.crawlingEndedAt)
        assertEquals(200, savedHistory.firstValue.pageHttpStatusCode)
        assertEquals(CrawlerResultCode.FETCHED, savedHistory.firstValue.crawlerResultCode)
        assertEquals(owner, savedHistory.firstValue.triggeredBy)
        verify(towerSnapshotService).recordSnapshot(tower, savedHistory.firstValue, pageContent)
    }

    @Test
    fun `2xx 가 아닌 응답으로 받은 페이지는 다음 비교 대상이 되지 않도록 새 버전으로 기록하지 않고 크롤러가 올린 텍스트와 스크린샷을 지움`() {
        // given
        whenever(towerAccessor.findTower(7L)).thenReturn(tower)

        // when
        crawlResultService.applyCrawlResult(fetchedResult(pageHttpStatusCode = 503))

        // then
        val savedHistory = argumentCaptor<TowerRequestHistory>()
        verify(towerRequestHistoryAccessor).save(savedHistory.capture())
        assertEquals(503, savedHistory.firstValue.pageHttpStatusCode)
        verify(towerSnapshotService).deletePageContentObjects(pageContent)
        verify(towerSnapshotService, never()).recordSnapshot(any(), any(), any())
    }

    @Test
    fun `크롤링이 실패한 결과는 타워를 실패 상태로 바꾸고 실패 이유를 타워와 요청 이력에 남김`() {
        // given
        whenever(towerAccessor.findTower(7L)).thenReturn(tower)

        // when
        crawlResultService.applyCrawlResult(failedResult(CrawlerResultCode.NAVIGATION_TIMEOUT))

        // then
        val savedHistory = argumentCaptor<TowerRequestHistory>()
        verify(towerRequestHistoryAccessor).save(savedHistory.capture())
        assertEquals(TowerStatus.ERROR, tower.status)
        assertEquals(CrawlerResultCode.NAVIGATION_TIMEOUT, tower.lastCrawlerResultCode)
        assertNull(savedHistory.firstValue.pageHttpStatusCode)
        assertEquals(CrawlerResultCode.NAVIGATION_TIMEOUT, savedHistory.firstValue.crawlerResultCode)
        assertNull(savedHistory.firstValue.triggeredBy)
        verifyNoInteractions(towerSnapshotService)
    }

    @Test
    fun `백엔드가 모르는 결과 코드는 UNKNOWN 실패로 반영함`() {
        // given
        whenever(towerAccessor.findTower(7L)).thenReturn(tower)

        // when
        crawlResultService.applyCrawlResult(failedResult(CrawlerResultCode.UNKNOWN))

        // then
        val savedHistory = argumentCaptor<TowerRequestHistory>()
        verify(towerRequestHistoryAccessor).save(savedHistory.capture())
        assertEquals(TowerStatus.ERROR, tower.status)
        assertEquals(CrawlerResultCode.UNKNOWN, savedHistory.firstValue.crawlerResultCode)
    }

    @Test
    fun `요청 이력이 이미 있는 결과를 다시 받으면 아무것도 반영하지 않음`() {
        // given
        whenever(towerAccessor.findTower(7L)).thenReturn(tower)
        whenever(towerRequestHistoryAccessor.isCrawlResultApplied(7L, crawlingStartedAt)).thenReturn(true)

        // when
        crawlResultService.applyCrawlResult(fetchedResult())

        // then
        assertEquals(TowerStatus.RUNNING, tower.status)
        verify(towerRequestHistoryAccessor, never()).save(any())
        verifyNoInteractions(towerSnapshotService)
    }

    @Test
    fun `마지막으로 반영한 크롤링보다 오래된 결과는 반영하지 않고 크롤러가 올린 텍스트와 스크린샷을 지움`() {
        // given
        val newerCrawlingEndedAt = LocalDateTime.of(2026, 11, 3, 1, 0, 6)
        tower.recordCrawlResult(
            crawlingEndedAt = newerCrawlingEndedAt,
            crawlerResultCode = CrawlerResultCode.FETCHED,
            isCrawlingSucceed = true,
        )
        whenever(towerAccessor.findTower(7L)).thenReturn(tower)

        // when
        crawlResultService.applyCrawlResult(fetchedResult())

        // then
        assertEquals(newerCrawlingEndedAt, tower.lastFetchedAt)
        verify(towerRequestHistoryAccessor, never()).save(any())
        verify(towerSnapshotService).deletePageContentObjects(pageContent)
        verify(towerSnapshotService, never()).recordSnapshot(any(), any(), any())
    }

    @Test
    fun `삭제됐거나 없는 타워의 결과는 반영하지 않고 크롤러가 올린 텍스트와 스크린샷을 지움`() {
        // given
        whenever(towerAccessor.findTower(7L)).thenReturn(null)

        // when
        crawlResultService.applyCrawlResult(fetchedResult())

        // then
        verify(towerRequestHistoryAccessor, never()).save(any())
        verify(towerSnapshotService).deletePageContentObjects(pageContent)
        verify(towerSnapshotService, never()).recordSnapshot(any(), any(), any())
    }
}
