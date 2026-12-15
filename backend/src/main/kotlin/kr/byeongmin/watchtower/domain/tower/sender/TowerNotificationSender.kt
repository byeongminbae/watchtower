package kr.byeongmin.watchtower.domain.tower.sender

import kr.byeongmin.watchtower.domain.notification.entity.Notification
import kr.byeongmin.watchtower.domain.notification.service.NotificationService
import kr.byeongmin.watchtower.domain.tower.entity.Tower
import kr.byeongmin.watchtower.domain.tower.vo.ScreenshotObjectName
import kr.byeongmin.watchtower.global.utils.forceNotNull
import kr.byeongmin.watchtower.global.utils.isNull
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Component
import java.time.ZoneOffset

@Component
class TowerNotificationSender(
    private val notificationService: NotificationService,
    @Value("\${watchtower.frontend-url}") private val frontendUrl: String,
) {
    fun sendChangeDetected(
        tower: Tower,
        aiDiffSummary: String?,
        hasDifferentImage: Boolean,
        currentHighlightedScreenshotObjectName: ScreenshotObjectName?,
        previousHighlightedScreenshotObjectName: ScreenshotObjectName?,
    ): Notification {
        val aiDiffSummaryLine = aiDiffSummary
            ?.let { "> \u2728\uFE0F **AI 요약** ${it.lines().joinToString("\n> ")}\n" }
            .orEmpty()
        val differentImageLine = if (hasDifferentImage) {
            "> \uD83D\uDDBC\uFE0F **이미지 변화** 페이지의 이미지가 바뀌었어요\n"
        } else {
            ""
        }
        val previousHighlightedScreenshotLine = when {
            previousHighlightedScreenshotObjectName.isNull() -> ""

            currentHighlightedScreenshotObjectName.isNull() ->
                "> \uD83D\uDCF8 **스크린샷** 바뀌기 전 화면에서 키워드가 사라진 곳을 칠했어요\n"

            else ->
                "> \uD83D\uDCF8 **스크린샷** 첫 번째는 바뀌기 전 화면에서 키워드가 사라진 곳, " +
                    "두 번째는 지금 화면에서 새로 생기거나 바뀐 곳을 칠했어요\n"
        }
        return notificationService.enqueueNotification(
            recipient = tower.createdBy,
            content = "### ${tower.createdBy.nickname} 님! [${tower.name.value}] 에서 방금 전 변화가 감지됐어요!\n" +
                aiDiffSummaryLine +
                differentImageLine +
                previousHighlightedScreenshotLine +
                "> \uD83D\uDD59 **감지된 시각** <t:${
                    tower.lastFetchedAt.forceNotNull().toEpochSecond(ZoneOffset.UTC)
                }:f>\n" +
                "> \uD83D\uDC40 **대상 페이지** <${tower.url.value}>\n" +
                "$frontendUrl/towers/${tower.id}",
            currentHighlightedScreenshotObjectName = currentHighlightedScreenshotObjectName,
            previousHighlightedScreenshotObjectName = previousHighlightedScreenshotObjectName,
        )
    }
}
