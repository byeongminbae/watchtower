package kr.byeongmin.watchtower.domain.auth.accessor

import kr.byeongmin.watchtower.domain.auth.entity.SocialAccount
import kr.byeongmin.watchtower.domain.auth.repository.SocialAccountRepository
import org.junit.jupiter.api.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import org.springframework.http.HttpStatus
import org.springframework.web.server.ResponseStatusException
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class SocialAccountAccessorTest {
    private val socialAccountRepository = mock<SocialAccountRepository>()
    private val socialAccountAccessor = SocialAccountAccessor(socialAccountRepository)
    private val memberId = 21L

    @Test
    fun `회원에 연결된 소셜 계정이 있으면 모두 돌려줌`() {
        // given
        val socialAccounts = listOf(mock<SocialAccount>(), mock<SocialAccount>())
        whenever(socialAccountRepository.findAllByMemberIdAndDeletedAtIsNull(memberId)).thenReturn(socialAccounts)

        // when
        val result = socialAccountAccessor.getSocialAccountsOfMember(memberId)

        // then
        assertEquals(socialAccounts, result)
    }

    @Test
    fun `회원에 연결된 소셜 계정이 하나도 없으면 알림을 받을 계정이 없다는 충돌 오류를 던짐`() {
        // given
        whenever(socialAccountRepository.findAllByMemberIdAndDeletedAtIsNull(memberId)).thenReturn(emptyList())

        // when
        val exception = assertFailsWith<ResponseStatusException> {
            socialAccountAccessor.getSocialAccountsOfMember(memberId)
        }

        // then
        assertEquals(HttpStatus.CONFLICT, exception.statusCode)
    }
}
