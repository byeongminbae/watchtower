package kr.byeongmin.watchtower.domain.notification.service

import ch.qos.logback.classic.Level
import kr.byeongmin.watchtower.LogRecorder
import kr.byeongmin.watchtower.domain.auth.accessor.SocialAccountAccessor
import kr.byeongmin.watchtower.domain.auth.entity.SocialAccount
import kr.byeongmin.watchtower.domain.auth.notifier.SocialAccountNotifier
import kr.byeongmin.watchtower.domain.member.entity.Member
import kr.byeongmin.watchtower.domain.notification.accessor.NotificationAccessor
import kr.byeongmin.watchtower.domain.notification.accessor.NotificationDeliveryAccessor
import kr.byeongmin.watchtower.domain.notification.entity.Notification
import kr.byeongmin.watchtower.domain.notification.entity.NotificationDelivery
import kr.byeongmin.watchtower.domain.notification.event.NotificationDeliverySucceededEvent
import kr.byeongmin.watchtower.domain.tower.vo.ScreenshotObjectName
import kr.byeongmin.watchtower.global.config.TimeProvider
import kr.byeongmin.watchtower.global.port.messenger.RecipientUnreachableException
import kr.byeongmin.watchtower.global.port.storage.ObjectStorage
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.RegisterExtension
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.capture
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.doThrow
import org.mockito.kotlin.mock
import org.mockito.kotlin.spy
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.whenever
import org.springframework.context.ApplicationEventPublisher
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.TransactionStatus
import org.springframework.transaction.support.TransactionTemplate
import java.time.LocalDateTime
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class NotificationServiceTest {
    @JvmField
    @RegisterExtension
    val logRecorder = LogRecorder(NotificationService::class)

    private val notificationAccessor = mock<NotificationAccessor>()
    private val notificationDeliveryAccessor = mock<NotificationDeliveryAccessor>()
    private val socialAccountAccessor = mock<SocialAccountAccessor>()
    private val socialAccountNotifier = mock<SocialAccountNotifier>()
    private val objectStorage = mock<ObjectStorage>()
    private val eventPublisher = mock<ApplicationEventPublisher>()
    private val transactionManager = mock<PlatformTransactionManager> {
        on { getTransaction(any()) } doReturn mock<TransactionStatus>()
    }
    private val now = LocalDateTime.of(2026, 11, 21, 3, 0)
    private val timeProvider = mock<TimeProvider> {
        on { now() } doReturn now
    }
    private val notificationService = NotificationService(
        notificationAccessor = notificationAccessor,
        notificationDeliveryAccessor = notificationDeliveryAccessor,
        socialAccountAccessor = socialAccountAccessor,
        socialAccountNotifier = socialAccountNotifier,
        objectStorage = objectStorage,
        transactionTemplate = TransactionTemplate(transactionManager),
        eventPublisher = eventPublisher,
        timeProvider = timeProvider,
    )

    private val recipientId = 21L
    private val recipient = mock<Member> {
        on { id } doReturn recipientId
    }
    private val notificationId = 5L
    private val content = "알림 내용"
    private val currentHighlightedScreenshotObjectName =
        ScreenshotObjectName("towers/7/2026-11-03T01:00:01.000Z-highlighted.png")
    private val previousHighlightedScreenshotObjectName =
        ScreenshotObjectName("towers/7/2026-11-03T01:00:01.000Z-previous-highlighted.png")
    private val notification = spy(Notification.of(recipient, content, null)) {
        on { id } doReturn notificationId
    }
    private val socialAccount = mock<SocialAccount>()
    private val notificationDelivery = spy(NotificationDelivery.of(notification, socialAccount, now)) {
        on { id } doReturn 8L
    }

    private fun stubSendableUntilProcessed() {
        whenever(notificationDeliveryAccessor.findFirstSendableDeliveryForUpdate(now)).thenAnswer {
            if (notificationDelivery.succeededAt == null &&
                !notificationDelivery.isAbandoned()
            ) {
                notificationDelivery
            } else {
                null
            }
        }
    }

    @Test
    fun `알림을 요청하면 알림을 저장하고 받는 회원의 계정마다 바로 보낼 발송을 만든 뒤 저장한 알림을 돌려줌`() {
        // given
        val firstSocialAccount = mock<SocialAccount>()
        val secondSocialAccount = mock<SocialAccount>()
        whenever(notificationAccessor.save(any<Notification>())).thenReturn(notification)
        whenever(socialAccountAccessor.findSocialAccountsOfMember(recipientId))
            .thenReturn(listOf(firstSocialAccount, secondSocialAccount))

        // when
        val result = notificationService.enqueueNotification(
            recipient,
            content,
            currentHighlightedScreenshotObjectName,
            previousHighlightedScreenshotObjectName,
        )

        // then
        assertSame(notification, result)
        val savedNotification = argumentCaptor<Notification>()
        verify(notificationAccessor).save(savedNotification.capture())
        assertSame(recipient, savedNotification.firstValue.recipient)
        assertEquals(content, savedNotification.firstValue.content)
        assertEquals(
            currentHighlightedScreenshotObjectName,
            savedNotification.firstValue.currentHighlightedScreenshotObjectName,
        )
        assertEquals(
            previousHighlightedScreenshotObjectName,
            savedNotification.firstValue.previousHighlightedScreenshotObjectName,
        )
        val savedDeliveries = argumentCaptor<List<NotificationDelivery>>()
        verify(notificationDeliveryAccessor).saveAll(savedDeliveries.capture())
        assertEquals(
            listOf(firstSocialAccount, secondSocialAccount),
            savedDeliveries.firstValue.map { it.socialAccount },
        )
        assertTrue(savedDeliveries.firstValue.all { it.notification === notification && it.nextAttemptAt == now })
        verifyNoInteractions(socialAccountNotifier)
    }

    @Test
    fun `연결된 계정이 없는 회원의 알림은 발송 없이 알림만 저장함`() {
        // given
        whenever(notificationAccessor.save(any<Notification>())).thenReturn(notification)
        whenever(socialAccountAccessor.findSocialAccountsOfMember(recipientId)).thenReturn(emptyList())

        // when
        val result = notificationService.enqueueNotification(recipient, content, null, null)

        // then
        assertSame(notification, result)
        verify(notificationDeliveryAccessor).saveAll(emptyList())
    }

    @Test
    fun `보낼 발송은 계정에 맞는 방법으로 내용을 보내고 발송 성공 시각을 남긴 뒤 발송 성공 이벤트를 발행함`() {
        // given
        stubSendableUntilProcessed()

        // when
        notificationService.sendPendingDeliveries()

        // then
        verify(socialAccount).sendNotification(socialAccountNotifier, content, emptyList())
        assertEquals(now, notificationDelivery.succeededAt)
        verify(eventPublisher).publishEvent(NotificationDeliverySucceededEvent(notificationId, now))
    }

    @Test
    fun `사라진 곳과 바뀐 곳의 스크린샷이 모두 있는 알림은 사라진 곳을 먼저 해서 두 장을 내용과 함께 보냄`() {
        // given
        val screenshot = byteArrayOf(1, 2, 3)
        val previousScreenshot = byteArrayOf(4, 5, 6)
        val notificationWithScreenshot = spy(
            Notification.of(
                recipient,
                content,
                currentHighlightedScreenshotObjectName,
                previousHighlightedScreenshotObjectName,
            ),
        ) {
            on { id } doReturn notificationId
        }
        val deliveryWithScreenshot = NotificationDelivery.of(notificationWithScreenshot, socialAccount, now)
        whenever(
            notificationDeliveryAccessor.findFirstSendableDeliveryForUpdate(now),
        ).thenReturn(deliveryWithScreenshot, null)
        whenever(objectStorage.getObject(currentHighlightedScreenshotObjectName)).thenReturn(screenshot)
        whenever(objectStorage.getObject(previousHighlightedScreenshotObjectName)).thenReturn(previousScreenshot)

        // when
        notificationService.sendPendingDeliveries()

        // then
        verify(socialAccount).sendNotification(
            socialAccountNotifier,
            content,
            listOf(previousScreenshot, screenshot),
        )
        assertEquals(now, deliveryWithScreenshot.succeededAt)
    }

    @Test
    fun `보낼 발송이 없으면 아무것도 보내지 않음`() {
        // given
        whenever(notificationDeliveryAccessor.findFirstSendableDeliveryForUpdate(now)).thenReturn(null)

        // when
        notificationService.sendPendingDeliveries()

        // then
        verifyNoInteractions(socialAccount, eventPublisher)
    }

    @Test
    fun `한 번 실행할 때 정해진 개수까지만 발송함`() {
        // given
        whenever(notificationDeliveryAccessor.findFirstSendableDeliveryForUpdate(now)).thenReturn(notificationDelivery)

        // when
        notificationService.sendPendingDeliveries()

        // then
        verify(
            socialAccount,
            times(NotificationService.MAX_DELIVERIES_PER_RUN),
        ).sendNotification(socialAccountNotifier, content, emptyList())
    }

    @Test
    fun `알림을 받을 수 없는 계정의 발송은 재시도하지 않고 포기함`() {
        // given
        stubSendableUntilProcessed()
        doThrow(RecipientUnreachableException(RuntimeException("DM 차단")))
            .whenever(socialAccount).sendNotification(socialAccountNotifier, content, emptyList())

        // when
        notificationService.sendPendingDeliveries()

        // then
        assertEquals(now, notificationDelivery.abandonedAt)
        assertEquals(0, notificationDelivery.failedAttemptCount)
        verifyNoInteractions(eventPublisher)
        assertEquals(emptyList(), logRecorder.findMessages(Level.ERROR))
    }

    @Test
    fun `일시적인 오류로 보내지 못한 발송은 지수 백오프로 계산한 시각에 다시 보냄`() {
        // given
        whenever(
            notificationDeliveryAccessor.findFirstSendableDeliveryForUpdate(now),
        ).thenReturn(notificationDelivery, null)
        doThrow(RuntimeException("외부 서비스 실패"))
            .whenever(socialAccount).sendNotification(socialAccountNotifier, content, emptyList())

        // when
        notificationService.sendPendingDeliveries()

        // then
        assertEquals(1, notificationDelivery.failedAttemptCount)
        assertTrue(
            notificationDelivery.nextAttemptAt in
                now.plus(
                    NotificationDelivery.RETRY_INITIAL_INTERVAL,
                )..now.plus(NotificationDelivery.RETRY_INITIAL_INTERVAL).plus(NotificationDelivery.RETRY_JITTER),
        )
        assertNull(notificationDelivery.succeededAt)
        assertNull(notificationDelivery.abandonedAt)
        verifyNoInteractions(eventPublisher)
        assertEquals(emptyList(), logRecorder.findMessages(Level.ERROR))
    }

    @Test
    fun `재시도 한도를 넘겨도 보내지 못한 발송은 포기하고 오류 로그를 남김`() {
        // given
        stubSendableUntilProcessed()
        val exception = RuntimeException("외부 서비스 실패")
        doThrow(exception).whenever(socialAccount).sendNotification(socialAccountNotifier, content, emptyList())

        // when
        notificationService.sendPendingDeliveries()

        // then
        assertTrue(notificationDelivery.isAbandoned())
        assertEquals(NotificationDelivery.MAX_RETRY_COUNT.toInt() + 1, notificationDelivery.failedAttemptCount)
        verify(socialAccount, times(NotificationDelivery.MAX_RETRY_COUNT.toInt() + 1))
            .sendNotification(socialAccountNotifier, content, emptyList())
        assertEquals(listOf(exception), logRecorder.findLoggedExceptions())
    }
}
