package kr.byeongmin.watchtower.domain.tower.service

import kr.byeongmin.watchtower.domain.tower.client.CrawlQueueClient
import kr.byeongmin.watchtower.domain.tower.dto.CrawlResultMessageDto
import kr.byeongmin.watchtower.domain.tower.dto.QueueResultMessageDto
import kr.byeongmin.watchtower.domain.tower.enums.CrawlerResultCode
import kr.byeongmin.watchtower.global.alert.AdminNotifier
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.argThat
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.doThrow
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoMoreInteractions
import org.mockito.kotlin.whenever
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.TransactionStatus
import org.springframework.transaction.support.TransactionTemplate
import tools.jackson.module.kotlin.jacksonObjectMapper
import kotlin.test.assertEquals

class CrawlResultConsumerServiceTest {
    private val crawlQueueClient = mock<CrawlQueueClient>()
    private val crawlResultService = mock<CrawlResultService>()
    private val adminNotifier = mock<AdminNotifier>()
    private val transactionManager = mock<PlatformTransactionManager> {
        on { getTransaction(any()) } doReturn mock<TransactionStatus>()
    }
    private val crawlResultConsumerService = CrawlResultConsumerService(
        crawlQueueClient = crawlQueueClient,
        crawlResultService = crawlResultService,
        objectMapper = jacksonObjectMapper(),
        transactionTemplate = TransactionTemplate(transactionManager),
        adminNotifier = adminNotifier,
    )

    private fun resultMessage(
        receipt: String,
        towerId: Long,
        crawlerResultCode: String = CrawlerResultCode.NAVIGATION_TIMEOUT.name,
    ): QueueResultMessageDto {
        return QueueResultMessageDto(
            receipt = receipt,
            content = """
                {"towerId":$towerId,"requestedUrl":"https://example.com","jobStartedAt":"2026-11-03T01:00:00.123456",
                "crawlingStartedAt":"2026-11-03T01:00:01.000Z","crawlingEndedAt":"2026-11-03T01:00:31.000Z",
                "triggeredByMemberId":null,"crawlerResultCode":"$crawlerResultCode","finalUrl":null,"pageHttpStatusCode":null,"pageContent":null}
            """.trimIndent(),
        )
    }

    @Test
    fun `받은 결과를 반영한 뒤 큐에서 지움`() {
        // given
        whenever(crawlQueueClient.fetchCrawlResults()).thenReturn(listOf(resultMessage("receipt", towerId = 7L)))

        // when
        crawlResultConsumerService.applyCrawlResults()

        // then
        val appliedCrawlResult = argumentCaptor<CrawlResultMessageDto>()
        verify(crawlResultService).applyCrawlResult(appliedCrawlResult.capture())
        assertEquals(7L, appliedCrawlResult.firstValue.towerId)
        assertEquals(CrawlerResultCode.NAVIGATION_TIMEOUT, appliedCrawlResult.firstValue.crawlerResultCode)
        verify(crawlQueueClient).deleteCrawlResults(listOf("receipt"))
    }

    @Test
    fun `백엔드가 모르는 결과 코드는 UNKNOWN 으로 반영해 큐에서 지우고 운영자에게 받은 내용을 알림`() {
        // given
        whenever(crawlQueueClient.fetchCrawlResults())
            .thenReturn(listOf(resultMessage("receipt", towerId = 7L, crawlerResultCode = "ADDED_LATER")))

        // when
        crawlResultConsumerService.applyCrawlResults()

        // then
        val appliedCrawlResult = argumentCaptor<CrawlResultMessageDto>()
        verify(crawlResultService).applyCrawlResult(appliedCrawlResult.capture())
        assertEquals(CrawlerResultCode.UNKNOWN, appliedCrawlResult.firstValue.crawlerResultCode)
        verify(adminNotifier).sendWarningAlert(argThat { contains("ADDED_LATER") })
        verify(crawlQueueClient).deleteCrawlResults(listOf("receipt"))
    }

    @Test
    fun `형식이 잘못됐거나 반영하지 못한 결과는 큐에 남겨 다시 전달받고 나머지 결과만 지움`() {
        // given
        whenever(crawlQueueClient.fetchCrawlResults()).thenReturn(
            listOf(
                resultMessage("applied", towerId = 7L),
                QueueResultMessageDto(receipt = "malformed", content = "형식이 잘못된 결과"),
                resultMessage("apply-failed", towerId = 8L),
            ),
        )
        doThrow(IllegalStateException("DB 연결 끊김"))
            .whenever(crawlResultService).applyCrawlResult(argThat { towerId == 8L })

        // when
        crawlResultConsumerService.applyCrawlResults()

        // then
        verify(crawlQueueClient).deleteCrawlResults(listOf("applied"))
    }

    @Test
    fun `반영하지 못한 결과가 있으면 결과마다 운영자에게 알림을 보냄`() {
        // given
        whenever(crawlQueueClient.fetchCrawlResults()).thenReturn(
            listOf(
                resultMessage("applied", towerId = 7L),
                QueueResultMessageDto(receipt = "malformed", content = "형식이 잘못된 결과"),
            ),
        )

        // when
        crawlResultConsumerService.applyCrawlResults()

        // then
        verify(adminNotifier).sendErrorAlert(argThat { contains("형식이 잘못된 결과") }, any())
        verifyNoMoreInteractions(adminNotifier)
    }

    @Test
    fun `받은 결과가 없으면 큐에 지우기를 요청하지 않음`() {
        // given
        whenever(crawlQueueClient.fetchCrawlResults()).thenReturn(emptyList())

        // when
        crawlResultConsumerService.applyCrawlResults()

        // then
        verify(crawlQueueClient, never()).deleteCrawlResults(any())
    }
}
