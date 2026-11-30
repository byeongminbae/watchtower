package kr.byeongmin.watchtower.domain.notification.notifier

import kr.byeongmin.watchtower.domain.auth.entity.DiscordAccount
import kr.byeongmin.watchtower.domain.auth.error.SocialAccountError
import kr.byeongmin.watchtower.domain.auth.notifier.SocialAccountNotifier
import kr.byeongmin.watchtower.domain.notification.error.NotificationError
import kr.byeongmin.watchtower.external.discord.client.DiscordClient
import kr.byeongmin.watchtower.global.exception.BusinessException
import kr.byeongmin.watchtower.global.utils.isNull
import org.springframework.stereotype.Component

@Component
class SocialAccountNotifierImpl(
    private val discordClient: DiscordClient
) : SocialAccountNotifier {
    override fun send(discordAccount: DiscordAccount, content: String, screenshot: ByteArray?) {
        try {
            sendDirectMessage(discordAccount.providerId, content, screenshot)
        } catch (exception: BusinessException) {
            if (exception.error == SocialAccountError.DISCORD_DIRECT_MESSAGE_BLOCKED) {
                throw BusinessException(error = NotificationError.RECIPIENT_UNREACHABLE, cause = exception)
            }
            throw exception
        }
    }

    private fun sendDirectMessage(userId: String, content: String, screenshot: ByteArray?) {
        if (screenshot.isNull()) {
            discordClient.sendMessage(userId, content)
            return
        }
        try {
            discordClient.sendMessageWithImage(userId, content, screenshot)
        } catch (exception: BusinessException) {
            if (exception.error != SocialAccountError.DISCORD_ATTACHMENT_TOO_LARGE) {
                throw exception
            }
            discordClient.sendMessage(userId, content)
        }
    }
}
