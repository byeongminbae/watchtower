package kr.byeongmin.watchtower.domain.auth.accessor

import org.springframework.session.FindByIndexNameSessionRepository
import org.springframework.session.Session
import org.springframework.stereotype.Component

@Component
class MemberSessionAccessor(
    private val sessionRepository: FindByIndexNameSessionRepository<out Session>
) {
    fun invalidateSessions(memberId: Long) {
        sessionRepository.findByPrincipalName(memberId.toString()).keys.forEach { sessionRepository.deleteById(it) }
    }
}
