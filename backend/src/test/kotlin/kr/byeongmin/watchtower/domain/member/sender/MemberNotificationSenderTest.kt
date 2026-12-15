package kr.byeongmin.watchtower.domain.member.sender

import kr.byeongmin.watchtower.domain.auth.accessor.SocialAccountAccessor
import kr.byeongmin.watchtower.domain.auth.entity.SocialAccount
import kr.byeongmin.watchtower.domain.auth.notifier.SocialAccountNotifier
import kr.byeongmin.watchtower.domain.member.entity.Member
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
    private val socialAccountAccessor = mock<SocialAccountAccessor>()
    private val socialAccountNotifier = mock<SocialAccountNotifier>()
    private val memberNotificationSender = MemberNotificationSender(
        socialAccountAccessor = socialAccountAccessor,
        socialAccountNotifier = socialAccountNotifier,
    )

    private val memberId = 21L
    private val member = mock<Member> {
        on { id } doReturn memberId
        on { nickname } doReturn "넬리"
    }

    @Test
    fun `테스트 알림은 회원에 연결된 모든 소셜 계정으로 닉네임을 담아 스크린샷 없이 바로 보냄`() {
        // given
        val discordAccount = mock<SocialAccount>()
        val otherProviderAccount = mock<SocialAccount>()
        whenever(socialAccountAccessor.getSocialAccountsOfMember(memberId))
            .thenReturn(listOf(discordAccount, otherProviderAccount))
        val content = "### 넬리 님! 테스트 알림이 잘 도착했어요\n지켜보는 페이지에 변화가 생기면 이렇게 알려드릴게요."

        // when
        memberNotificationSender.sendTestNotification(member)

        // then
        verify(discordAccount).sendNotification(socialAccountNotifier, content, emptyList())
        verify(otherProviderAccount).sendNotification(socialAccountNotifier, content, emptyList())
    }

    @Test
    fun `알림을 받을 계정이 연결되어 있지 않으면 테스트 알림을 보낼 수 없음`() {
        // given
        whenever(socialAccountAccessor.getSocialAccountsOfMember(memberId))
            .thenThrow(ResponseStatusException(HttpStatus.CONFLICT))

        // when
        val exception = assertFailsWith<ResponseStatusException> {
            memberNotificationSender.sendTestNotification(member)
        }

        // then
        assertEquals(HttpStatus.CONFLICT, exception.statusCode)
        verifyNoInteractions(socialAccountNotifier)
    }
}
