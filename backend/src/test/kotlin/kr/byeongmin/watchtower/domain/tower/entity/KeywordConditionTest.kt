package kr.byeongmin.watchtower.domain.tower.entity

import kr.byeongmin.watchtower.domain.tower.enums.PresenceChange
import kr.byeongmin.watchtower.domain.tower.vo.DetectionContent
import kr.byeongmin.watchtower.domain.tower.vo.HighlightableAreas
import kr.byeongmin.watchtower.domain.tower.vo.Keyword
import kr.byeongmin.watchtower.domain.tower.vo.TextHash
import org.junit.jupiter.api.Test
import org.mockito.kotlin.mock
import java.awt.Rectangle
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class KeywordConditionTest {
    private val tower = mock<Tower>()
    private val keywordArea = Rectangle(40, 0, 30, 20)
    private val highlightableAreas = HighlightableAreas(
        textAreas = emptyList(),
        imageAreas = emptyList(),
        keywordAreas = mapOf("재고 있음" to listOf(keywordArea)),
    )

    @Test
    fun `키워드가 겹쳐서 등장해도 등장 횟수의 증가를 감지함`() {
        // given
        val condition = KeywordCondition.from(tower, Keyword("aa"), PresenceChange.APPEAR)

        // when
        val result = condition.isConditionSatisfied(previous = textContent("aa"), current = textContent("aaa"))

        // then
        assertTrue(result)
    }

    @Test
    fun `키워드 등장 조건은 없던 키워드가 나타나면 충족됨`() {
        // given
        val condition = KeywordCondition.from(
            tower = tower,
            keyword = Keyword("재고 있음"),
            satisfiedWhen = PresenceChange.APPEAR,
        )

        // when
        val result = condition.isConditionSatisfied(
            previous = textContent("품절"),
            current = textContent("재고 있음"),
        )

        // then
        assertTrue(result)
    }

    @Test
    fun `키워드 등장 조건은 이미 있던 키워드가 더 많아져도 충족됨`() {
        // given
        val condition = KeywordCondition.from(
            tower = tower,
            keyword = Keyword("재고 있음"),
            satisfiedWhen = PresenceChange.APPEAR,
        )

        // when
        val result = condition.isConditionSatisfied(
            previous = textContent("재고 있음"),
            current = textContent("재고 있음\n재고 있음"),
        )

        // then
        assertTrue(result)
    }

    @Test
    fun `키워드 사라짐 조건은 기존 키워드가 없어지면 충족됨`() {
        // given
        val condition = KeywordCondition.from(
            tower = tower,
            keyword = Keyword("재고 있음"),
            satisfiedWhen = PresenceChange.DISAPPEAR,
        )

        // when
        val result = condition.isConditionSatisfied(
            previous = textContent("재고 있음"),
            current = textContent("품절"),
        )

        // then
        assertTrue(result)
    }

    @Test
    fun `키워드 사라짐 조건은 기존 키워드가 일부만 없어져도 충족됨`() {
        // given
        val condition = KeywordCondition.from(
            tower = tower,
            keyword = Keyword("재고 있음"),
            satisfiedWhen = PresenceChange.DISAPPEAR,
        )

        // when
        val result = condition.isConditionSatisfied(
            previous = textContent("재고 있음\n재고 있음"),
            current = textContent("재고 있음"),
        )

        // then
        assertTrue(result)
    }

    @Test
    fun `키워드 등장 조건은 키워드가 사라져도 충족되지 않음`() {
        // given
        val condition = KeywordCondition.from(
            tower = tower,
            keyword = Keyword("재고 있음"),
            satisfiedWhen = PresenceChange.APPEAR,
        )

        // when
        val result = condition.isConditionSatisfied(
            previous = textContent("재고 있음"),
            current = textContent("품절"),
        )

        // then
        assertFalse(result)
    }

    @Test
    fun `키워드 사라짐 조건은 키워드가 나타나도 충족되지 않음`() {
        // given
        val condition = KeywordCondition.from(
            tower = tower,
            keyword = Keyword("재고 있음"),
            satisfiedWhen = PresenceChange.DISAPPEAR,
        )

        // when
        val result = condition.isConditionSatisfied(
            previous = textContent("품절"),
            current = textContent("재고 있음"),
        )

        // then
        assertFalse(result)
    }

    @Test
    fun `키워드가 등장한 횟수가 같으면 주변 내용이 바뀌어도 조건을 충족하지 않음`() {
        // given
        val condition = KeywordCondition.from(
            tower = tower,
            keyword = Keyword("재고 있음"),
            satisfiedWhen = PresenceChange.APPEAR,
        )

        // when
        val result = condition.isConditionSatisfied(
            previous = textContent("재고 있음 1개"),
            current = textContent("재고 있음 5개"),
        )

        // then
        assertFalse(result)
    }

    @Test
    fun `키워드가 이전 본문과 현재 본문에 모두 없으면 조건을 충족하지 않음`() {
        // given
        val condition = KeywordCondition.from(
            tower = tower,
            keyword = Keyword("재고 있음"),
            satisfiedWhen = PresenceChange.APPEAR,
        )

        // when
        val result = condition.isConditionSatisfied(
            previous = textContent("품절"),
            current = textContent("일시 품절"),
        )

        // then
        assertFalse(result)
    }

    @Test
    fun `키워드 등장 조건을 충족하면 현재 화면의 그 키워드 위치를 칠할 수 있는 영역으로 돌려줌`() {
        // given
        val condition = KeywordCondition.from(tower, Keyword("재고 있음"), PresenceChange.APPEAR)

        // when
        val areasToHighlight = condition.findAppearedAreas(
            previous = textContent("품절"),
            current = textContent("재고 있음"),
            currentAreas = highlightableAreas,
        )

        // then
        assertEquals(listOf(keywordArea), areasToHighlight)
    }

    @Test
    fun `키워드 조건을 충족하지 않으면 현재 화면에 키워드가 있어도 칠할 수 있는 영역이 없음`() {
        // given
        val condition = KeywordCondition.from(tower, Keyword("재고 있음"), PresenceChange.APPEAR)

        // when
        val areasToHighlight = condition.findAppearedAreas(
            previous = textContent("재고 있음"),
            current = textContent("재고 있음 1개"),
            currentAreas = highlightableAreas,
        )

        // then
        assertEquals(emptyList(), areasToHighlight)
    }

    @Test
    fun `키워드 사라짐 조건을 충족하면 직전 화면의 그 키워드 위치만 사라진 영역으로 돌려줌`() {
        // given
        val condition = KeywordCondition.from(tower, Keyword("재고 있음"), PresenceChange.DISAPPEAR)
        val previous = textContent("재고 있음\n재고 있음")
        val current = textContent("재고 있음")

        // when
        val disappearedAreas = condition.findDisappearedAreas(previous, current, highlightableAreas)
        val appearedAreas = condition.findAppearedAreas(previous, current, highlightableAreas)

        // then
        assertEquals(listOf(keywordArea), disappearedAreas)
        assertEquals(emptyList(), appearedAreas)
    }

    @Test
    fun `키워드 등장 조건은 충족해도 사라진 영역이 없음`() {
        // given
        val condition = KeywordCondition.from(tower, Keyword("재고 있음"), PresenceChange.APPEAR)

        // when
        val disappearedAreas = condition.findDisappearedAreas(
            previous = textContent("품절"),
            current = textContent("재고 있음"),
            previousAreas = highlightableAreas,
        )

        // then
        assertEquals(emptyList(), disappearedAreas)
    }

    /** 텍스트만 비교하는 조건용 내용. 해시는 텍스트마다 다른 값이면 충분함 */
    private fun textContent(text: String): DetectionContent {
        return DetectionContent(
            textHash = TextHash("hash-of-$text"),
            detectionAreaSelector = null,
            imageHash = null,
            textLoader = { text },
        )
    }
}
