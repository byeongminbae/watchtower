package kr.byeongmin.watchtower.domain.auth.accessor

import kr.byeongmin.watchtower.domain.auth.entity.DiscordAccount
import kr.byeongmin.watchtower.domain.auth.repository.DiscordAccountRepository
import org.springframework.stereotype.Component

@Component
class DiscordAccountAccessor(private val discordAccountRepository: DiscordAccountRepository) {
    fun findDiscordAccount(providerId: String): DiscordAccount? {
        return discordAccountRepository.findFirstByProviderIdAndDeletedAtIsNullAndMemberDeletedAtIsNull(
            providerId,
        )
    }

    fun findDiscordAccountOfMember(memberId: Long): DiscordAccount? {
        return discordAccountRepository.findFirstByMemberIdAndDeletedAtIsNull(memberId)
    }

    fun save(discordAccount: DiscordAccount): DiscordAccount {
        return discordAccountRepository.save(discordAccount)
    }
}
