package kr.byeongmin.watchtower.domain.tower.dto

import kr.byeongmin.watchtower.domain.tower.enums.CrawlerResultCode
import kr.byeongmin.watchtower.domain.tower.vo.CssSelector
import kr.byeongmin.watchtower.domain.tower.vo.HighlightableAreasObjectName
import kr.byeongmin.watchtower.domain.tower.vo.ImageHash
import kr.byeongmin.watchtower.domain.tower.vo.ScreenshotObjectName
import kr.byeongmin.watchtower.domain.tower.vo.TextHash
import kr.byeongmin.watchtower.domain.tower.vo.TextObjectName
import kr.byeongmin.watchtower.domain.tower.vo.TowerUrl
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import tools.jackson.module.kotlin.jacksonObjectMapper
import tools.jackson.module.kotlin.readValue
import java.time.LocalDateTime
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CrawlResultMessageDtoTest {
    private val objectMapper = jacksonObjectMapper()

    private fun fetchedResult(
        crawlingEndedAt: LocalDateTime = LocalDateTime.of(2026, 11, 3, 1, 0, 5),
        pageHttpStatusCode: Int = 200,
    ): CrawlResultMessageDto {
        return CrawlResultMessageDto(
            towerId = 7L,
            requestedUrl = TowerUrl.from("https://example.com"),
            finalUrl = "https://example.com",
            jobStartedAt = LocalDateTime.of(2026, 11, 3, 1, 0),
            crawlingStartedAt = LocalDateTime.of(2026, 11, 3, 1, 0, 1),
            crawlingEndedAt = crawlingEndedAt,
            triggeredByMemberId = null,
            crawlerResultCode = CrawlerResultCode.FETCHED,
            pageHttpStatusCode = pageHttpStatusCode,
            pageContent = null,
        )
    }

    @Test
    fun `크롤러가 보낸 페이지 수집 결과를 UTC 시각과 요청한 회원과 받아온 내용과 함께 읽고 모르는 필드는 무시함`() {
        // given
        val content = """
            {"towerId":7,"requestedUrl":"https://example.com","jobStartedAt":"2026-11-03T01:00:00.123456",
            "crawlingStartedAt":"2026-11-03T01:00:01.000Z","crawlingEndedAt":"2026-11-03T01:00:05.123Z",
            "triggeredByMemberId":21,"crawlerResultCode":"FETCHED","finalUrl":"https://example.com/moved","pageHttpStatusCode":200,"addedLater":"value",
            "pageContent":{"textHash":"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa","dateTimeIgnoredTextHash":"dddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddd","detectionAreaSelector":".stock","textObjectName":"towers/7/aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa.txt",
            "screenshotObjectName":"towers/7/aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa.png",
            "highlightableAreasObjectName":"towers/7/aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa-highlightable-areas.json","imageHash":"bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb"}}
        """.trimIndent()

        // when
        val crawlResultMessageDto = objectMapper.readValue<CrawlResultMessageDto>(content)

        // then
        assertTrue(crawlResultMessageDto.isCrawlingSucceed())
        assertEquals(LocalDateTime.of(2026, 11, 3, 1, 0, 0, 123_456_000), crawlResultMessageDto.jobStartedAt)
        assertEquals(LocalDateTime.of(2026, 11, 3, 1, 0, 1), crawlResultMessageDto.crawlingStartedAt)
        assertEquals(LocalDateTime.of(2026, 11, 3, 1, 0, 5, 123_000_000), crawlResultMessageDto.crawlingEndedAt)
        assertEquals(21L, crawlResultMessageDto.triggeredByMemberId)
        assertEquals("https://example.com/moved", crawlResultMessageDto.finalUrl)
        assertEquals(
            CrawlResultMessageDto.PageContent(
                textHash = TextHash("a".repeat(64)),
                dateTimeIgnoredTextHash = TextHash("d".repeat(64)),
                detectionAreaSelector = CssSelector(".stock"),
                textObjectName = TextObjectName("towers/7/${"a".repeat(64)}.txt"),
                screenshotObjectName = ScreenshotObjectName("towers/7/${"a".repeat(64)}.png"),
                highlightableAreasObjectName = HighlightableAreasObjectName(
                    "towers/7/${"a".repeat(64)}-highlightable-areas.json",
                ),
                imageHash = ImageHash("b".repeat(64)),
            ),
            crawlResultMessageDto.pageContent,
        )
    }

    @Test
    fun `크롤러가 보낸 실패 결과는 실패 이유를 읽고 크롤링 실패로 판정하며 받아온 내용이 없음`() {
        // given
        val content = """
            {"towerId":7,"requestedUrl":"https://example.com","jobStartedAt":"2026-11-03T01:00:00.123456",
            "crawlingStartedAt":"2026-11-03T01:00:01.000Z","crawlingEndedAt":"2026-11-03T01:00:31.000Z",
            "triggeredByMemberId":null,"crawlerResultCode":"NAVIGATION_TIMEOUT","finalUrl":null,"pageHttpStatusCode":null,"pageContent":null}
        """.trimIndent()

        // when
        val crawlResultMessageDto = objectMapper.readValue<CrawlResultMessageDto>(content)

        // then
        assertEquals(CrawlerResultCode.NAVIGATION_TIMEOUT, crawlResultMessageDto.crawlerResultCode)
        assertFalse(crawlResultMessageDto.isCrawlingSucceed())
        assertNull(crawlResultMessageDto.pageContent)
    }

    @Test
    fun `백엔드가 모르는 결과 코드는 UNKNOWN 으로 읽고 크롤링 실패로 판정함`() {
        // given
        val content = """
            {"towerId":7,"requestedUrl":"https://example.com","jobStartedAt":"2026-11-03T01:00:00.123456",
            "crawlingStartedAt":"2026-11-03T01:00:01.000Z","crawlingEndedAt":"2026-11-03T01:00:31.000Z",
            "triggeredByMemberId":null,"crawlerResultCode":"ADDED_LATER","finalUrl":null,"pageHttpStatusCode":null,"pageContent":null}
        """.trimIndent()

        // when
        val crawlResultMessageDto = objectMapper.readValue<CrawlResultMessageDto>(content)

        // then
        assertEquals(CrawlerResultCode.UNKNOWN, crawlResultMessageDto.crawlerResultCode)
        assertFalse(crawlResultMessageDto.isCrawlingSucceed())
    }

    @ParameterizedTest
    @CsvSource("404", "503")
    fun `페이지를 받아왔더라도 2xx 가 아닌 응답이면 크롤링 실패로 판정함`(pageHttpStatusCode: Int) {
        // given
        val crawlResultMessageDto = fetchedResult(pageHttpStatusCode = pageHttpStatusCode)

        // when
        val result = crawlResultMessageDto.isCrawlingSucceed()

        // then
        assertFalse(result)
    }

    @ParameterizedTest
    @CsvSource("2026-11-03T01:00:04, true", "2026-11-03T01:00:05, false", "2026-11-03T01:00:06, false")
    fun `타워의 마지막 수집보다 먼저 끝난 크롤링 결과만 오래된 결과로 판정함`(crawlingEndedAt: LocalDateTime, expected: Boolean) {
        // given
        val crawlResultMessageDto = fetchedResult(crawlingEndedAt = crawlingEndedAt)

        // when
        val result = crawlResultMessageDto.isOutdated(lastFetchedAt = LocalDateTime.of(2026, 11, 3, 1, 0, 5))

        // then
        assertEquals(expected, result)
    }

    @Test
    fun `한 번도 수집하지 않은 타워의 결과는 오래된 결과로 판정하지 않음`() {
        // given
        val crawlResultMessageDto = fetchedResult()

        // when
        val result = crawlResultMessageDto.isOutdated(lastFetchedAt = null)

        // then
        assertFalse(result)
    }
}
