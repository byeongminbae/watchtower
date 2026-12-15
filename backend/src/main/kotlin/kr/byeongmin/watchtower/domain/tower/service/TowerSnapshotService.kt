package kr.byeongmin.watchtower.domain.tower.service

import io.github.oshai.kotlinlogging.KotlinLogging
import kr.byeongmin.watchtower.domain.notification.entity.Notification
import kr.byeongmin.watchtower.domain.tower.accessor.TowerSnapshotAccessor
import kr.byeongmin.watchtower.domain.tower.dto.CrawlResultMessageDto.PageContent
import kr.byeongmin.watchtower.domain.tower.entity.Tower
import kr.byeongmin.watchtower.domain.tower.entity.TowerRequestHistory
import kr.byeongmin.watchtower.domain.tower.entity.TowerSnapshot
import kr.byeongmin.watchtower.domain.tower.sender.TowerNotificationSender
import kr.byeongmin.watchtower.domain.tower.summarizer.TextDiffSummarizer
import kr.byeongmin.watchtower.domain.tower.vo.DetectionContent
import kr.byeongmin.watchtower.domain.tower.vo.HighlightedScreenshots
import kr.byeongmin.watchtower.domain.tower.vo.TextObjectName
import kr.byeongmin.watchtower.global.entity.persistedId
import kr.byeongmin.watchtower.global.port.storage.ObjectStorage
import kr.byeongmin.watchtower.global.utils.isNull
import org.springframework.stereotype.Service

@Service
class TowerSnapshotService(
    private val towerSnapshotAccessor: TowerSnapshotAccessor,
    private val towerNotificationSender: TowerNotificationSender,
    private val objectStorage: ObjectStorage,
    private val screenshotHighlightService: ScreenshotHighlightService,
    private val textDiffSummarizer: TextDiffSummarizer,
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
            getText(previousSnapshot.textObjectName)
        }
        val currentDetectionContent = pageContent.to(tower.ignoreDateTime) {
            getText(textObjectName)
        }
        val hasDifferentText = previousDetectionContent.hasDifferentText(currentDetectionContent)
        val hasDifferentImage = previousDetectionContent.hasDifferentImage(currentDetectionContent)
        when {
            previousDetectionContent == currentDetectionContent -> {
                // 원래는 크롤러에서 걸러져야 하지만 과정이 원자적이지 않아 크롤링 도중 날짜무시를 켜면 여기에 걸릴 수 있음
                deletePageContentObjects(pageContent)
            }

            tower.detectsChange(previous = previousDetectionContent, current = currentDetectionContent) -> {
                val highlightedScreenshots = screenshotHighlightService.highlightChanges(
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
                    highlightedScreenshots.current.objectName,
                    highlightedScreenshots.previous.objectName,
                )
                saveSnapshot(
                    requestHistory = requestHistory,
                    pageContent = pageContent,
                    textObjectName = textObjectName,
                    isChangeDetected = true,
                    hasDifferentText = hasDifferentText,
                    hasDifferentImage = hasDifferentImage,
                    highlightedScreenshots = highlightedScreenshots,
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
        pageContent.getAllObjectNames().forEach { objectStorage.deleteObject(it) }
    }

    private fun getText(objectName: TextObjectName): String {
        return objectStorage.getObject(objectName).toString(Charsets.UTF_8)
    }

    private fun saveSnapshot(
        requestHistory: TowerRequestHistory,
        pageContent: PageContent,
        textObjectName: TextObjectName,
        isChangeDetected: Boolean,
        hasDifferentText: Boolean = false,
        hasDifferentImage: Boolean = false,
        highlightedScreenshots: HighlightedScreenshots? = null,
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
            highlightableAreasObjectName = pageContent.highlightableAreasObjectName,
            currentHighlightedScreenshotObjectName = highlightedScreenshots?.current?.objectName,
            previousHighlightedScreenshotObjectName = highlightedScreenshots?.previous?.objectName,
            hasChangeOutsideScreenshot = highlightedScreenshots?.hasChangeOutsideScreenshot() ?: false,
            aiDiffSummary = aiDiffSummary,
            notification = notification,
        )
        towerSnapshotAccessor.save(towerSnapshot)
    }

    private fun summarizeTextChange(
        tower: Tower,
        previousDetectionContent: DetectionContent,
        currentDetectionContent: DetectionContent,
    ): String? {
        try {
            val textDiff = tower.findTextDiffToSummarize(previousDetectionContent, currentDetectionContent)
            return textDiff?.let { textDiffSummarizer.summarize(it) }
        } catch (exception: Exception) {
            logger.warn(exception) { "AI 변경 요약 생성 실패 towerId=${tower.id}" }
            return null
        }
    }
}
