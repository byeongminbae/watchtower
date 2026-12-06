package kr.byeongmin.watchtower.domain.auth.accessor

import kr.byeongmin.watchtower.domain.auth.entity.SocialAccount
import kr.byeongmin.watchtower.domain.auth.repository.SocialAccountRepository
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Component
import org.springframework.web.server.ResponseStatusException

@Component
class SocialAccountAccessor(private val socialAccountRepository: SocialAccountRepository) {
    fun findSocialAccountsOfMember(memberId: Long): List<SocialAccount> {
        return socialAccountRepository.findAllByMemberIdAndDeletedAtIsNull(memberId)
    }

    fun getSocialAccountsOfMember(memberId: Long): List<SocialAccount> {
        return findSocialAccountsOfMember(memberId).ifEmpty {
            throw ResponseStatusException(HttpStatus.CONFLICT, "알림을 받을 계정이 연결되어 있지 않아요.")
        }
    }
}
