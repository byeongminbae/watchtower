package kr.byeongmin.watchtower.global.entity

import org.springframework.http.HttpStatus
import org.springframework.web.server.ResponseStatusException
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import org.junit.jupiter.api.Test

class BaseTest {
    private val entity = object : Base() {
        override val id: Long? = null
    }

    @Test
    fun `삭제한 데이터는 삭제 시각으로 구분할 수 있음`() {
        /** when */
        entity.delete()

        /** then */
        assertNotNull(entity.deletedAt)
    }

    @Test
    fun `이미 삭제한 데이터를 다시 삭제할 수 없고 최초 삭제 시각은 유지됨`() {
        /** given */
        entity.delete()
        val originalDeletedAt = entity.deletedAt

        /** when */
        val exception = assertFailsWith<ResponseStatusException> {
            entity.delete()
        }

        /** then */
        assertEquals(HttpStatus.CONFLICT, exception.statusCode)
        assertEquals(originalDeletedAt, entity.deletedAt)
    }

    @Test
    fun `저장한 엔티티면 할당된 id 를 그대로 사용할 수 있음`() {
        /** given */
        val persistedEntity = object : Base() {
            override val id: Long? = 7L
        }

        /** when */
        val persistedId = persistedEntity.persistedId

        /** then */
        assertEquals(7L, persistedId)
    }

    @Test
    fun `저장하지 않은 엔티티의 id 를 사용하면 잘못된 상태 예외가 발생함`() {
        /** when */
        val result = runCatching { entity.persistedId }

        /** then */
        assertIs<IllegalStateException>(result.exceptionOrNull())
    }
}
