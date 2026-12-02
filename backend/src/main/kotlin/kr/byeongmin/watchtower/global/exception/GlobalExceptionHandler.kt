package kr.byeongmin.watchtower.global.exception

import io.github.oshai.kotlinlogging.KotlinLogging
import jakarta.servlet.http.HttpServletRequest
import kr.byeongmin.watchtower.global.alert.AdminNotifier
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.http.HttpStatusCode
import org.springframework.http.ProblemDetail
import org.springframework.http.ResponseEntity
import org.springframework.security.access.AccessDeniedException
import org.springframework.security.core.AuthenticationException
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice
import org.springframework.web.context.request.ServletWebRequest
import org.springframework.web.context.request.WebRequest
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler

/**
 * 모든 오류 응답을 ProblemDetail 로 만드는 처리기
 *
 * 검증 실패, 깨진 JSON, 없는 경로처럼 Spring MVC 가 던지는 예외는 [ResponseEntityExceptionHandler] 가 처리함
 * */
@RestControllerAdvice
class GlobalExceptionHandler(
    private val adminNotifier: AdminNotifier
) : ResponseEntityExceptionHandler() {
    private val logger = KotlinLogging.logger {}

    @ExceptionHandler(AccessDeniedException::class, AuthenticationException::class)
    fun rethrowToSpringSecurity(exception: RuntimeException): Nothing {
        throw exception
    }

    @ExceptionHandler(Exception::class)
    fun handleUnexpectedException(exception: Exception, request: WebRequest): ResponseEntity<Any>? {
        val status = HttpStatus.INTERNAL_SERVER_ERROR
        val problemDetail = ProblemDetail.forStatusAndDetail(status, "서버에서 문제가 생겼어요. 잠시 후 다시 시도해 주세요.")
        return handleExceptionInternal(exception, problemDetail, HttpHeaders(), status, request)
    }

    override fun handleExceptionInternal(
        ex: Exception,
        body: Any?,
        headers: HttpHeaders,
        statusCode: HttpStatusCode,
        request: WebRequest
    ): ResponseEntity<Any>? {
        if (statusCode.is5xxServerError) {
            reportServerError(ex, (request as ServletWebRequest).request)
        }
        return super.handleExceptionInternal(ex, body, headers, statusCode, request)
    }

    private fun reportServerError(exception: Exception, request: HttpServletRequest) {
        val requestSummary = summarizeRequest(request)
        logger.error(exception) { requestSummary }
        adminNotifier.sendErrorAlert("요청 처리 실패$requestSummary", exception)
    }

    private fun summarizeRequest(request: HttpServletRequest): String {
        return StringBuilder().append("\n")
            .append("requestMethod: ${request.method}").append("\n")
            .append("requestURL: ${request.requestURL}").append("\n")
            .append("parameterMap: ${getParameters(request)}")
            .toString()
    }

    private fun getParameters(request: HttpServletRequest): String {
        return request.parameterMap.entries.joinToString(", ") { (key, values) ->
            "$key=${values.joinToString(",")}"
        }
    }
}
