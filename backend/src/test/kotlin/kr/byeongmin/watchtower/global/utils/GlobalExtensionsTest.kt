package kr.byeongmin.watchtower.global.utils

import org.junit.jupiter.api.Test
import org.springframework.http.HttpStatus
import org.springframework.web.server.ResponseStatusException
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertSame

class GlobalExtensionsTest {
    @Test
    fun `필수값이 있으면 원본 객체를 그대로 사용할 수 있음`() {
        /** given */
        val value = mutableListOf("값")

        /** when */
        val result = value.forceNotNull()

        /** then */
        assertSame(value, result)
    }

    @Test
    fun `필수값이 없으면 잘못된 상태 예외가 발생함`() {
        /** given */
        val value: String? = null

        /** when */
        val result = runCatching {
            value.forceNotNull()
        }

        /** then */
        assertIs<IllegalStateException>(result.exceptionOrNull())
    }

    @Test
    fun `조회한 값이 있으면 원본 객체를 그대로 사용할 수 있음`() {
        /** given */
        val value = mutableListOf("값")

        /** when */
        val result = value.getOrThrowNotFound("찾을 수 없음")

        /** then */
        assertSame(value, result)
    }

    @Test
    fun `조회한 값이 없으면 넘긴 문구를 담은 404 예외가 발생함`() {
        /** given */
        val value: String? = null

        /** when */
        val exception = assertFailsWith<ResponseStatusException> {
            value.getOrThrowNotFound("찾을 수 없음")
        }

        /** then */
        assertEquals(HttpStatus.NOT_FOUND, exception.statusCode)
        assertEquals("찾을 수 없음", exception.reason)
    }
}
