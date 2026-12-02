package kr.byeongmin.watchtower.domain.tower.vo

import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.http.HttpStatus
import org.springframework.web.server.ResponseStatusException
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class KeywordTest {
    @ParameterizedTest
    @ValueSource(strings = ["", " "])
    fun `공백뿐인 키워드는 만들 수 없음`(value: String) {
        /** when */
        val error = assertFailsWith<ResponseStatusException> {
            Keyword(value)
        }

        /** then */
        assertEquals(HttpStatus.BAD_REQUEST, error.statusCode)
    }
}
