package kr.byeongmin.watchtower.domain.tower.service

import io.github.oshai.kotlinlogging.KotlinLogging
import kr.byeongmin.watchtower.domain.member.accessor.MemberAccessor
import kr.byeongmin.watchtower.domain.notification.entity.Notification
import kr.byeongmin.watchtower.domain.tower.accessor.TowerAccessor
import kr.byeongmin.watchtower.domain.tower.accessor.TowerRequestHistoryAccessor
import kr.byeongmin.watchtower.domain.tower.accessor.TowerSnapshotAccessor
import kr.byeongmin.watchtower.domain.tower.client.TextDiffSummaryClient
import kr.byeongmin.watchtower.domain.tower.client.CrawlQueueClient
import kr.byeongmin.watchtower.domain.tower.client.SnapshotStorageClient
import kr.byeongmin.watchtower.domain.tower.dto.CrawlResultMessageDto
import kr.byeongmin.watchtower.domain.tower.dto.CrawlResultMessageDto.PageContent
import kr.byeongmin.watchtower.domain.tower.dto.QueueResultMessageDto
import kr.byeongmin.watchtower.domain.tower.entity.Tower
import kr.byeongmin.watchtower.domain.tower.entity.TowerRequestHistory
import kr.byeongmin.watchtower.domain.tower.entity.TowerSnapshot
import kr.byeongmin.watchtower.domain.tower.sender.TowerNotificationSender
import kr.byeongmin.watchtower.domain.tower.vo.DetectionContent
import kr.byeongmin.watchtower.domain.tower.vo.TextDiff
import kr.byeongmin.watchtower.global.alert.AdminNotifier
import kr.byeongmin.watchtower.global.config.TimeProvider
import kr.byeongmin.watchtower.global.utils.forceNotNull
import kr.byeongmin.watchtower.global.utils.isNull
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
    private val towerAccessor: TowerAccessor,
    private val towerSnapshotAccessor: TowerSnapshotAccessor,
    private val towerRequestHistoryAccessor: TowerRequestHistoryAccessor,
    private val memberAccessor: MemberAccessor,
    private val towerNotificationSender: TowerNotificationSender,
    private val snapshotStorageClient: SnapshotStorageClient,
    private val textDiffSummaryClient: TextDiffSummaryClient,
    private val objectMapper: ObjectMapper,
    private val transactionTemplate: TransactionTemplate,
    private val adminNotifier: AdminNotifier,
    private val timeProvider: TimeProvider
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
            transactionTemplate.executeWithoutResult {
                if (isCrawlResultAlreadyApplied(crawlResult)) {
                    return@executeWithoutResult
                }
                val tower = towerAccessor.findTower(crawlResult.towerId) ?: return@executeWithoutResult
                if (crawlResult.isOutdated(tower.lastFetchedAt)) {
                    crawlResult.pageContent?.let { deletePageContentObjects(it) }
                    return@executeWithoutResult
                }
                val requestHistory = applyCrawlResult(tower, crawlResult)
                if (!crawlResult.isCrawlingSucceed()) {
                    return@executeWithoutResult
                }

                val pageContent = crawlResult.pageContent.forceNotNull()
                val textObjectName = pageContent.textObjectName ?: return@executeWithoutResult
                val previousSnapshot = towerSnapshotAccessor.findLatestSnapshot(crawlResult.towerId)
                if (previousSnapshot.isNull()) {
                    saveSnapshot(requestHistory, pageContent, textObjectName, isChangeDetected = false)
                    return@executeWithoutResult
                }

                val previousDetectionContent = toDetectionContent(previousSnapshot, tower)
                val currentDetectionContent = toDetectionContent(pageContent, textObjectName, tower)
                if (previousDetectionContent == currentDetectionContent) {
                    // 원래는 크롤러에서 걸러져야 하지만 과정이 원자적이지 않아 크롤링 도중 날짜무시를 켜면 여기에 걸릴 수 있음
                    deletePageContentObjects(pageContent)
                    return@executeWithoutResult
                }
                val hasDifferentText = previousDetectionContent.hasDifferentText(currentDetectionContent)
                val hasDifferentImage = previousDetectionContent.hasDifferentImage(currentDetectionContent)
                if (!tower.detectsChange(previous = previousDetectionContent, current = currentDetectionContent)) {
                    saveSnapshot(
                        requestHistory = requestHistory,
                        pageContent = pageContent,
                        textObjectName = textObjectName,
                        isChangeDetected = false,
                        hasDifferentText = hasDifferentText,
                        hasDifferentImage = hasDifferentImage
                    )
                    return@executeWithoutResult
                }

                val highlightedScreenshotObjectName = trySaveHighlightedScreenshot(
                    previousSnapshot,
                    pageContent
                )
                val aiDiffSummary = if (hasDifferentText && tower.watchesText()) {
                    summarizeTextChange(tower, previousDetectionContent, currentDetectionContent)
                } else {
                    null
                }
                val changeNotification = towerNotificationSender.sendChangeDetected(
                    tower,
                    aiDiffSummary,
                    hasDifferentImage,
                    highlightedScreenshotObjectName
                )
                saveSnapshot(
                    requestHistory = requestHistory,
                    pageContent = pageContent,
                    textObjectName = textObjectName,
                    isChangeDetected = true,
                    hasDifferentText = hasDifferentText,
                    hasDifferentImage = hasDifferentImage,
                    highlightedScreenshotObjectName = highlightedScreenshotObjectName,
                    aiDiffSummary = aiDiffSummary,
                    notification = changeNotification
                )
            }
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

    private fun isCrawlResultAlreadyApplied(crawlResult: CrawlResultMessageDto): Boolean {
        return towerRequestHistoryAccessor.isCrawlResultApplied(crawlResult.towerId, crawlResult.crawlingStartedAt)
    }

    private fun applyCrawlResult(tower: Tower, crawlResult: CrawlResultMessageDto): TowerRequestHistory {
        tower.recordCrawlResult(
            crawlingEndedAt = crawlResult.crawlingEndedAt,
            crawlerResultCode = crawlResult.crawlerResultCode,
            isCrawlingSucceed = crawlResult.isCrawlingSucceed()
        )
        val requestHistory = TowerRequestHistory.of(
            tower = tower,
            requestedUrl = crawlResult.requestedUrl,
            finalUrl = crawlResult.finalUrl,
            jobStartedAt = crawlResult.jobStartedAt,
            jobEndedAt = timeProvider.now(),
            crawlingStartedAt = crawlResult.crawlingStartedAt,
            crawlingEndedAt = crawlResult.crawlingEndedAt,
            triggeredBy = crawlResult.triggeredByMemberId?.let { memberAccessor.findMember(it) },
            crawlerResultCode = crawlResult.crawlerResultCode,
            pageHttpStatusCode = crawlResult.pageHttpStatusCode
        )
        towerRequestHistoryAccessor.save(requestHistory)
        return requestHistory
    }

    private fun saveSnapshot(
        requestHistory: TowerRequestHistory,
        pageContent: PageContent,
        textObjectName: String,
        isChangeDetected: Boolean,
        hasDifferentText: Boolean = false,
        hasDifferentImage: Boolean = false,
        highlightedScreenshotObjectName: String? = null,
        aiDiffSummary: String? = null,
        notification: Notification? = null
    ) {
        val towerSnapshot = TowerSnapshot.of(
            towerRequestHistory = requestHistory,
            textObjectName = textObjectName,
            textHash = pageContent.textHash,
            dateTimeIgnoredTextHash = pageContent.dateTimeIgnoredTextHash,
            detectionAreaSelector = pageContent.detectionAreaSelector,
            imageHash = pageContent.imageHash,
            isChangeDetected = isChangeDetected,
            hasDifferentText = hasDifferentText,
            hasDifferentImage = hasDifferentImage,
            screenshotObjectName = pageContent.screenshotObjectName,
            highlightedScreenshotObjectName = highlightedScreenshotObjectName,
            aiDiffSummary = aiDiffSummary,
            notification = notification
        )
        towerSnapshotAccessor.save(towerSnapshot)
    }

    private fun toDetectionContent(towerSnapshot: TowerSnapshot, tower: Tower): DetectionContent {
        return towerSnapshot.to(tower.ignoreDateTime) {
            snapshotStorageClient.getText(towerSnapshot.textObjectName)
        }
    }

    private fun toDetectionContent(pageContent: PageContent, textObjectName: String, tower: Tower): DetectionContent {
        return pageContent.to(tower.ignoreDateTime) {
            snapshotStorageClient.getText(textObjectName)
        }
    }

    private fun deletePageContentObjects(pageContent: PageContent) {
        pageContent.getAllObjectNames().forEach { snapshotStorageClient.deleteObject(it) }
    }

    private fun trySaveHighlightedScreenshot(
        previousSnapshot: TowerSnapshot,
        pageContent: PageContent
    ): String? {
        val previousScreenshotObjectName = previousSnapshot.screenshotObjectName
        val currentScreenshotObjectName = pageContent.screenshotObjectName
        if (previousScreenshotObjectName.isNull() || currentScreenshotObjectName.isNull()) {
            return null
        }
        try {
            val previousScreenshot = snapshotStorageClient.getScreenshot(previousScreenshotObjectName)
            val currentScreenshot = snapshotStorageClient.getScreenshot(currentScreenshotObjectName)

            currentScreenshot.highlightChangesFrom(previousScreenshot)

            val highlightedScreenshotObjectName = currentScreenshot.toHighlightedObjectName()
            snapshotStorageClient.saveScreenshot(highlightedScreenshotObjectName, currentScreenshot)

            return highlightedScreenshotObjectName
        } catch (exception: Exception) {
            val failureMessage = "변경 영역 스크린샷 저장 실패 screenshotObjectName=$currentScreenshotObjectName"
            logger.error(exception) { failureMessage }
            adminNotifier.sendErrorAlert(failureMessage, exception)
            return null
        }
    }

    private fun summarizeTextChange(
        tower: Tower,
        previousDetectionContent: DetectionContent,
        currentDetectionContent: DetectionContent
    ): String? {
        try {
            val textDiff = TextDiff.of(previousDetectionContent.text, currentDetectionContent.text)
            return textDiffSummaryClient.summarize(textDiff)
        } catch (exception: Exception) {
            val failureMessage = "AI 변경 요약 생성 실패 towerId=${tower.id}"
            logger.error(exception) { failureMessage }
            adminNotifier.sendErrorAlert(failureMessage, exception)
            return null
        }
    }
}
