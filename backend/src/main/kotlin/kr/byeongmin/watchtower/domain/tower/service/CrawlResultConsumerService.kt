package kr.byeongmin.watchtower.domain.tower.service

import io.github.oshai.kotlinlogging.KotlinLogging
import kr.byeongmin.watchtower.domain.tower.client.CrawlQueueClient
import kr.byeongmin.watchtower.domain.tower.client.SnapshotStorageClient
import kr.byeongmin.watchtower.domain.tower.dto.CrawlResultMessageDto
import kr.byeongmin.watchtower.domain.tower.dto.QueueResultMessageDto
import kr.byeongmin.watchtower.global.alert.AdminNotifier
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Service
import org.springframework.transaction.support.TransactionTemplate
import tools.jackson.databind.ObjectMapper
import tools.jackson.module.kotlin.readValue
import java.util.concurrent.TimeUnit

/** 크롤러가 결과 큐에 보낸 크롤링 결과를 타워에 반영. 큐 기능을 끈 환경에서는 결과 큐를 받지 않음 */
@Service
@ConditionalOnProperty(name = [CrawlQueueClient.ENABLED_PROPERTY], havingValue = "true", matchIfMissing = true)
class CrawlResultConsumerService(
    private val crawlQueueClient: CrawlQueueClient,
    private val crawlResultService: CrawlResultService,
    private val snapshotStorageClient: SnapshotStorageClient,
    private val objectMapper: ObjectMapper,
    private val transactionTemplate: TransactionTemplate,
    private val adminNotifier: AdminNotifier,
) {
    private val logger = KotlinLogging.logger {}

    @Scheduled(fixedDelay = 5, timeUnit = TimeUnit.SECONDS)
    fun applyCrawlResults() {
        val appliedResultMessages = crawlQueueClient.fetchCrawlResults().filter { tryApplyInOwnTransaction(it) }
        if (appliedResultMessages.isNotEmpty()) {
            crawlQueueClient.deleteCrawlResults(appliedResultMessages.map { it.receipt })
        }
    }

    private fun tryApplyInOwnTransaction(queueResultMessage: QueueResultMessageDto): Boolean {
        try {
            val crawlResult = objectMapper.readValue<CrawlResultMessageDto>(queueResultMessage.content)
            transactionTemplate.executeWithoutResult { crawlResultService.applyCrawlResult(crawlResult) }
            crawlResult.pageContent?.highlightableAreasObjectName?.let { snapshotStorageClient.deleteObject(it) }
            if (crawlResult.hasUnknownResultCode()) {
                adminNotifier.sendWarningAlert("크롤러와 백엔드간의 enum 불일치 발생 content=${queueResultMessage.content}")
            }
            return true
        } catch (exception: Exception) {
            val failureMessage = "크롤링 결과 반영 실패 content=${queueResultMessage.content}"
            logger.error(exception) { failureMessage }
            adminNotifier.sendErrorAlert(failureMessage, exception)
            return false
        }
    }
}
