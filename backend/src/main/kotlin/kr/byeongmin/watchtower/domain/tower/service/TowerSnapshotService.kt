package kr.byeongmin.watchtower.domain.tower.service

import io.github.oshai.kotlinlogging.KotlinLogging
import kr.byeongmin.watchtower.domain.notification.entity.Notification
import kr.byeongmin.watchtower.domain.tower.accessor.TowerSnapshotAccessor
import kr.byeongmin.watchtower.domain.tower.client.CrawlQueueClient
import kr.byeongmin.watchtower.domain.tower.client.SnapshotStorageClient
import kr.byeongmin.watchtower.domain.tower.client.TextDiffSummaryClient
import kr.byeongmin.watchtower.domain.tower.dto.CrawlResultMessageDto.PageContent
import kr.byeongmin.watchtower.domain.tower.entity.Tower
import kr.byeongmin.watchtower.domain.tower.entity.TowerRequestHistory
import kr.byeongmin.watchtower.domain.tower.entity.TowerSnapshot
import kr.byeongmin.watchtower.domain.tower.sender.TowerNotificationSender
import kr.byeongmin.watchtower.domain.tower.vo.DetectionContent
import kr.byeongmin.watchtower.domain.tower.vo.ScreenshotObjectName
import kr.byeongmin.watchtower.domain.tower.vo.TextObjectName
import kr.byeongmin.watchtower.global.alert.AdminNotifier
import kr.byeongmin.watchtower.global.entity.persistedId
import kr.byeongmin.watchtower.global.utils.isNull
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.stereotype.Service

@Service
@ConditionalOnProperty(name = [CrawlQueueClient.ENABLED_PROPERTY], havingValue = "true", matchIfMissing = true)
class TowerSnapshotService(
    private val towerSnapshotAccessor: TowerSnapshotAccessor,
    private val towerNotificationSender: TowerNotificationSender,
    private val snapshotStorageClient: SnapshotStorageClient,
    private val textDiffSummaryClient: TextDiffSummaryClient,
    private val adminNotifier: AdminNotifier,
) {
    private val logger = KotlinLogging.logger {}

    fun recordSnapshot(tower: Tower, requestHistory: TowerRequestHistory, pageContent: PageContent) {
        val textObjectName = pageContent.textObjectName ?: return
        val previousSnapshot = towerSnapshotAccessor.findLatestSnapshot(tower.persistedId)
        if (previousSnapshot.isNull()) {
            saveSnapshot(requestHistory, pageContent, textObjectName, isChangeDetected = false)
            return
        }

        val previousDetectionContent = previousSnapshot.to(tower.ignoreDateTime) {
            snapshotStorageClient.getText(previousSnapshot.textObjectName)
        }
        val currentDetectionContent = pageContent.to(tower.ignoreDateTime) {
            snapshotStorageClient.getText(textObjectName)
        }
        val hasDifferentText = previousDetectionContent.hasDifferentText(currentDetectionContent)
        val hasDifferentImage = previousDetectionContent.hasDifferentImage(currentDetectionContent)
        when {
            previousDetectionContent == currentDetectionContent -> {
                // 원래는 크롤러에서 걸러져야 하지만 과정이 원자적이지 않아 크롤링 도중 날짜무시를 켜면 여기에 걸릴 수 있음
                deletePageContentObjects(pageContent)
            }

            tower.detectsChange(previous = previousDetectionContent, current = currentDetectionContent) -> {
                val highlightedScreenshotObjectName = trySaveHighlightedScreenshot(
                    tower = tower,
                    previousSnapshot = previousSnapshot,
                    previousDetectionContent = previousDetectionContent,
                    pageContent = pageContent,
                    currentDetectionContent = currentDetectionContent,
                )
                val aiDiffSummary = summarizeTextChange(tower, previousDetectionContent, currentDetectionContent)
                val changeNotification = towerNotificationSender.sendChangeDetected(
                    tower,
                    aiDiffSummary,
                    hasDifferentImage,
                    highlightedScreenshotObjectName,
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
                    notification = changeNotification,
                )
            }

            else -> saveSnapshot(
                requestHistory = requestHistory,
                pageContent = pageContent,
                textObjectName = textObjectName,
                isChangeDetected = false,
                hasDifferentText = hasDifferentText,
                hasDifferentImage = hasDifferentImage,
            )
        }
    }

    fun deletePageContentObjects(pageContent: PageContent) {
        pageContent.getAllObjectNames().forEach { snapshotStorageClient.deleteObject(it) }
    }

    private fun saveSnapshot(
        requestHistory: TowerRequestHistory,
        pageContent: PageContent,
        textObjectName: TextObjectName,
        isChangeDetected: Boolean,
        hasDifferentText: Boolean = false,
        hasDifferentImage: Boolean = false,
        highlightedScreenshotObjectName: ScreenshotObjectName? = null,
        aiDiffSummary: String? = null,
        notification: Notification? = null,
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
            notification = notification,
        )
        towerSnapshotAccessor.save(towerSnapshot)
    }

    private fun trySaveHighlightedScreenshot(
        tower: Tower,
        previousSnapshot: TowerSnapshot,
        previousDetectionContent: DetectionContent,
        pageContent: PageContent,
        currentDetectionContent: DetectionContent,
    ): ScreenshotObjectName? {
        val previousScreenshotObjectName = previousSnapshot.screenshotObjectName ?: return null
        val currentScreenshotObjectName = pageContent.screenshotObjectName ?: return null
        val highlightableAreasObjectName = pageContent.highlightableAreasObjectName ?: return null
        return try {
            val highlightableAreas = snapshotStorageClient.getHighlightableAreas(highlightableAreasObjectName)
            val areasToHighlight = tower.findAreasToHighlight(
                previous = previousDetectionContent,
                current = currentDetectionContent,
                highlightableAreas = highlightableAreas,
            )
            if (areasToHighlight.isEmpty()) {
                return null
            }

            val previousScreenshot = snapshotStorageClient.getScreenshot(previousScreenshotObjectName)
            val currentScreenshot = snapshotStorageClient.getScreenshot(currentScreenshotObjectName)
            currentScreenshot
                .toHighlightedChanges(previousScreenshot, areasToHighlight)
                ?.let { highlightedScreenshot ->
                    val highlightedScreenshotObjectName = currentScreenshotObjectName.toHighlighted()
                    snapshotStorageClient.saveScreenshot(highlightedScreenshotObjectName, highlightedScreenshot)
                    highlightedScreenshotObjectName
                }
        } catch (exception: Exception) {
            val failureMessage = "변경 영역 스크린샷 저장 실패 screenshotObjectName=${currentScreenshotObjectName.value}"
            logger.error(exception) { failureMessage }
            adminNotifier.sendErrorAlert(failureMessage, exception)
            null
        }
    }

    private fun summarizeTextChange(
        tower: Tower,
        previousDetectionContent: DetectionContent,
        currentDetectionContent: DetectionContent,
    ): String? {
        try {
            val textDiff = tower.findTextDiffToSummarize(previousDetectionContent, currentDetectionContent)
            return textDiff?.let { textDiffSummaryClient.summarize(it) }
        } catch (exception: Exception) {
            val failureMessage = "AI 변경 요약 생성 실패 towerId=${tower.id}"
            logger.error(exception) { failureMessage }
            adminNotifier.sendErrorAlert(failureMessage, exception)
            return null
        }
    }
}
