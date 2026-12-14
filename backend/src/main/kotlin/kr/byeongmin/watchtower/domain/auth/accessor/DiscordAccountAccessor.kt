package kr.byeongmin.watchtower.domain.auth.accessor

import kr.byeongmin.watchtower.domain.auth.entity.DiscordAccount
import kr.byeongmin.watchtower.domain.auth.repository.DiscordAccountRepository
import kr.byeongmin.watchtower.domain.member.policy.MemberPolicy
import kr.byeongmin.watchtower.global.config.TimeProvider
import org.springframework.stereotype.Component

@Component
class DiscordAccountAccessor(
    private val discordAccountRepository: DiscordAccountRepository,
    private val timeProvider: TimeProvider,
) {
    fun findDiscordAccount(providerId: String): DiscordAccount? {
        return discordAccountRepository.findFirstByProviderIdAndDeletedAtIsNullAndMemberDeletedAtIsNull(
            providerId,
        )
    }

    fun findDiscordAccountOfMember(memberId: Long): DiscordAccount? {
        return discordAccountRepository.findFirstByMemberIdAndDeletedAtIsNull(memberId)
    }

    fun isMemberJoinable(providerId: String): Boolean {
        val withdrawnAfter = timeProvider.now().minus(MemberPolicy.REJOIN_RESTRICTION_PERIOD)
        return !discordAccountRepository.existsByProviderIdAndMemberDeletedAtAfter(providerId, withdrawnAfter)
    }

    fun save(discordAccount: DiscordAccount): DiscordAccount {
        return discordAccountRepository.save(discordAccount)
    }
}
