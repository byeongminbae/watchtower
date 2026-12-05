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
    keyword: Keyword,
    @Enumerated(EnumType.STRING)
    val satisfiedWhen: PresenceChange,
) : DetectionCondition(tower) {
    val keyword: String = keyword.value

    override fun isConditionSatisfied(previous: DetectionContent, current: DetectionContent): Boolean {
        val previousOccurrenceCount = countKeywordAppearances(previous.text)
        val currentOccurrenceCount = countKeywordAppearances(current.text)

        return satisfiedWhen.hasOccurred(previousCount = previousOccurrenceCount, currentCount = currentOccurrenceCount)
    }

    override fun findAreasToHighlight(
        previous: DetectionContent,
        current: DetectionContent,
        highlightableAreas: HighlightableAreas,
    ): List<Rectangle> {
        if (!isConditionSatisfied(previous, current)) {
            return emptyList()
        }
        return highlightableAreas.findKeywordAreas(keyword)
    }

    private fun countKeywordAppearances(text: String): Int {
        var appearanceCount = 0
        var searchStartIndex = 0

        while (true) {
            val appearanceIndex = text.indexOf(keyword, startIndex = searchStartIndex)
            if (appearanceIndex < 0) {
                return appearanceCount
            }

            appearanceCount++
            searchStartIndex = appearanceIndex + 1
        }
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
