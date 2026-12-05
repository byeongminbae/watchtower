package kr.byeongmin.watchtower.domain.tower.dto

import kr.byeongmin.watchtower.domain.tower.entity.DetectionCondition
import org.junit.jupiter.api.Test
import org.mockito.kotlin.mock
import kotlin.test.assertIs

class DetectionConditionResponseDtoTest {
    @Test
    fun `지원하지 않는 감지 조건의 응답을 만들면 잘못된 상태 예외가 발생함`() {
        // given
        val unsupportedCondition = mock<DetectionCondition>()

        // when
        val result = runCatching {
            DetectionConditionResponseDto.from(unsupportedCondition)
        }

        // then
        assertIs<IllegalStateException>(result.exceptionOrNull())
    }
}
