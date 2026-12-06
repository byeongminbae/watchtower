package kr.byeongmin.watchtower.domain.tower.vo

import org.springframework.http.HttpStatus
import org.springframework.web.server.ResponseStatusException

@JvmInline
value class Keyword(val value: String) {
    init {
        if (value.isBlank()) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, "키워드를 입력해 주세요.")
        }
    }

    fun countAppearancesIn(text: String): Int {
        var appearanceCount = 0
        var searchStartIndex = 0

        while (true) {
            val appearanceIndex = text.indexOf(value, startIndex = searchStartIndex)
            if (appearanceIndex < 0) {
                return appearanceCount
            }

            appearanceCount++
            searchStartIndex = appearanceIndex + 1
        }
    }
}
