package kr.byeongmin.watchtower.external.disabled

import kr.byeongmin.watchtower.global.port.storage.ObjectName
import org.junit.jupiter.api.Test
import org.mockito.kotlin.mock
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class DisabledObjectStorageTest {
    private val disabledObjectStorage = DisabledObjectStorage()
    private val objectName = mock<ObjectName>()

    @Test
    fun `저장소를 끈 환경에서는 객체를 읽을 수 없음`() {
        // when
        val exception = assertFailsWith<IllegalStateException> {
            disabledObjectStorage.getObject(objectName)
        }

        // then
        assertEquals(DisabledObjectStorage.DISABLED_MESSAGE, exception.message)
    }

    @Test
    fun `저장소를 끈 환경에서는 객체를 저장할 수 없음`() {
        // when
        val exception = assertFailsWith<IllegalStateException> {
            disabledObjectStorage.putObject(objectName, byteArrayOf(1), "image/png")
        }

        // then
        assertEquals(DisabledObjectStorage.DISABLED_MESSAGE, exception.message)
    }
}
