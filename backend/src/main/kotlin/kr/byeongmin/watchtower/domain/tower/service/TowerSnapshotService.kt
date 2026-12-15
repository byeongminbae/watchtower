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
import kr.byeongmin.watchtower.domain.tower.vo.HighlightableAreas
import kr.byeongmin.watchtower.domain.tower.vo.Screenshot
import kr.byeongmin.watchtower.domain.tower.vo.ScreenshotHighlight
import kr.byeongmin.watchtower.domain.tower.vo.TextObjectName
import kr.byeongmin.watchtower.global.entity.persistedId
import kr.byeongmin.watchtower.global.port.storage.ObjectStorage
import kr.byeongmin.watchtower.global.utils.isNotNull
import kr.byeongmin.watchtower.global.utils.isNull
import org.springframework.http.MediaType
import org.springframework.stereotype.Service
import tools.jackson.databind.ObjectMapper
import tools.jackson.module.kotlin.readValue

@Service
class TowerSnapshotService(
    private val towerSnapshotAccessor: TowerSnapshotAccessor,
    private val towerNotificationSender: TowerNotificationSender,
    private val objectStorage: ObjectStorage,
    private val objectMapper: ObjectMapper,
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
                val highlightedScreenshot = trySaveHighlightedScreenshot(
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
                    highlightedScreenshot.objectName,
                )
                saveSnapshot(
                    requestHistory = requestHistory,
                    pageContent = pageContent,
                    textObjectName = textObjectName,
                    isChangeDetected = true,
                    hasDifferentText = hasDifferentText,
                    hasDifferentImage = hasDifferentImage,
                    highlightedScreenshot = highlightedScreenshot,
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
        highlightedScreenshot: ScreenshotHighlight = ScreenshotHighlight.NOT_HIGHLIGHTED,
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
            highlightedScreenshotObjectName = highlightedScreenshot.objectName,
            hasChangeOutsideScreenshot = highlightedScreenshot.hasChangeOutsideScreenshot,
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
    ): ScreenshotHighlight {
        val previousScreenshotObjectName =
            previousSnapshot.screenshotObjectName ?: return ScreenshotHighlight.NOT_HIGHLIGHTED
        val currentScreenshotObjectName = pageContent.screenshotObjectName ?: return ScreenshotHighlight.NOT_HIGHLIGHTED
        val highlightableAreasObjectName =
            pageContent.highlightableAreasObjectName ?: return ScreenshotHighlight.NOT_HIGHLIGHTED
        return try {
            val highlightableAreas =
                objectMapper.readValue<HighlightableAreas>(objectStorage.getObject(highlightableAreasObjectName))
            val areasToHighlight = tower.findAreasToHighlight(
                previous = previousDetectionContent,
                current = currentDetectionContent,
                highlightableAreas = highlightableAreas,
            )
            if (areasToHighlight.isEmpty()) {
                return ScreenshotHighlight.NOT_HIGHLIGHTED
            }

            val previousScreenshot =
                Screenshot.from(previousScreenshotObjectName, objectStorage.getObject(previousScreenshotObjectName))
            val currentScreenshot =
                Screenshot.from(currentScreenshotObjectName, objectStorage.getObject(currentScreenshotObjectName))
            val highlightedScreenshot = currentScreenshot.toHighlightedChanges(previousScreenshot, areasToHighlight)
            when {
                highlightedScreenshot.isNotNull() -> {
                    val highlightedScreenshotObjectName = currentScreenshotObjectName.toHighlighted()
                    objectStorage.putObject(
                        highlightedScreenshotObjectName,
                        highlightedScreenshot.toPng(),
                        MediaType.IMAGE_PNG_VALUE,
                    )
                    ScreenshotHighlight.from(highlightedScreenshotObjectName)
                }

                currentScreenshot.hasHighlightAreaBeyondBottom(areasToHighlight) ->
                    ScreenshotHighlight.OUTSIDE_SCREENSHOT

                else -> ScreenshotHighlight.NOT_HIGHLIGHTED
            }
        } catch (exception: Exception) {
            logger.error(exception) { "변경 영역 스크린샷 저장 실패 screenshotObjectName=${currentScreenshotObjectName.value}" }
            ScreenshotHighlight.NOT_HIGHLIGHTED
        }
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
