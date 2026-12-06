package kr.byeongmin.watchtower.domain.tower.service

import io.github.oshai.kotlinlogging.KotlinLogging
import kr.byeongmin.watchtower.domain.tower.dto.CrawlResultMessageDto
import kr.byeongmin.watchtower.global.port.alert.AdminNotifier
import kr.byeongmin.watchtower.global.port.queue.MessageQueue
import kr.byeongmin.watchtower.global.port.queue.ReceivedMessage
import kr.byeongmin.watchtower.global.port.storage.ObjectStorage
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Service
import org.springframework.transaction.support.TransactionTemplate
import java.util.concurrent.TimeUnit

/** 크롤러가 결과 큐에 보낸 크롤링 결과를 타워에 반영. 큐 기능을 끈 환경에서는 결과 큐를 받지 않음 */
@Service
class CrawlResultConsumerService(
    private val crawlResultQueue: MessageQueue<CrawlResultMessageDto>,
    private val crawlResultService: CrawlResultService,
    private val objectStorage: ObjectStorage,
    private val transactionTemplate: TransactionTemplate,
    private val adminNotifier: AdminNotifier,
) {
    private val logger = KotlinLogging.logger {}

    @Scheduled(fixedDelay = 5, timeUnit = TimeUnit.SECONDS)
    fun applyCrawlResults() {
        val appliedResultMessages = crawlResultQueue.receiveMessages().filter { tryApplyInOwnTransaction(it) }
        if (appliedResultMessages.isNotEmpty()) {
            crawlResultQueue.deleteMessages(appliedResultMessages.map { it.receipt })
        }
    }

    private fun tryApplyInOwnTransaction(resultMessage: ReceivedMessage<CrawlResultMessageDto>): Boolean {
        val crawlResult = resultMessage.content
        try {
            transactionTemplate.executeWithoutResult { crawlResultService.applyCrawlResult(crawlResult) }
            crawlResult.pageContent?.highlightableAreasObjectName?.let { objectStorage.deleteObject(it) }
            if (crawlResult.hasUnknownResultCode()) {
                adminNotifier.sendWarningAlert("크롤러와 백엔드간의 enum 불일치 발생 content=${resultMessage.rawContent}")
            }
            return true
        } catch (exception: Exception) {
            val failureMessage = "크롤링 결과 반영 실패 content=${resultMessage.rawContent}"
            logger.error(exception) { failureMessage }
            adminNotifier.sendErrorAlert(failureMessage, exception)
            return false
        }
    }
}
