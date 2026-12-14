package kr.byeongmin.watchtower.domain.tower.service

import io.github.oshai.kotlinlogging.KotlinLogging
import kr.byeongmin.watchtower.domain.tower.dto.CrawlResultMessageDto
import kr.byeongmin.watchtower.global.port.queue.MessageQueue
import kr.byeongmin.watchtower.global.port.queue.ReceivedMessage
import kr.byeongmin.watchtower.global.port.storage.ObjectStorage
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Service
import org.springframework.transaction.support.TransactionTemplate
import java.util.concurrent.TimeUnit

@Service
class CrawlResultConsumerService(
    private val crawlResultQueue: MessageQueue<CrawlResultMessageDto>,
    private val crawlResultService: CrawlResultService,
    private val objectStorage: ObjectStorage,
    private val transactionTemplate: TransactionTemplate,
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
        try {
            val crawlResult = resultMessage.readContent()
            transactionTemplate.executeWithoutResult { crawlResultService.applyCrawlResult(crawlResult) }
            crawlResult.pageContent?.highlightableAreasObjectName?.let { objectStorage.deleteObject(it) }
            if (crawlResult.hasUnknownResultCode()) {
                logger.warn { "크롤러와 백엔드간의 enum 불일치 발생 content=${resultMessage.rawContent}" }
            }
            return true
        } catch (exception: Exception) {
            logger.error(exception) { "크롤링 결과 반영 실패 content=${resultMessage.rawContent}" }
            return false
        }
    }
}
