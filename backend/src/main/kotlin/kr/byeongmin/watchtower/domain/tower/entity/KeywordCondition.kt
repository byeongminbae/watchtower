package kr.byeongmin.watchtower.domain.tower.entity

import jakarta.persistence.DiscriminatorValue
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import kr.byeongmin.watchtower.domain.tower.enums.PresenceChange
import kr.byeongmin.watchtower.domain.tower.vo.DetectionContent
import kr.byeongmin.watchtower.domain.tower.vo.HighlightableAreas
import kr.byeongmin.watchtower.domain.tower.vo.Keyword
import java.awt.Rectangle

/**
 * @property [satisfiedWhen] 키워드가 새로 등장할 때와 사라질 때 중 조건을 충족하는 시점
 */
@Entity
@DiscriminatorValue("KEYWORD")
class KeywordCondition private constructor(
    tower: Tower,
    val keyword: Keyword,
    @Enumerated(EnumType.STRING)
    val satisfiedWhen: PresenceChange,
) : DetectionCondition(tower) {
    override fun isConditionSatisfied(previous: DetectionContent, current: DetectionContent): Boolean {
        val previousOccurrenceCount = keyword.countAppearancesIn(previous.text)
        val currentOccurrenceCount = keyword.countAppearancesIn(current.text)

        return satisfiedWhen.hasOccurred(previousCount = previousOccurrenceCount, currentCount = currentOccurrenceCount)
    }

    override fun findAppearedAreas(
        previous: DetectionContent,
        current: DetectionContent,
        currentAreas: HighlightableAreas,
    ): List<Rectangle> {
        if (satisfiedWhen != PresenceChange.APPEAR || !isConditionSatisfied(previous, current)) {
            return emptyList()
        }
        return currentAreas.findKeywordAreas(keyword)
    }

    override fun findDisappearedAreas(
        previous: DetectionContent,
        current: DetectionContent,
        previousAreas: HighlightableAreas,
    ): List<Rectangle> {
        if (satisfiedWhen != PresenceChange.DISAPPEAR || !isConditionSatisfied(previous, current)) {
            return emptyList()
        }
        return previousAreas.findKeywordAreas(keyword)
    }

    companion object {
        fun from(tower: Tower, keyword: Keyword, satisfiedWhen: PresenceChange): KeywordCondition {
            val condition = KeywordCondition(
                tower = tower,
                keyword = keyword,
                satisfiedWhen = satisfiedWhen,
            )
            tower.addCondition(condition)
            return condition
        }
    }
}
