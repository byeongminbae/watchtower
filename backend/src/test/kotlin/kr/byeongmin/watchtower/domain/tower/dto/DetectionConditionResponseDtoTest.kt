package kr.byeongmin.watchtower.domain.tower.dto

import kr.byeongmin.watchtower.domain.tower.entity.DetectionCondition
import kr.byeongmin.watchtower.domain.tower.entity.Tower
import kr.byeongmin.watchtower.domain.tower.vo.DetectionContent
import org.junit.jupiter.api.Test
import org.mockito.kotlin.mock
import kotlin.test.assertIs

class DetectionConditionResponseDtoTest {
    @Test
    fun `지원하지 않는 감지 조건의 응답을 만들면 잘못된 상태 예외가 발생함`() {
        /** given */
        val unsupportedCondition = object : DetectionCondition(mock<Tower>()) {
            override fun isConditionSatisfied(previous: DetectionContent, current: DetectionContent): Boolean {
                return false
            }
        }

        /** when */
        val result = runCatching {
            DetectionConditionResponseDto.from(unsupportedCondition)
        }

        /** then */
        assertIs<IllegalStateException>(result.exceptionOrNull())
    }
}
