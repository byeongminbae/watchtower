package kr.byeongmin.watchtower.domain.notification.notifier

import kr.byeongmin.watchtower.domain.auth.entity.DiscordAccount
import kr.byeongmin.watchtower.domain.member.entity.Member
import kr.byeongmin.watchtower.global.port.messenger.DirectMessenger
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify

class SocialAccountNotifierImplTest {
    private val directMessenger = mock<DirectMessenger>()
    private val socialAccountNotifier = SocialAccountNotifierImpl(directMessenger)

    private val content = "알림 내용"
    private val discordUserId = "80351110224678912"
    private val discordAccount = DiscordAccount.of(mock<Member>(), discordUserId)

    @Test
    fun `Discord 계정에는 DM 채널로 내용을 그대로 보냄`() {
        // when
        socialAccountNotifier.send(discordAccount, content, emptyList())

        // then
        verify(directMessenger).sendMessage(discordUserId, content)
    }

    @Test
    fun `스크린샷이 있으면 Discord 계정에 DM 채널로 내용과 스크린샷을 함께 보냄`() {
        // given
        val screenshots = listOf(byteArrayOf(1, 2, 3), byteArrayOf(4, 5, 6))

        // when
        socialAccountNotifier.send(discordAccount, content, screenshots)

        // then
        verify(directMessenger).sendMessageWithImagesOrTextOnly(discordUserId, content, screenshots)
        verify(directMessenger, never()).sendMessage(any(), any())
    }
}
