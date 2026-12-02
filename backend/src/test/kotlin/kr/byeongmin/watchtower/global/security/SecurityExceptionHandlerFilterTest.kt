package kr.byeongmin.watchtower.global.security

import jakarta.servlet.FilterChain
import org.junit.jupiter.api.Test
import org.mockito.kotlin.argThat
import org.mockito.kotlin.doThrow
import org.mockito.kotlin.eq
import org.mockito.kotlin.isNull
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.whenever
import org.springframework.http.HttpStatus
import org.springframework.mock.web.MockHttpServletRequest
import org.springframework.mock.web.MockHttpServletResponse
import org.springframework.security.access.AccessDeniedException
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException
import org.springframework.security.authentication.LockedException
import org.springframework.web.server.ResponseStatusException
import org.springframework.web.servlet.HandlerExceptionResolver
import org.springframework.web.servlet.ModelAndView
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class SecurityExceptionHandlerFilterTest {
    private val handlerExceptionResolver = mock<HandlerExceptionResolver>()
    private val filter = SecurityExceptionHandlerFilter(handlerExceptionResolver)
    private val request = MockHttpServletRequest()
    private val response = MockHttpServletResponse()

    @Test
    fun `후속 필터에서 발생한 예외는 전역 예외 처리기가 응답하도록 넘김`() {
        /** given */
        val exception = ResponseStatusException(HttpStatus.NOT_FOUND)
        val chain = mock<FilterChain> {
            on { doFilter(request, response) } doThrow exception
        }
        whenever(handlerExceptionResolver.resolveException(request, response, null, exception)).thenReturn(ModelAndView())

        /** when */
        filter.doFilter(request, response, chain)

        /** then */
        verify(handlerExceptionResolver).resolveException(eq(request), eq(response), isNull(), eq(exception))
    }

    @Test
    fun `후속 필터에서 인증 예외가 발생하면 예외의 이유를 담은 401 로 응답하게 넘김`() {
        /** given */
        val chain = mock<FilterChain> {
            on { doFilter(request, response) } doThrow LockedException("정지된 계정")
        }

        /** when */
        filter.doFilter(request, response, chain)

        /** then */
        verify(handlerExceptionResolver).resolveException(
            eq(request),
            eq(response),
            isNull(),
            argThat { this is ResponseStatusException && statusCode == HttpStatus.UNAUTHORIZED && reason == "정지된 계정" }
        )
    }

    @Test
    fun `전역 예외 처리기가 처리하지 못한 예외는 그대로 전파함`() {
        /** given */
        val exception = IllegalStateException("예상하지 못한 예외")
        val chain = mock<FilterChain> {
            on { doFilter(request, response) } doThrow exception
        }

        /** when */
        val thrown = assertFailsWith<IllegalStateException> {
            filter.doFilter(request, response, chain)
        }

        /** then */
        assertEquals(exception, thrown)
    }

    @Test
    fun `예외가 없는 요청은 그대로 처리를 이어감`() {
        /** given */
        val chain = mock<FilterChain>()

        /** when */
        filter.doFilter(request, response, chain)

        /** then */
        verify(chain).doFilter(request, response)
        verifyNoInteractions(handlerExceptionResolver)
    }

    @Test
    fun `인증 정보가 없으면 예외의 이유를 담은 401 로 응답하게 넘김`() {
        /** when */
        filter.commence(request, response, AuthenticationCredentialsNotFoundException("인증 정보 없음"))

        /** then */
        verify(handlerExceptionResolver).resolveException(
            eq(request),
            eq(response),
            isNull(),
            argThat { this is ResponseStatusException && statusCode == HttpStatus.UNAUTHORIZED && reason == "인증 정보 없음" }
        )
    }

    @Test
    fun `접근이 거부되면 403 으로 응답하게 넘김`() {
        /** when */
        filter.handle(request, response, AccessDeniedException("접근 거부"))

        /** then */
        verify(handlerExceptionResolver).resolveException(
            eq(request),
            eq(response),
            isNull(),
            argThat { this is ResponseStatusException && statusCode == HttpStatus.FORBIDDEN }
        )
    }
}
