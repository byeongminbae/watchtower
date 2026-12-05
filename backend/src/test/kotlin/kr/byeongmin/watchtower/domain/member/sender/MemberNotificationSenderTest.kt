package kr.byeongmin.watchtower.domain.member.sender

import kr.byeongmin.watchtower.domain.auth.accessor.DiscordAccountAccessor
import kr.byeongmin.watchtower.domain.auth.entity.DiscordAccount
import kr.byeongmin.watchtower.domain.member.entity.Member
import kr.byeongmin.watchtower.external.discord.client.DiscordClient
import org.junit.jupiter.api.Test
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.whenever
import org.springframework.http.HttpStatus
import org.springframework.web.server.ResponseStatusException
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class MemberNotificationSenderTest {
    private val discordAccountAccessor = mock<DiscordAccountAccessor>()
    private val discordClient = mock<DiscordClient>()
    private val memberNotificationSender = MemberNotificationSender(
        discordAccountAccessor = discordAccountAccessor,
        discordClient = discordClient,
    )

    private val memberId = 21L
    private val member = mock<Member> {
        on { id } doReturn memberId
        on { nickname } doReturn "넬리"
    }

    @Test
    fun `테스트 알림은 회원에 연결된 Discord 계정의 DM 으로 닉네임을 담아 바로 보냄`() {
        // given
        val discordUserId = "80351110224678912"
        val discordAccount = DiscordAccount.of(member, discordUserId)
        whenever(discordAccountAccessor.getDiscordAccountOfMember(memberId)).thenReturn(discordAccount)

        // when
        memberNotificationSender.sendTestNotification(member)

        // then
        verify(discordClient).sendMessage(
            discordUserId,
            "### 넬리 님! 테스트 알림이 잘 도착했어요\n지켜보는 페이지에 변화가 생기면 이렇게 알려드릴게요.",
        )
    }

    @Test
    fun `알림을 받을 계정이 연결되어 있지 않으면 테스트 알림을 보낼 수 없음`() {
        // given
        whenever(discordAccountAccessor.getDiscordAccountOfMember(memberId))
            .thenThrow(ResponseStatusException(HttpStatus.CONFLICT))

        // when
        val exception = assertFailsWith<ResponseStatusException> {
            memberNotificationSender.sendTestNotification(member)
        }

        // then
        assertEquals(HttpStatus.CONFLICT, exception.statusCode)
        verifyNoInteractions(discordClient)
    }
}
