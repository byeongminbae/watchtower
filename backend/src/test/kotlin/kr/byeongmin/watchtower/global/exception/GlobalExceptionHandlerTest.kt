package kr.byeongmin.watchtower.global.exception

import ch.qos.logback.classic.Level
import jakarta.servlet.ServletException
import jakarta.validation.Valid
import jakarta.validation.constraints.NotBlank
import kr.byeongmin.watchtower.LogRecorder
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertAll
import org.junit.jupiter.api.extension.RegisterExtension
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.MethodSource
import org.springframework.context.support.ResourceBundleMessageSource
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.security.access.AccessDeniedException
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.RequestBuilder
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.content
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.server.ResponseStatusException
import java.util.ResourceBundle
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs

class GlobalExceptionHandlerTest {
    @JvmField
    @RegisterExtension
    val logRecorder = LogRecorder(GlobalExceptionHandler::class)

    private data class NameRequest(@field:NotBlank val name: String)

    @RestController
    private class FailingController(private val exception: Exception) {
        @GetMapping("/test/error")
        fun fail(): Nothing {
            throw exception
        }

        @PostMapping("/test/body")
        fun receive(@Valid @RequestBody body: NameRequest): NameRequest {
            return body
        }

        @GetMapping("/test/param")
        fun find(@RequestParam("id") id: Long): Long {
            return id
        }
    }

    private fun mockMvcThrowing(exception: Exception): MockMvc {
        val globalExceptionHandler = GlobalExceptionHandler()
        globalExceptionHandler.setMessageSource(
            ResourceBundleMessageSource().apply {
                setBasename("messages")
                setDefaultEncoding("UTF-8")
            },
        )
        return MockMvcBuilders.standaloneSetup(FailingController(exception))
            .setControllerAdvice(globalExceptionHandler)
            .build()
    }

    @Test
    fun `요청을 거부하는 예외는 HTTP 상태와 이유를 담은 ProblemDetail 로 응답하고 오류 로그를 남기지 않음`() {
        // given
        val mvc = mockMvcThrowing(ResponseStatusException(HttpStatus.NOT_FOUND, "타워를 찾을 수 없어요."))

        // when
        val result = mvc.perform(get("/test/error"))

        // then
        result
            .andExpect(status().isNotFound)
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.status").value(HttpStatus.NOT_FOUND.value()))
            .andExpect(jsonPath("$.detail").value("타워를 찾을 수 없어요."))
            .andExpect(jsonPath("$.instance").value("/test/error"))
        assertEquals(emptyList(), logRecorder.findMessages(Level.ERROR))
    }

    @Test
    fun `HTTP 상태를 정해 던진 예외라도 서버 쪽 문제면 오류 로그를 남김`() {
        // given
        val exception = ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE)
        val mvc = mockMvcThrowing(exception)

        // when
        mvc.perform(get("/test/error"))

        // then
        assertContains(logRecorder.findMessages(Level.ERROR).single(), "/test/error")
        assertEquals(listOf(exception), logRecorder.findLoggedExceptions())
    }

    @Test
    fun `처리하지 못한 예외는 내부 메시지를 숨긴 서버 오류 ProblemDetail 로 응답하고 오류 로그를 남김`() {
        // given
        val exception = IllegalStateException("DB 연결 끊김")
        val mvc = mockMvcThrowing(exception)

        // when
        val result = mvc.perform(get("/test/error"))

        // then
        result
            .andExpect(status().isInternalServerError)
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.detail").value("서버에서 문제가 생겼어요. 잠시 후 다시 시도해 주세요."))
        assertContains(logRecorder.findMessages(Level.ERROR).single(), "/test/error")
        assertEquals(listOf(exception), logRecorder.findLoggedExceptions())
    }

    @ParameterizedTest
    @MethodSource("invalidRequests")
    fun `Spring MVC 가 거부한 잘못된 입력은 한국어 안내를 담은 ProblemDetail 로 응답하고 오류 로그를 남기지 않음`(request: RequestBuilder) {
        // given
        val mvc = mockMvcThrowing(IllegalStateException("호출되지 않음"))

        // when
        val result = mvc.perform(request)

        // then
        result
            .andExpect(status().isBadRequest)
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.detail").value("입력한 내용을 다시 확인해 주세요."))
        assertEquals(emptyList(), logRecorder.findMessages(Level.ERROR))
    }

    @Test
    fun `지원하지 않는 HTTP 방식이나 본문 형식으로 요청하면 한국어 안내를 담은 ProblemDetail 로 응답함`() {
        // given
        val mvc = mockMvcThrowing(IllegalStateException("호출되지 않음"))

        // when
        val methodResult = mvc.perform(delete("/test/error"))
        val mediaTypeResult = mvc.perform(post("/test/body").contentType(MediaType.TEXT_PLAIN).content("본문"))

        // then
        methodResult
            .andExpect(status().isMethodNotAllowed)
            .andExpect(jsonPath("$.detail").value("지원하지 않는 요청이에요."))
        mediaTypeResult
            .andExpect(status().isUnsupportedMediaType)
            .andExpect(jsonPath("$.detail").value("지원하지 않는 요청이에요."))
    }

    @Test
    fun `메시지 파일의 problemDetail 키는 실제로 있는 예외 클래스를 가리킴`() {
        // given
        val exceptionClassNames = ResourceBundle.getBundle("messages").keySet()
            .filter { it.startsWith("problemDetail.") }
            .map { it.removePrefix("problemDetail.") }

        // when, then
        assertAll(exceptionClassNames.map { { assertIs<Class<*>>(Class.forName(it)) } })
    }

    @Test
    fun `권한 거부 예외는 Spring Security 가 처리하도록 그대로 전파하고 오류 로그를 남기지 않음`() {
        // given
        val exception = AccessDeniedException("접근 거부")
        val mvc = mockMvcThrowing(exception)

        // when
        val thrown = assertFailsWith<ServletException> {
            mvc.perform(get("/test/error"))
        }

        // then
        assertIs<AccessDeniedException>(thrown.cause)
        assertEquals(emptyList(), logRecorder.findMessages(Level.ERROR))
    }

    companion object {
        @JvmStatic
        fun invalidRequests(): List<RequestBuilder> {
            return listOf(
                post("/test/body").contentType(MediaType.APPLICATION_JSON).content("{깨진 JSON"),
                post("/test/body").contentType(MediaType.APPLICATION_JSON).content("""{"name":" "}"""),
                get("/test/param"),
                get("/test/param").param("id", "숫자가 아님"),
            )
        }
    }
}
