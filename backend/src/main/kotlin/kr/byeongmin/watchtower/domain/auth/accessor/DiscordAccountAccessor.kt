package kr.byeongmin.watchtower.domain.auth.accessor

import kr.byeongmin.watchtower.domain.auth.entity.DiscordAccount
import kr.byeongmin.watchtower.domain.auth.repository.DiscordAccountRepository
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Component
import org.springframework.web.server.ResponseStatusException

@Component
class DiscordAccountAccessor(
    private val discordAccountRepository: DiscordAccountRepository
) {
    fun findDiscordAccount(providerId: String): DiscordAccount? {
        return discordAccountRepository.findFirstByProviderIdAndDeletedAtIsNullAndMemberDeletedAtIsNull(
            providerId
        )
    }

    fun findDiscordAccountOfMember(memberId: Long): DiscordAccount? {
        return discordAccountRepository.findFirstByMemberIdAndDeletedAtIsNull(memberId)
    }

    fun getDiscordAccountOfMember(memberId: Long): DiscordAccount {
        return findDiscordAccountOfMember(memberId)
            ?: throw ResponseStatusException(HttpStatus.CONFLICT, "알림을 받을 계정이 연결되어 있지 않아요.")
    }

    fun save(discordAccount: DiscordAccount): DiscordAccount {
        return discordAccountRepository.save(discordAccount)
    }
}
