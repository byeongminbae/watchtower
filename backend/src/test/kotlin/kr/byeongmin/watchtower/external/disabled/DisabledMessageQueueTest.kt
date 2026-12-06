package kr.byeongmin.watchtower.external.disabled

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class DisabledMessageQueueTest {
    private val disabledMessageQueue = DisabledMessageQueue<String>()

    @Test
    fun `큐를 끈 환경에서는 받을 메시지가 없어 빈 목록을 돌려줌`() {
        // when
        val result = disabledMessageQueue.receiveMessages()

        // then
        assertTrue(result.isEmpty())
    }

    @Test
    fun `큐를 끈 환경에서는 메시지를 보낼 수 없음`() {
        // when
        val exception = assertFailsWith<IllegalStateException> {
            disabledMessageQueue.sendMessages(listOf("크롤링 요청"))
        }

        // then
        assertEquals(DisabledMessageQueue.DISABLED_MESSAGE, exception.message)
    }
}
