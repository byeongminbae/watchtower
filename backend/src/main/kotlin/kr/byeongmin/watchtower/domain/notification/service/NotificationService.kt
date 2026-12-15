package kr.byeongmin.watchtower.domain.notification.service

import io.github.oshai.kotlinlogging.KotlinLogging
import kr.byeongmin.watchtower.domain.auth.accessor.SocialAccountAccessor
import kr.byeongmin.watchtower.domain.auth.notifier.SocialAccountNotifier
import kr.byeongmin.watchtower.domain.member.entity.Member
import kr.byeongmin.watchtower.domain.notification.accessor.NotificationAccessor
import kr.byeongmin.watchtower.domain.notification.accessor.NotificationDeliveryAccessor
import kr.byeongmin.watchtower.domain.notification.entity.Notification
import kr.byeongmin.watchtower.domain.notification.entity.NotificationDelivery
import kr.byeongmin.watchtower.domain.notification.event.NotificationDeliverySucceededEvent
import kr.byeongmin.watchtower.domain.tower.vo.ScreenshotObjectName
import kr.byeongmin.watchtower.global.config.TimeProvider
import kr.byeongmin.watchtower.global.entity.persistedId
import kr.byeongmin.watchtower.global.port.messenger.RecipientUnreachableException
import kr.byeongmin.watchtower.global.port.storage.ObjectStorage
import org.springframework.context.ApplicationEventPublisher
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Service
import org.springframework.transaction.support.TransactionTemplate
import java.util.concurrent.TimeUnit

@Service
class NotificationService(
    private val notificationAccessor: NotificationAccessor,
    private val notificationDeliveryAccessor: NotificationDeliveryAccessor,
    private val socialAccountAccessor: SocialAccountAccessor,
    private val socialAccountNotifier: SocialAccountNotifier,
    private val objectStorage: ObjectStorage,
    private val transactionTemplate: TransactionTemplate,
    private val eventPublisher: ApplicationEventPublisher,
    private val timeProvider: TimeProvider,
) {
    private val logger = KotlinLogging.logger {}

    fun enqueueNotification(
        recipient: Member,
        content: String,
        currentHighlightedScreenshotObjectName: ScreenshotObjectName?,
        previousHighlightedScreenshotObjectName: ScreenshotObjectName?,
    ): Notification {
        val notification = notificationAccessor.save(
            Notification.of(
                recipient,
                content,
                currentHighlightedScreenshotObjectName,
                previousHighlightedScreenshotObjectName,
            ),
        )
        val now = timeProvider.now()
        val notificationDeliveries = socialAccountAccessor.findSocialAccountsOfMember(recipient.persistedId)
            .map { NotificationDelivery.of(notification, it, now) }

        notificationDeliveryAccessor.saveAll(notificationDeliveries)
        return notification
    }

    @Scheduled(fixedDelay = 5, timeUnit = TimeUnit.SECONDS)
    fun sendPendingDeliveries() {
        repeat(MAX_DELIVERIES_PER_RUN) {
            // 실패한것만 롤백하기 위해 limit 로 하나만 가져와서 처리함
            val isProcessed = transactionTemplate.execute { processNextDelivery() }
            if (!isProcessed) {
                return
            }
        }
    }

    private fun processNextDelivery(): Boolean {
        val now = timeProvider.now()
        val notificationDelivery = notificationDeliveryAccessor.findFirstSendableDeliveryForUpdate(now) ?: return false
        val notification = notificationDelivery.notification

        val isSent = try {
            val screenshots = notification.getAllScreenshotObjectNames().map { objectStorage.getObject(it) }
            notificationDelivery.socialAccount.sendNotification(
                socialAccountNotifier,
                notification.content,
                screenshots,
            )
            true
        } catch (_: RecipientUnreachableException) {
            notificationDelivery.markAbandoned(now)
            false
        } catch (exception: Exception) {
            notificationDelivery.scheduleRetry(now)
            if (notificationDelivery.isAbandoned()) {
                logger.error(exception) { "알림 재시도 한도 초과 notificationDeliveryId=${notificationDelivery.id}" }
            }
            false
        }
        if (isSent) {
            notificationDelivery.markSucceeded(now)
            eventPublisher.publishEvent(NotificationDeliverySucceededEvent(notification.persistedId, now))
        }
        return true
    }

    companion object {
        const val MAX_DELIVERIES_PER_RUN = 20
    }
}
