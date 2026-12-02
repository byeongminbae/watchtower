package kr.byeongmin.watchtower.domain.tower.vo

import org.springframework.http.HttpStatus
import org.springframework.web.server.ResponseStatusException

data class Keyword(val value: String) {
    init {
        if (value.isBlank()) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, "키워드를 입력해 주세요.")
        }
    }
}
