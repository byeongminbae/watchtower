package kr.byeongmin.watchtower.global.security

import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.http.HttpStatus
import org.springframework.security.access.AccessDeniedException
import org.springframework.security.core.AuthenticationException
import org.springframework.security.web.AuthenticationEntryPoint
import org.springframework.security.web.access.AccessDeniedHandler
import org.springframework.web.filter.OncePerRequestFilter
import org.springframework.web.server.ResponseStatusException
import org.springframework.web.servlet.HandlerExceptionResolver

/**
 * 서블릿에 도달하기 전에 생긴 예외도 [kr.byeongmin.watchtower.global.exception.GlobalExceptionHandler] 가 ProblemDetail 로 응답하게 넘기는 필터
 */
class SecurityExceptionHandlerFilter(
    private val handlerExceptionResolver: HandlerExceptionResolver,
) : OncePerRequestFilter(),
    AuthenticationEntryPoint,
    AccessDeniedHandler {
    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        filterChain: FilterChain,
    ) {
        try {
            filterChain.doFilter(request, response)
        } catch (exception: AuthenticationException) {
            commence(request, response, exception)
        } catch (exception: Exception) {
            handlerExceptionResolver.resolveException(request, response, null, exception) ?: throw exception
        }
    }

    override fun commence(
        request: HttpServletRequest,
        response: HttpServletResponse,
        authException: AuthenticationException,
    ) {
        val unauthorized = ResponseStatusException(HttpStatus.UNAUTHORIZED, authException.message)
        handlerExceptionResolver.resolveException(request, response, null, unauthorized)
    }

    override fun handle(
        request: HttpServletRequest,
        response: HttpServletResponse,
        accessDeniedException: AccessDeniedException,
    ) {
        val forbidden = ResponseStatusException(HttpStatus.FORBIDDEN, "권한이 없어요.")
        handlerExceptionResolver.resolveException(request, response, null, forbidden)
    }
}
