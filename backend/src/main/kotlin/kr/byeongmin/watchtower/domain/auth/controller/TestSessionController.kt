package kr.byeongmin.watchtower.domain.auth.controller

import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.security.SecurityRequirement
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import kr.byeongmin.watchtower.domain.member.accessor.MemberAccessor
import kr.byeongmin.watchtower.global.security.MemberPrinciple
import org.springframework.context.annotation.Profile
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.web.context.HttpSessionSecurityContextRepository
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController

@Profile("local")
@RestController
class TestSessionController(
    private val memberAccessor: MemberAccessor
) {
    private val securityContextRepository = HttpSessionSecurityContextRepository()

    @Operation(
        summary = "로컬 테스트용 로그인 세션 발급",
        description = "기존 회원 ID로 로그인. 먼저 /api/v1/auth/csrf의 token을 Authorize의 CSRF Token에 입력",
        security = [SecurityRequirement(name = "CSRF Token")]
    )
    @PostMapping("/api/v1/auth/test-session")
    fun issueTestSession(
        @RequestParam("memberId") memberId: Long,
        request: HttpServletRequest,
        response: HttpServletResponse
    ) {
        val member = memberAccessor.getMember(memberId)
        member.ensureSignInAllowed()

        val securityContext = SecurityContextHolder.createEmptyContext()
        securityContext.authentication = MemberPrinciple(memberId, member.role.name).to()
        securityContextRepository.saveContext(securityContext, request, response)
    }
}
