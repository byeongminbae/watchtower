package kr.byeongmin.watchtower.domain.notification.notifier

import kr.byeongmin.watchtower.domain.auth.entity.DiscordAccount
import kr.byeongmin.watchtower.domain.auth.notifier.SocialAccountNotifier
import kr.byeongmin.watchtower.global.port.messenger.DirectMessenger
import kr.byeongmin.watchtower.global.utils.isNull
import org.springframework.stereotype.Component

@Component
class SocialAccountNotifierImpl(private val directMessenger: DirectMessenger) : SocialAccountNotifier {
    override fun send(discordAccount: DiscordAccount, content: String, screenshot: ByteArray?) {
        if (screenshot.isNull()) {
            directMessenger.sendMessage(discordAccount.providerId, content)
            return
        }
        directMessenger.sendMessageWithImageOrTextOnly(discordAccount.providerId, content, screenshot)
    }
}
