package kr.byeongmin.watchtower.domain.auth.repository

import kr.byeongmin.watchtower.domain.auth.entity.DiscordAccount
import kr.byeongmin.watchtower.global.repository.BaseRepository
import java.time.LocalDateTime

interface DiscordAccountRepository : BaseRepository<DiscordAccount, Long> {
    fun findFirstByProviderIdAndDeletedAtIsNullAndMemberDeletedAtIsNull(providerId: String): DiscordAccount?

    fun existsByProviderIdAndMemberDeletedAtAfter(providerId: String, memberDeletedAfter: LocalDateTime): Boolean

    fun findFirstByMemberIdAndDeletedAtIsNull(memberId: Long): DiscordAccount?
}
