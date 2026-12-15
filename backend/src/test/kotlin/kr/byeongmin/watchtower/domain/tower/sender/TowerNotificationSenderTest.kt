package kr.byeongmin.watchtower.domain.tower.sender

import kr.byeongmin.watchtower.domain.member.entity.Member
import kr.byeongmin.watchtower.domain.notification.entity.Notification
import kr.byeongmin.watchtower.domain.notification.service.NotificationService
import kr.byeongmin.watchtower.domain.tower.dto.TowerCreateRequestDto
import kr.byeongmin.watchtower.domain.tower.vo.ScreenshotObjectName
import kr.byeongmin.watchtower.domain.tower.vo.TowerName
import kr.byeongmin.watchtower.domain.tower.vo.TowerUrl
import org.junit.jupiter.api.Test
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.spy
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.time.Duration
import java.time.LocalDateTime
import kotlin.test.assertSame

class TowerNotificationSenderTest {
    private val notificationService = mock<NotificationService>()
    private val towerNotificationSender = TowerNotificationSender(
        notificationService = notificationService,
        frontendUrl = "https://watchtower.example",
    )
    private val owner = mock<Member> {
        on { nickname } doReturn "넬리"
    }
    private val tower = spy(
        TowerCreateRequestDto(
            name = TowerName("채용 공고"),
            url = TowerUrl.from("https://example.com/jobs"),
            fetchInterval = Duration.ofMinutes(10),
            includeInStat = true,
        ).to(owner),
    ) {
        on { id } doReturn 9L
        on { lastFetchedAt } doReturn LocalDateTime.of(2026, 11, 22, 3, 0)
    }

    @Test
    fun `변경 알림은 타워 주인에게 Discord 마크다운으로 AI 요약과 감지 내용, 상세 화면 링크를 보내고 달라진 영역 스크린샷을 첨부한 뒤 저장한 알림을 돌려줌`() {
        // given
        val currentHighlightedScreenshotObjectName =
            ScreenshotObjectName("towers/9/2026-11-22T03:00:00.000Z-highlighted.png")
        val notification = mock<Notification>()
        whenever(
            notificationService.enqueueNotification(
                owner,
                "### 넬리 님! [채용 공고] 에서 방금 전 변화가 감지됐어요!\n" +
                    "> \u2728\uFE0F **AI 요약** 새 채용 공고가 올라왔어요\n" +
                    "> \uD83D\uDD59 **감지된 시각** <t:1795316400:f>\n" +
                    "> \uD83D\uDC40 **대상 페이지** <https://example.com/jobs>\n" +
                    "https://watchtower.example/towers/9",
                currentHighlightedScreenshotObjectName,
                null,
            ),
        ).thenReturn(notification)

        // when
        val result = towerNotificationSender.sendChangeDetected(
            tower,
            "새 채용 공고가 올라왔어요",
            false,
            currentHighlightedScreenshotObjectName,
            null,
        )

        // then
        assertSame(notification, result)
    }

    @Test
    fun `AI 요약이 없으면 요약 줄을 빼고 변경 알림을 보냄`() {
        // when
        towerNotificationSender.sendChangeDetected(tower, null, false, null, null)

        // then
        verify(notificationService).enqueueNotification(
            owner,
            "### 넬리 님! [채용 공고] 에서 방금 전 변화가 감지됐어요!\n" +
                "> \uD83D\uDD59 **감지된 시각** <t:1795316400:f>\n" +
                "> \uD83D\uDC40 **대상 페이지** <https://example.com/jobs>\n" +
                "https://watchtower.example/towers/9",
            null,
            null,
        )
    }

    @Test
    fun `AI 요약이 여러 줄이면 줄마다 인용 표시를 붙여 변경 알림을 보냄`() {
        // when
        towerNotificationSender.sendChangeDetected(tower, "새 채용 공고가 올라왔어요\n마감된 공고가 내려갔어요", false, null, null)

        // then
        verify(notificationService).enqueueNotification(
            owner,
            "### 넬리 님! [채용 공고] 에서 방금 전 변화가 감지됐어요!\n" +
                "> \u2728\uFE0F **AI 요약** 새 채용 공고가 올라왔어요\n" +
                "> 마감된 공고가 내려갔어요\n" +
                "> \uD83D\uDD59 **감지된 시각** <t:1795316400:f>\n" +
                "> \uD83D\uDC40 **대상 페이지** <https://example.com/jobs>\n" +
                "https://watchtower.example/towers/9",
            null,
            null,
        )
    }

    @Test
    fun `이미지가 바뀌었으면 AI 요약 줄과 별개로 이미지 변화 줄을 넣어 변경 알림을 보냄`() {
        // when
        towerNotificationSender.sendChangeDetected(tower, "새 채용 공고가 올라왔어요", true, null, null)

        // then
        verify(notificationService).enqueueNotification(
            owner,
            "### 넬리 님! [채용 공고] 에서 방금 전 변화가 감지됐어요!\n" +
                "> \u2728\uFE0F **AI 요약** 새 채용 공고가 올라왔어요\n" +
                "> \uD83D\uDDBC\uFE0F **이미지 변화** 페이지의 이미지가 바뀌었어요\n" +
                "> \uD83D\uDD59 **감지된 시각** <t:1795316400:f>\n" +
                "> \uD83D\uDC40 **대상 페이지** <https://example.com/jobs>\n" +
                "https://watchtower.example/towers/9",
            null,
            null,
        )
    }

    @Test
    fun `사라진 곳을 칠한 스크린샷만 있으면 바뀌기 전 화면이라고 알림`() {
        // given
        val previousHighlightedScreenshotObjectName =
            ScreenshotObjectName("towers/9/2026-11-22T03:00:00.000Z-previous-highlighted.png")

        // when
        towerNotificationSender.sendChangeDetected(tower, null, false, null, previousHighlightedScreenshotObjectName)

        // then
        verify(notificationService).enqueueNotification(
            owner,
            "### 넬리 님! [채용 공고] 에서 방금 전 변화가 감지됐어요!\n" +
                "> \uD83D\uDCF8 **스크린샷** 바뀌기 전 화면에서 키워드가 사라진 곳을 칠했어요\n" +
                "> \uD83D\uDD59 **감지된 시각** <t:1795316400:f>\n" +
                "> \uD83D\uDC40 **대상 페이지** <https://example.com/jobs>\n" +
                "https://watchtower.example/towers/9",
            null,
            previousHighlightedScreenshotObjectName,
        )
    }

    @Test
    fun `사라진 곳과 바뀐 곳을 칠한 스크린샷이 모두 있으면 어느 화면이 먼저인지 알림`() {
        // given
        val currentHighlightedScreenshotObjectName =
            ScreenshotObjectName("towers/9/2026-11-22T03:00:00.000Z-highlighted.png")
        val previousHighlightedScreenshotObjectName =
            ScreenshotObjectName("towers/9/2026-11-22T03:00:00.000Z-previous-highlighted.png")

        // when
        towerNotificationSender.sendChangeDetected(
            tower,
            null,
            false,
            currentHighlightedScreenshotObjectName,
            previousHighlightedScreenshotObjectName,
        )

        // then
        verify(notificationService).enqueueNotification(
            owner,
            "### 넬리 님! [채용 공고] 에서 방금 전 변화가 감지됐어요!\n" +
                "> \uD83D\uDCF8 **스크린샷** 첫 번째는 바뀌기 전 화면에서 키워드가 사라진 곳, " +
                "두 번째는 지금 화면에서 새로 생기거나 바뀐 곳을 칠했어요\n" +
                "> \uD83D\uDD59 **감지된 시각** <t:1795316400:f>\n" +
                "> \uD83D\uDC40 **대상 페이지** <https://example.com/jobs>\n" +
                "https://watchtower.example/towers/9",
            currentHighlightedScreenshotObjectName,
            previousHighlightedScreenshotObjectName,
        )
    }
}
