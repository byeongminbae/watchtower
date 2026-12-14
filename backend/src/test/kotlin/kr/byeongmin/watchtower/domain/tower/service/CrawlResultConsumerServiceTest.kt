package kr.byeongmin.watchtower.domain.tower.service

import ch.qos.logback.classic.Level
import kr.byeongmin.watchtower.LogRecorder
import kr.byeongmin.watchtower.domain.tower.dto.CrawlResultMessageDto
import kr.byeongmin.watchtower.domain.tower.enums.CrawlerResultCode
import kr.byeongmin.watchtower.domain.tower.vo.HighlightableAreasObjectName
import kr.byeongmin.watchtower.global.port.queue.MessageQueue
import kr.byeongmin.watchtower.global.port.queue.ReceivedMessage
import kr.byeongmin.watchtower.global.port.storage.ObjectStorage
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.RegisterExtension
import org.mockito.kotlin.any
import org.mockito.kotlin.argThat
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.doThrow
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.TransactionStatus
import org.springframework.transaction.support.TransactionTemplate
import tools.jackson.module.kotlin.jacksonObjectMapper
import tools.jackson.module.kotlin.readValue
import kotlin.test.assertContains
import kotlin.test.assertEquals

class CrawlResultConsumerServiceTest {
    @JvmField
    @RegisterExtension
    val logRecorder = LogRecorder(CrawlResultConsumerService::class)

    private val crawlResultQueue = mock<MessageQueue<CrawlResultMessageDto>>()
    private val crawlResultService = mock<CrawlResultService>()
    private val objectStorage = mock<ObjectStorage>()
    private val transactionManager = mock<PlatformTransactionManager> {
        on { getTransaction(any()) } doReturn mock<TransactionStatus>()
    }
    private val objectMapper = jacksonObjectMapper()
    private val crawlResultConsumerService = CrawlResultConsumerService(
        crawlResultQueue = crawlResultQueue,
        crawlResultService = crawlResultService,
        objectStorage = objectStorage,
        transactionTemplate = TransactionTemplate(transactionManager),
    )

    private val highlightableAreasObjectName = "towers/7/2026-11-03T01:00:01.000Z-highlightable-areas.json"
    private val pageContentWithHighlightableAreas = mapOf(
        "textHash" to "a".repeat(64),
        "dateTimeIgnoredTextHash" to "d".repeat(64),
        "highlightableAreasObjectName" to highlightableAreasObjectName,
    )

    private fun resultMessage(
        receipt: String,
        towerId: Long,
        crawlerResultCode: String = CrawlerResultCode.NAVIGATION_TIMEOUT.name,
        pageContent: Map<String, String>? = null,
    ): ReceivedMessage<CrawlResultMessageDto> {
        val pageContentJson = objectMapper.writeValueAsString(pageContent)
        val resultJson = """
            {"towerId":$towerId,"requestedUrl":"https://example.com","jobStartedAt":"2026-11-03T01:00:00.123456",
            "crawlingStartedAt":"2026-11-03T01:00:01.000Z","crawlingEndedAt":"2026-11-03T01:00:31.000Z",
            "triggeredByMemberId":null,"crawlerResultCode":"$crawlerResultCode","finalUrl":null,"pageHttpStatusCode":null,"pageContent":$pageContentJson}
        """.trimIndent()
        return ReceivedMessage(receipt, resultJson) { objectMapper.readValue(it) }
    }

    @Test
    fun `받은 결과를 반영한 뒤 큐에서 지움`() {
        // given
        whenever(crawlResultQueue.receiveMessages()).thenReturn(listOf(resultMessage("receipt", towerId = 7L)))

        // when
        crawlResultConsumerService.applyCrawlResults()

        // then
        val appliedCrawlResult = argumentCaptor<CrawlResultMessageDto>()
        verify(crawlResultService).applyCrawlResult(appliedCrawlResult.capture())
        assertEquals(7L, appliedCrawlResult.firstValue.towerId)
        assertEquals(CrawlerResultCode.NAVIGATION_TIMEOUT, appliedCrawlResult.firstValue.crawlerResultCode)
        verify(crawlResultQueue).deleteMessages(listOf("receipt"))
    }

    @Test
    fun `백엔드가 모르는 결과 코드는 UNKNOWN 으로 반영해 큐에서 지우고 받은 내용을 로그로 남김`() {
        // given
        whenever(crawlResultQueue.receiveMessages())
            .thenReturn(listOf(resultMessage("receipt", towerId = 7L, crawlerResultCode = "ADDED_LATER")))

        // when
        crawlResultConsumerService.applyCrawlResults()

        // then
        val appliedCrawlResult = argumentCaptor<CrawlResultMessageDto>()
        verify(crawlResultService).applyCrawlResult(appliedCrawlResult.capture())
        assertEquals(CrawlerResultCode.UNKNOWN, appliedCrawlResult.firstValue.crawlerResultCode)
        assertContains(logRecorder.findMessages(Level.WARN).single(), "ADDED_LATER")
        verify(crawlResultQueue).deleteMessages(listOf("receipt"))
    }

    @Test
    fun `반영하지 못한 결과는 큐에 남겨 다시 전달받고 나머지 결과만 지움`() {
        // given
        whenever(crawlResultQueue.receiveMessages()).thenReturn(
            listOf(
                resultMessage("applied", towerId = 7L),
                resultMessage("apply-failed", towerId = 8L),
            ),
        )
        doThrow(IllegalStateException("DB 연결 끊김"))
            .whenever(crawlResultService).applyCrawlResult(argThat { towerId == 8L })

        // when
        crawlResultConsumerService.applyCrawlResults()

        // then
        verify(crawlResultQueue).deleteMessages(listOf("applied"))
    }

    @Test
    fun `반영하지 못한 결과가 있으면 결과마다 받은 내용을 로그로 남김`() {
        // given
        whenever(crawlResultQueue.receiveMessages()).thenReturn(
            listOf(
                resultMessage("applied", towerId = 7L),
                resultMessage("apply-failed", towerId = 8L),
            ),
        )
        doThrow(IllegalStateException("DB 연결 끊김"))
            .whenever(crawlResultService).applyCrawlResult(argThat { towerId == 8L })

        // when
        crawlResultConsumerService.applyCrawlResults()

        // then
        assertContains(logRecorder.findMessages(Level.ERROR).single(), "\"towerId\":8")
    }

    @Test
    fun `읽을 수 없는 결과는 큐에 남겨 다시 전달받고 받은 내용을 로그로 남긴 뒤 나머지 결과만 반영함`() {
        // given
        whenever(crawlResultQueue.receiveMessages()).thenReturn(
            listOf(
                ReceivedMessage("malformed", "형식이 잘못된 메시지") { objectMapper.readValue(it) },
                resultMessage("applied", towerId = 7L),
            ),
        )

        // when
        crawlResultConsumerService.applyCrawlResults()

        // then
        verify(crawlResultService).applyCrawlResult(argThat { towerId == 7L })
        assertContains(logRecorder.findMessages(Level.ERROR).single(), "형식이 잘못된 메시지")
        verify(crawlResultQueue).deleteMessages(listOf("applied"))
    }

    @Test
    fun `결과를 반영하면 표시에만 쓰는 칠할 수 있는 영역 객체를 지움`() {
        // given
        whenever(crawlResultQueue.receiveMessages())
            .thenReturn(listOf(resultMessage("receipt", towerId = 7L, pageContent = pageContentWithHighlightableAreas)))

        // when
        crawlResultConsumerService.applyCrawlResults()

        // then
        verify(objectStorage).deleteObject(HighlightableAreasObjectName(highlightableAreasObjectName))
        verify(crawlResultQueue).deleteMessages(listOf("receipt"))
    }

    @Test
    fun `반영하지 못한 결과는 칠할 수 있는 영역 객체를 지우지 않고 큐에 남겨 다시 전달받음`() {
        // given
        whenever(crawlResultQueue.receiveMessages())
            .thenReturn(listOf(resultMessage("receipt", towerId = 7L, pageContent = pageContentWithHighlightableAreas)))
        doThrow(IllegalStateException("버킷 연결 끊김")).whenever(crawlResultService).applyCrawlResult(any())

        // when
        crawlResultConsumerService.applyCrawlResults()

        // then
        verify(objectStorage, never()).deleteObject(any())
        verify(crawlResultQueue, never()).deleteMessages(any())
    }

    @Test
    fun `받은 결과가 없으면 큐에 지우기를 요청하지 않음`() {
        // given
        whenever(crawlResultQueue.receiveMessages()).thenReturn(emptyList())

        // when
        crawlResultConsumerService.applyCrawlResults()

        // then
        verify(crawlResultQueue, never()).deleteMessages(any())
    }
}
