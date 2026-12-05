package kr.byeongmin.watchtower.global.exception

import jakarta.servlet.Filter
import kr.byeongmin.watchtower.global.utils.forceNotNull
import org.junit.jupiter.api.Test
import org.springframework.boot.autoconfigure.AutoConfigurations
import org.springframework.boot.http.converter.autoconfigure.HttpMessageConvertersAutoConfiguration
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration
import org.springframework.boot.security.autoconfigure.web.servlet.SecurityFilterAutoConfiguration
import org.springframework.boot.test.context.runner.WebApplicationContextRunner
import org.springframework.boot.tomcat.autoconfigure.servlet.TomcatServletWebServerAutoConfiguration
import org.springframework.boot.web.server.servlet.context.AnnotationConfigServletWebServerApplicationContext
import org.springframework.boot.web.servlet.FilterRegistrationBean
import org.springframework.boot.webmvc.autoconfigure.DispatcherServletAutoConfiguration
import org.springframework.boot.webmvc.autoconfigure.WebMvcAutoConfiguration
import org.springframework.boot.webmvc.autoconfigure.error.ErrorMvcAutoConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.context.annotation.Import
import org.springframework.core.Ordered
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity
import org.springframework.security.config.annotation.web.invoke
import org.springframework.security.web.SecurityFilterChain
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import kotlin.test.assertContains
import kotlin.test.assertEquals

class ProblemDetailErrorControllerTest {
    private val contextRunner = WebApplicationContextRunner { AnnotationConfigServletWebServerApplicationContext() }
        .withConfiguration(
            AutoConfigurations.of(
                TomcatServletWebServerAutoConfiguration::class.java,
                DispatcherServletAutoConfiguration::class.java,
                WebMvcAutoConfiguration::class.java,
                ErrorMvcAutoConfiguration::class.java,
                HttpMessageConvertersAutoConfiguration::class.java,
                JacksonAutoConfiguration::class.java,
                SecurityFilterAutoConfiguration::class.java,
            ),
        )
        .withUserConfiguration(TestConfig::class.java)
        .withPropertyValues("server.port=0")

    @Test
    fun `Security 방화벽이 거부한 요청이면 ProblemDetail 로 400 을 응답함`() {
        // when
        val response = requestToRunningServer("/api//towers", MediaType.APPLICATION_JSON_VALUE)

        // then
        assertProblemDetail(HttpStatus.BAD_REQUEST, response)
    }

    @Test
    fun `Security 앞의 필터에서 예외가 나면 ProblemDetail 로 500 을 응답함`() {
        // when
        val response = requestToRunningServer(BROKEN_FILTER_PATH, MediaType.APPLICATION_JSON_VALUE)

        // then
        assertProblemDetail(HttpStatus.INTERNAL_SERVER_ERROR, response)
    }

    @Test
    fun `HTML 을 원하는 요청이어도 ProblemDetail 로 응답함`() {
        // when
        val response = requestToRunningServer(BROKEN_FILTER_PATH, MediaType.TEXT_HTML_VALUE)

        // then
        assertProblemDetail(HttpStatus.INTERNAL_SERVER_ERROR, response)
    }

    private fun requestToRunningServer(path: String, accept: String): HttpResponse<String> {
        lateinit var response: HttpResponse<String>
        contextRunner.run { context ->
            val server = context.getSourceApplicationContext(
                AnnotationConfigServletWebServerApplicationContext::class.java,
            )
            val port = server.webServer.forceNotNull().port
            val request = HttpRequest.newBuilder(
                URI.create("http://localhost:$port$path"),
            ).header("Accept", accept).build()
            response = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString())
        }
        return response
    }

    private fun assertProblemDetail(expectedStatus: HttpStatus, response: HttpResponse<String>) {
        assertEquals(expectedStatus.value(), response.statusCode())
        assertEquals(
            MediaType.APPLICATION_PROBLEM_JSON_VALUE,
            response.headers().firstValue("Content-Type").orElse(null),
            response.body(),
        )
        assertContains(response.body(), "\"detail\":\"요청을 처리하지 못했어요. 잠시 후 다시 시도해 주세요.\"")
    }

    @Configuration
    @EnableWebSecurity
    @Import(ProblemDetailErrorController::class)
    class TestConfig {
        @Bean
        fun securityFilterChain(http: HttpSecurity): SecurityFilterChain {
            http { authorizeHttpRequests { authorize(anyRequest, permitAll) } }
            return http.build()
        }

        @Bean
        fun brokenFilter(): FilterRegistrationBean<Filter> {
            val brokenFilter = Filter { _, _, _ -> throw IllegalStateException("세션 저장소 접속 실패") }
            return FilterRegistrationBean(brokenFilter).apply {
                addUrlPatterns(BROKEN_FILTER_PATH)
                order = Ordered.HIGHEST_PRECEDENCE
            }
        }
    }

    private companion object {
        const val BROKEN_FILTER_PATH = "/broken-filter"
    }
}
