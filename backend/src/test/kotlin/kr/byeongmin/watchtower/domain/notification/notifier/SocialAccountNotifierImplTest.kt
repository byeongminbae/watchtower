package kr.byeongmin.watchtower.domain.notification.notifier

import kr.byeongmin.watchtower.domain.auth.entity.DiscordAccount
import kr.byeongmin.watchtower.domain.auth.error.SocialAccountError
import kr.byeongmin.watchtower.domain.member.entity.Member
import kr.byeongmin.watchtower.domain.notification.error.NotificationError
import kr.byeongmin.watchtower.external.discord.client.DiscordClient
import kr.byeongmin.watchtower.global.error.CommonError
import kr.byeongmin.watchtower.global.exception.BusinessException
import org.junit.jupiter.api.Test
import org.mockito.kotlin.doThrow
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame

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
        verify(discordClient).sendMessageWithImage(discordUserId, content, screenshot)
        verify(discordClient, never()).sendMessage(any(), any())
    }

    @Test
    fun `스크린샷이 Discord 가 받을 수 있는 첨부 크기를 넘으면 내용만 보냄`() {
        /** given */
        val screenshot = byteArrayOf(1, 2, 3)
        doThrow(BusinessException(SocialAccountError.DISCORD_ATTACHMENT_TOO_LARGE))
            .whenever(discordClient).sendMessageWithImage(discordUserId, content, screenshot)

        /** when */
        socialAccountNotifier.send(discordAccount, content, screenshot)

        /** then */
        verify(discordClient).sendMessage(discordUserId, content)
    }

    @Test
    fun `DM 을 막아 둔 Discord 계정에 보내면 받을 수 없는 계정 오류가 발생함`() {
        /** given */
        doThrow(BusinessException(SocialAccountError.DISCORD_DIRECT_MESSAGE_BLOCKED))
            .whenever(discordClient).sendMessage(discordUserId, content)

        /** when */
        val exception = assertFailsWith<BusinessException> {
            socialAccountNotifier.send(discordAccount, content, null)
        }

        /** then */
        assertEquals(NotificationError.RECIPIENT_UNREACHABLE, exception.error)
    }

    @Test
    fun `그 밖의 Discord 오류는 그대로 다시 던짐`() {
        /** given */
        val discordError = BusinessException(CommonError.EXTERNAL_API_ERROR)
        doThrow(discordError).whenever(discordClient).sendMessage(discordUserId, content)

        /** when */
        val exception = assertFailsWith<BusinessException> {
            socialAccountNotifier.send(discordAccount, content, null)
        }

        /** then */
        assertSame(discordError, exception)
    }
}
