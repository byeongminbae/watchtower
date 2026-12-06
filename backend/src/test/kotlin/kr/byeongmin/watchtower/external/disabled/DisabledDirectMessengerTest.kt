package kr.byeongmin.watchtower.external.disabled

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class DisabledDirectMessengerTest {
    private val disabledDirectMessenger = DisabledDirectMessenger()

    @Test
    fun `Discord 봇을 끈 환경에서는 DM 을 보낼 수 없음`() {
        // when
        val exception = assertFailsWith<IllegalStateException> {
            disabledDirectMessenger.sendMessage("80351110224678912", "페이지 변화")
        }

        // then
        assertEquals(DisabledDirectMessenger.DISABLED_MESSAGE, exception.message)
    }
}
