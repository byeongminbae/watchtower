package kr.byeongmin.watchtower.external.disabled

import kr.byeongmin.watchtower.external.discord.DiscordBotConfig
import kr.byeongmin.watchtower.global.port.messenger.DirectMessenger
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.stereotype.Component

@Component
@ConditionalOnProperty(name = [DiscordBotConfig.ENABLED_PROPERTY], havingValue = "false")
class DisabledDirectMessenger : DirectMessenger {
    override fun sendMessage(userId: String, content: String) {
        error(DISABLED_MESSAGE)
    }

    override fun sendMessageWithImagesOrTextOnly(userId: String, content: String, images: List<ByteArray>) {
        error(DISABLED_MESSAGE)
    }

    companion object {
        const val DISABLED_MESSAGE = "DM 을 보낼 Discord 봇을 끈 환경임"
    }
}
