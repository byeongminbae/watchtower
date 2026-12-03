package kr.byeongmin.watchtower.domain.tower.accessor

import kr.byeongmin.watchtower.domain.tower.repository.DetectionConditionQuerydslRepository
import kr.byeongmin.watchtower.domain.tower.repository.DetectionConditionRepository
import org.junit.jupiter.api.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import org.springframework.http.HttpStatus
import org.springframework.web.server.ResponseStatusException
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class DetectionConditionAccessorTest {
    private val repository = mock<DetectionConditionRepository>()
    private val querydslRepository = mock<DetectionConditionQuerydslRepository>()
    private val accessor = DetectionConditionAccessor(repository, querydslRepository)

    @Test
    fun `소유한 타워가 있으면 감지 조건이 없어도 빈 목록을 조회할 수 있음`() {
        /** given */
        whenever(querydslRepository.findByTowerIdAndMemberId(7L, 21L)).thenReturn(emptyList())

        /** when */
        val conditions = accessor.getOwnedDetectionConditions(towerId = 7L, memberId = 21L)

        /** then */
        assertTrue(conditions.isEmpty())
    }

    @Test
    fun `소유한 타워가 없으면 감지 조건 목록을 조회할 수 없음`() {
        /** given */
        whenever(querydslRepository.findByTowerIdAndMemberId(7L, 21L)).thenReturn(null)

        /** when */
        val exception = assertFailsWith<ResponseStatusException> {
            accessor.getOwnedDetectionConditions(towerId = 7L, memberId = 21L)
        }

        /** then */
        assertEquals(HttpStatus.NOT_FOUND, exception.statusCode)
    }
}
