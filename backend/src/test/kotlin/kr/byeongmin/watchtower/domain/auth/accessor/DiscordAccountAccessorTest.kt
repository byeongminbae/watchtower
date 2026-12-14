package kr.byeongmin.watchtower.domain.auth.accessor

import kr.byeongmin.watchtower.domain.auth.repository.DiscordAccountRepository
import kr.byeongmin.watchtower.domain.member.policy.MemberPolicy
import kr.byeongmin.watchtower.global.config.TimeProvider
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import java.time.LocalDateTime
import kotlin.test.assertEquals

class DiscordAccountAccessorTest {
    private val discordAccountRepository = mock<DiscordAccountRepository>()
    private val now = LocalDateTime.of(2026, 12, 15, 12, 0)
    private val timeProvider = mock<TimeProvider> {
        on { now() } doReturn now
    }
    private val discordAccountAccessor = DiscordAccountAccessor(
        discordAccountRepository = discordAccountRepository,
        timeProvider = timeProvider,
    )
    private val providerId = "80351110224678912"

    @ParameterizedTest
    @CsvSource("true, false", "false, true")
    fun `재가입 제한 기간 안에 탈퇴한 적이 없는 Discord 계정만 가입할 수 있음`(isRecentlyWithdrawn: Boolean, expected: Boolean) {
        // given
        whenever(
            discordAccountRepository.existsByProviderIdAndMemberDeletedAtAfter(
                providerId,
                now.minus(MemberPolicy.REJOIN_RESTRICTION_PERIOD),
            ),
        ).thenReturn(isRecentlyWithdrawn)

        // when
        val result = discordAccountAccessor.isMemberJoinable(providerId)

        // then
        assertEquals(expected, result)
    }
}
