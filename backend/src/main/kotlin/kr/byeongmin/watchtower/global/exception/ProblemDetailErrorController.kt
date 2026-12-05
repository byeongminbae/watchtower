package kr.byeongmin.watchtower.global.exception

import jakarta.servlet.http.HttpServletRequest
import org.springframework.boot.webmvc.autoconfigure.error.AbstractErrorController
import org.springframework.boot.webmvc.error.ErrorAttributes
import org.springframework.http.ProblemDetail
import org.springframework.stereotype.Controller
import org.springframework.web.bind.annotation.RequestMapping

@Controller
class ProblemDetailErrorController(errorAttributes: ErrorAttributes) : AbstractErrorController(errorAttributes) {
    @RequestMapping("\${spring.web.error.path:/error}")
    fun respondWithProblemDetail(request: HttpServletRequest): ProblemDetail {
        return ProblemDetail.forStatusAndDetail(
            getStatus(request),
            "요청을 처리하지 못했어요. 잠시 후 다시 시도해 주세요.",
        )
    }
}
