package kr.byeongmin.watchtower.global.security

import jakarta.servlet.http.HttpServletResponse
import kr.byeongmin.watchtower.global.dto.SuccessResponse
import org.springframework.beans.factory.annotation.Value
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.HttpMethod
import org.springframework.http.MediaType
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity
import org.springframework.security.config.annotation.web.invoke
import org.springframework.security.core.AuthenticationException
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest
import org.springframework.security.oauth2.client.userinfo.OAuth2UserService
import org.springframework.security.oauth2.core.OAuth2AuthenticationException
import org.springframework.security.oauth2.core.OAuth2ErrorCodes
import org.springframework.security.oauth2.core.user.OAuth2User
import org.springframework.security.web.SecurityFilterChain
import org.springframework.security.web.authentication.AuthenticationFailureHandler
import org.springframework.security.web.authentication.logout.LogoutFilter
import org.springframework.security.web.authentication.logout.LogoutSuccessHandler
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler
import org.springframework.security.web.context.SecurityContextHolderFilter
import org.springframework.security.web.savedrequest.NullRequestCache
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher.pathPattern
import org.springframework.web.util.UriComponentsBuilder
import tools.jackson.databind.ObjectMapper
import java.nio.charset.StandardCharsets

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
class SecurityConfig(
    private val objectMapper: ObjectMapper,
    @Value("\${watchtower.frontend-url}") private val frontendUrl: String
) {
    private companion object {
        const val LOGIN_CALLBACK_PATH = "/login/callback"
    }

    @Bean
    fun securityFilterChain(
        http: HttpSecurity,
        sessionMemberLoader: SessionMemberLoader,
        oauth2UserService: OAuth2UserService<OAuth2UserRequest, OAuth2User>
    ): SecurityFilterChain {
        val securityExceptionHandlerFilter = SecurityExceptionHandlerFilter(objectMapper)

        http {
            // 브라우저는 BFF 를 거쳐서만 요청하고 BFF 는 Origin 헤더를 넘기지 않으므로 CORS 설정을 두지 않음
            // CSRF 는 설정하지 않아도 기본으로 켜지고 세션 저장소와 로그인 시 토큰 교체도 기본값을 그대로 씀
            logout {
                logoutRequestMatcher = pathPattern(HttpMethod.DELETE, "/api/v1/auth/logout")
                deleteCookies("SESSION")
                logoutSuccessHandler = LogoutSuccessHandler { _, response, _ -> writeSuccessResponse(response) }
            }
            oauth2Login {
                authorizationEndpoint { baseUri = "/api/v1/oauth2/authorization" }
                redirectionEndpoint { baseUri = "/api/v1/oauth2/callback/*" }
                userInfoEndpoint { userService = oauth2UserService }
                defaultSuccessUrl("$frontendUrl$LOGIN_CALLBACK_PATH", true)
                authenticationFailureHandler = AuthenticationFailureHandler { _, response, exception ->
                    response.sendRedirect(toLoginFailureUrl(exception))
                }
            }
            requestCache { requestCache = NullRequestCache() }
            exceptionHandling {
                authenticationEntryPoint = securityExceptionHandlerFilter
                accessDeniedHandler = securityExceptionHandlerFilter
            }
            authorizeHttpRequests { authorize(anyRequest, permitAll) }
            addFilterAfter<SecurityContextHolderFilter>(securityExceptionHandlerFilter)
            addFilterAfter<LogoutFilter>(SessionAuthenticationFilter(sessionMemberLoader, SecurityContextLogoutHandler()))
        }

        return http.build()
    }

    private fun writeSuccessResponse(response: HttpServletResponse) {
        with(response) {
            contentType = MediaType.APPLICATION_JSON_VALUE
            characterEncoding = StandardCharsets.UTF_8.name()
            objectMapper.writeValue(writer, SuccessResponse())
        }
    }

    private fun toLoginFailureUrl(exception: AuthenticationException): String {
        val errorCode = (exception as? OAuth2AuthenticationException)?.error?.errorCode ?: OAuth2ErrorCodes.SERVER_ERROR
        return UriComponentsBuilder.fromUriString("$frontendUrl$LOGIN_CALLBACK_PATH")
            .queryParam("error", errorCode)
            .toUriString()
    }
}
