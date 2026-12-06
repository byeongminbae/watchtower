package kr.byeongmin.watchtower.domain.tower.accessor

import kr.byeongmin.watchtower.domain.tower.entity.DetectionCondition
import kr.byeongmin.watchtower.domain.tower.repository.DetectionConditionQuerydslRepository
import kr.byeongmin.watchtower.domain.tower.repository.DetectionConditionRepository
import kr.byeongmin.watchtower.global.utils.getOrThrowNotFound
import org.springframework.stereotype.Component

@Component
class DetectionConditionAccessor(
    private val detectionConditionRepository: DetectionConditionRepository,
    private val detectionConditionQuerydslRepository: DetectionConditionQuerydslRepository,
) {
    fun getOwnedDetectionConditions(towerId: Long, memberId: Long): List<DetectionCondition> {
        return detectionConditionQuerydslRepository.findByTowerIdAndMemberId(towerId, memberId)
            .getOrThrowNotFound("감지 조건을 찾을 수 없어요.")
    }

    fun saveAll(conditions: List<DetectionCondition>): List<DetectionCondition> {
        return detectionConditionRepository.saveAll(conditions)
    }
}
