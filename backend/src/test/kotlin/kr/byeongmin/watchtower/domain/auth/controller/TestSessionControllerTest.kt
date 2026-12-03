package kr.byeongmin.watchtower.domain.auth.controller

import kr.byeongmin.watchtower.domain.member.accessor.MemberAccessor
import kr.byeongmin.watchtower.domain.member.entity.Member
import kr.byeongmin.watchtower.domain.member.enums.MemberRole
import kr.byeongmin.watchtower.global.alert.AdminNotifier
import kr.byeongmin.watchtower.global.exception.GlobalExceptionHandler
import kr.byeongmin.watchtower.global.security.SecurityConfig
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.doThrow
import org.mockito.kotlin.mock
import org.mockito.kotlin.reset
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.whenever
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.autoconfigure.ImportAutoConfiguration
import org.springframework.boot.autoconfigure.context.MessageSourceAutoConfiguration
import org.springframework.context.annotation.AnnotationConfigApplicationContext
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.context.annotation.Import
import org.springframework.mock.web.MockHttpSession
import org.springframework.security.authentication.LockedException
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest
import org.springframework.security.oauth2.client.userinfo.OAuth2UserService
import org.springframework.security.oauth2.core.user.OAuth2User
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.TestPropertySource
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig
import org.springframework.test.context.web.WebAppConfiguration
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders.webAppContextSetup
import org.springframework.web.context.WebApplicationContext
import org.springframework.web.servlet.config.annotation.EnableWebMvc
import tools.jackson.databind.ObjectMapper
import tools.jackson.module.kotlin.jacksonObjectMapper
import kotlin.test.assertTrue

@SpringJUnitConfig(TestSessionControllerTest.TestConfig::class)
@WebAppConfiguration
@ActiveProfiles("local")
@TestPropertySource(properties = ["watchtower.frontend-url=https://watchtower.test"])
class TestSessionControllerTest {
    @Autowired
    private lateinit var context: WebApplicationContext

    @Autowired
    private lateinit var memberAccessor: MemberAccessor

    private val objectMapper = jacksonObjectMapper()
    private lateinit var mvc: MockMvc
    private val memberId = 21L

    @BeforeEach
    fun setUp() {
        reset(memberAccessor)
        mvc = webAppContextSetup(context)
            .apply<DefaultMockMvcBuilder>(springSecurity())
            .build()
    }

    @AfterEach
    fun clearAuthentication() {
        SecurityContextHolder.clearContext()
    }

    @Test
    fun `로컬에서 테스트 세션을 발급하면 해당 회원의 실제 권한으로 로그인됨`() {
        /** given */
        val member = mock<Member> {
            on { role } doReturn MemberRole.ADMIN
        }
        whenever(memberAccessor.getMember(memberId)).thenReturn(member)
        val session = MockHttpSession()
        val csrf = getCsrfHeader(session)

        /** when */
        val issueResult = mvc.perform(
            post("/api/v1/auth/test-session")
                .session(session)
                .param("memberId", memberId.toString())
                .header(csrf.first, csrf.second)
        )
        val sessionResult = mvc.perform(get("/api/v1/auth/session").session(session))

        /** then */
        issueResult.andExpect(status().isOk)
        sessionResult
            .andExpect(jsonPath("$.memberId").value(memberId))
            .andExpect(jsonPath("$.role").value(MemberRole.ADMIN.name))
    }

    @Test
    fun `CSRF 토큰이 없으면 테스트 세션을 발급할 수 없음`() {
        /** given */
        val request = post("/api/v1/auth/test-session").param("memberId", memberId.toString())

        /** when */
        val result = mvc.perform(request)

        /** then */
        result
            .andExpect(status().isForbidden)
            .andExpect(jsonPath("$.detail").value("권한이 없어요."))

        verifyNoInteractions(memberAccessor)
    }

    @Test
    fun `정지된 회원은 테스트 세션도 발급할 수 없음`() {
        /** given */
        val member = mock<Member> {
            on { ensureSignInAllowed() } doThrow LockedException("정지된 계정")
        }
        whenever(memberAccessor.getMember(memberId)).thenReturn(member)
        val session = MockHttpSession()
        val csrf = getCsrfHeader(session)

        /** when */
        val issueResult = mvc.perform(
            post("/api/v1/auth/test-session")
                .session(session)
                .param("memberId", memberId.toString())
                .header(csrf.first, csrf.second)
        )
        val sessionResult = mvc.perform(get("/api/v1/auth/session").session(session))

        /** then */
        issueResult
            .andExpect(status().isUnauthorized)
            .andExpect(jsonPath("$.detail").value("정지된 계정"))
        sessionResult
            .andExpect(status().isUnauthorized)
            .andExpect(jsonPath("$.detail").value("로그인이 필요해요."))
    }

    @ParameterizedTest
    @ValueSource(strings = ["prod", "dev"])
    fun `운영 및 개발 프로필에서는 테스트 세션 발급 기능을 등록하지 않음`(profile: String) {
        AnnotationConfigApplicationContext().use { applicationContext ->
            /** given */
            applicationContext.environment.setActiveProfiles(profile)
            applicationContext.register(TestSessionController::class.java)

            /** when */
            applicationContext.refresh()

            /** then */
            assertTrue(applicationContext.getBeansOfType(TestSessionController::class.java).isEmpty())
        }
    }

    private fun getCsrfHeader(session: MockHttpSession): Pair<String, String> {
        val result = mvc.perform(get("/api/v1/auth/csrf").session(session))
            .andExpect(status().isOk)
            .andReturn()
        val data = objectMapper.readTree(result.response.contentAsString)
        return data["headerName"].stringValue() to data["token"].stringValue()
    }

    @Configuration
    @EnableWebMvc
    @ImportAutoConfiguration(MessageSourceAutoConfiguration::class)
    @Import(
        SecurityConfig::class,
        TestSessionController::class,
        AuthController::class,
        GlobalExceptionHandler::class
    )
    class TestConfig {
        private val objectMapper = jacksonObjectMapper()

        @Bean
        fun adminNotifier(): AdminNotifier {
            return mock()
        }

        @Bean
        fun memberAccessor(): MemberAccessor {
            return mock()
        }

        @Bean
        fun oauth2UserService(): OAuth2UserService<OAuth2UserRequest, OAuth2User> {
            return mock()
        }

        @Bean
        fun clientRegistrationRepository(): ClientRegistrationRepository {
            return mock()
        }

        @Bean
        fun objectMapper(): ObjectMapper {
            return objectMapper
        }
    }
}
