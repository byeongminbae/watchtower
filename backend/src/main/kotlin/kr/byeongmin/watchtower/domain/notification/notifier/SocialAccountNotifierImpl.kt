package kr.byeongmin.watchtower.domain.notification.notifier

import kr.byeongmin.watchtower.domain.auth.entity.DiscordAccount
import kr.byeongmin.watchtower.domain.auth.notifier.SocialAccountNotifier
import kr.byeongmin.watchtower.external.discord.client.DiscordClient
import kr.byeongmin.watchtower.global.utils.isNull
import org.springframework.stereotype.Component

@Component
class SocialAccountNotifierImpl(
    private val discordClient: DiscordClient
) : SocialAccountNotifier {
    override fun send(discordAccount: DiscordAccount, content: String, screenshot: ByteArray?) {
        if (screenshot.isNull()) {
            discordClient.sendMessage(discordAccount.providerId, content)
            return
        }
        discordClient.sendMessageWithImageOrTextOnly(discordAccount.providerId, content, screenshot)
    }
}
