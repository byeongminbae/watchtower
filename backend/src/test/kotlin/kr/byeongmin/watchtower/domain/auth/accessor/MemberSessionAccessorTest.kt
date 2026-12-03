package kr.byeongmin.watchtower.domain.auth.accessor

import kr.byeongmin.watchtower.domain.member.enums.MemberRole
import kr.byeongmin.watchtower.global.security.MemberPrinciple
import org.junit.jupiter.api.Test
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.datasource.DataSourceTransactionManager
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseBuilder
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseType
import org.springframework.security.core.context.SecurityContextImpl
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken
import org.springframework.security.web.context.HttpSessionSecurityContextRepository
import org.springframework.session.Session
import org.springframework.session.SessionRepository
import org.springframework.session.jdbc.JdbcIndexedSessionRepository
import org.springframework.transaction.support.TransactionTemplate
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class MemberSessionAccessorTest {
    private val dataSource = EmbeddedDatabaseBuilder()
        .generateUniqueName(true)
        .setType(EmbeddedDatabaseType.H2)
        .addScript("org/springframework/session/jdbc/schema-h2.sql")
        .build()
    private val sessionRepository = JdbcIndexedSessionRepository(
        JdbcTemplate(dataSource),
        TransactionTemplate(DataSourceTransactionManager(dataSource))
    )
    private val memberSessionAccessor = MemberSessionAccessor(sessionRepository)

    private fun <S : Session> signIn(sessionRepository: SessionRepository<S>, memberId: Long): String {
        val principal = MemberPrinciple(memberId, MemberRole.NORMAL.name)
        val session = sessionRepository.createSession()
        session.setAttribute(
            HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY,
            SecurityContextImpl(OAuth2AuthenticationToken(principal, principal.authorities, "discord"))
        )
        sessionRepository.save(session)
        return session.id
    }

    @Test
    fun `회원의 세션을 무효화하면 그 회원이 여러 기기에서 로그인한 세션만 모두 사라짐`() {
        /** given */
        val desktopSessionId = signIn(sessionRepository, memberId = 7L)
        val mobileSessionId = signIn(sessionRepository, memberId = 7L)
        val otherMemberSessionId = signIn(sessionRepository, memberId = 77L)

        /** when */
        memberSessionAccessor.invalidateSessions(7L)

        /** then */
        assertNull(sessionRepository.findById(desktopSessionId))
        assertNull(sessionRepository.findById(mobileSessionId))
        assertNotNull(sessionRepository.findById(otherMemberSessionId))
    }
}
