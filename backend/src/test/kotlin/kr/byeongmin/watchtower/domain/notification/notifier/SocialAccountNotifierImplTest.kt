package kr.byeongmin.watchtower.domain.notification.notifier

import kr.byeongmin.watchtower.domain.auth.entity.DiscordAccount
import kr.byeongmin.watchtower.domain.member.entity.Member
import kr.byeongmin.watchtower.external.discord.client.DiscordClient
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify

class SocialAccountNotifierImplTest {
    private val discordClient = mock<DiscordClient>()
    private val socialAccountNotifier = SocialAccountNotifierImpl(discordClient)

    private val content = "알림 내용"
    private val discordUserId = "80351110224678912"
    private val discordAccount = DiscordAccount.of(mock<Member>(), discordUserId)

    @Test
    fun `Discord 계정에는 DM 채널로 내용을 그대로 보냄`() {
        /** when */
        socialAccountNotifier.send(discordAccount, content, null)

        /** then */
        verify(discordClient).sendMessage(discordUserId, content)
    }

    @Test
    fun `스크린샷이 있으면 Discord 계정에 DM 채널로 내용과 스크린샷을 함께 보냄`() {
        /** given */
        val screenshot = byteArrayOf(1, 2, 3)

        /** when */
        socialAccountNotifier.send(discordAccount, content, screenshot)

        /** then */
        verify(discordClient).sendMessageWithImageOrTextOnly(discordUserId, content, screenshot)
        verify(discordClient, never()).sendMessage(any(), any())
    }
}
