package kr.byeongmin.watchtower.domain.tower.service

import io.github.oshai.kotlinlogging.KotlinLogging
import kr.byeongmin.watchtower.domain.tower.dto.CrawlResultMessageDto.PageContent
import kr.byeongmin.watchtower.domain.tower.entity.Tower
import kr.byeongmin.watchtower.domain.tower.entity.TowerSnapshot
import kr.byeongmin.watchtower.domain.tower.vo.DetectionContent
import kr.byeongmin.watchtower.domain.tower.vo.HighlightableAreas
import kr.byeongmin.watchtower.domain.tower.vo.HighlightableAreasObjectName
import kr.byeongmin.watchtower.domain.tower.vo.HighlightedScreenshots
import kr.byeongmin.watchtower.domain.tower.vo.Screenshot
import kr.byeongmin.watchtower.domain.tower.vo.ScreenshotHighlight
import kr.byeongmin.watchtower.domain.tower.vo.ScreenshotObjectName
import kr.byeongmin.watchtower.global.port.storage.ObjectStorage
import kr.byeongmin.watchtower.global.utils.isNotNull
import kr.byeongmin.watchtower.global.utils.isNull
import org.springframework.http.MediaType
import org.springframework.stereotype.Service
import tools.jackson.databind.ObjectMapper
import tools.jackson.module.kotlin.readValue
import java.awt.Rectangle

@Service
class ScreenshotHighlightService(private val objectStorage: ObjectStorage, private val objectMapper: ObjectMapper) {
    private val logger = KotlinLogging.logger {}

    fun highlightChanges(
        tower: Tower,
        previousSnapshot: TowerSnapshot,
        previousDetectionContent: DetectionContent,
        pageContent: PageContent,
        currentDetectionContent: DetectionContent,
    ): HighlightedScreenshots {
        return HighlightedScreenshots(
            current = trySaveHighlightedScreenshot(
                screenshotObjectName = pageContent.screenshotObjectName,
                comparedScreenshotObjectName = previousSnapshot.screenshotObjectName,
                highlightableAreasObjectName = pageContent.highlightableAreasObjectName,
                highlightedScreenshotObjectName = pageContent.screenshotObjectName?.toHighlighted(),
            ) { tower.findChangedAreas(previousDetectionContent, currentDetectionContent, it) },
            previous = trySaveHighlightedScreenshot(
                screenshotObjectName = previousSnapshot.screenshotObjectName,
                comparedScreenshotObjectName = pageContent.screenshotObjectName,
                highlightableAreasObjectName = previousSnapshot.highlightableAreasObjectName,
                highlightedScreenshotObjectName = pageContent.screenshotObjectName?.toPreviousHighlighted(),
            ) { tower.findDisappearedAreas(previousDetectionContent, currentDetectionContent, it) },
        )
    }

    private fun trySaveHighlightedScreenshot(
        screenshotObjectName: ScreenshotObjectName?,
        comparedScreenshotObjectName: ScreenshotObjectName?,
        highlightableAreasObjectName: HighlightableAreasObjectName?,
        highlightedScreenshotObjectName: ScreenshotObjectName?,
        findAreasToHighlight: (HighlightableAreas) -> List<Rectangle>,
    ): ScreenshotHighlight {
        if (screenshotObjectName.isNull() || comparedScreenshotObjectName.isNull()) {
            return ScreenshotHighlight.NOT_HIGHLIGHTED
        }
        if (highlightableAreasObjectName.isNull() || highlightedScreenshotObjectName.isNull()) {
            return ScreenshotHighlight.NOT_HIGHLIGHTED
        }
        return try {
            val areasToHighlight = findAreasToHighlight(
                objectMapper.readValue<HighlightableAreas>(objectStorage.getObject(highlightableAreasObjectName)),
            )
            if (areasToHighlight.isEmpty()) {
                return ScreenshotHighlight.NOT_HIGHLIGHTED
            }

            val screenshot = Screenshot.from(screenshotObjectName, objectStorage.getObject(screenshotObjectName))
            val comparedScreenshot =
                Screenshot.from(comparedScreenshotObjectName, objectStorage.getObject(comparedScreenshotObjectName))
            val highlightedScreenshot = screenshot.toHighlightedChanges(comparedScreenshot, areasToHighlight)
            when {
                highlightedScreenshot.isNotNull() -> {
                    objectStorage.putObject(
                        highlightedScreenshotObjectName,
                        highlightedScreenshot.toPng(),
                        MediaType.IMAGE_PNG_VALUE,
                    )
                    ScreenshotHighlight.from(highlightedScreenshotObjectName)
                }

                screenshot.hasHighlightAreaBeyondBottom(areasToHighlight) ->
                    ScreenshotHighlight.OUTSIDE_SCREENSHOT

                else -> ScreenshotHighlight.NOT_HIGHLIGHTED
            }
        } catch (exception: Exception) {
            logger.error(exception) {
                "변경 영역 스크린샷 저장 실패 screenshotObjectName=${highlightedScreenshotObjectName.value}"
            }
            ScreenshotHighlight.NOT_HIGHLIGHTED
        }
    }
}
