package kr.byeongmin.watchtower.domain.tower.vo

import org.junit.jupiter.api.Test
import tools.jackson.module.kotlin.jacksonObjectMapper
import tools.jackson.module.kotlin.readValue
import java.awt.Rectangle
import kotlin.test.assertEquals

class HighlightableAreasTest {
    private val objectMapper = jacksonObjectMapper()

    @Test
    fun `크롤러가 저장한 칠할 수 있는 영역 JSON 을 글자, 이미지, 키워드 위치로 읽음`() {
        // given
        val highlightableAreasJson = objectMapper.writeValueAsBytes(
            mapOf(
                "textAreas" to listOf(mapOf("x" to 10, "y" to 20, "width" to 300, "height" to 16)),
                "imageAreas" to listOf(mapOf("x" to 0, "y" to 100, "width" to 120, "height" to 80)),
                "keywordAreas" to mapOf("재입고" to listOf(mapOf("x" to 40, "y" to 20, "width" to 30, "height" to 16))),
            ),
        )

        // when
        val highlightableAreas = objectMapper.readValue<HighlightableAreas>(highlightableAreasJson)

        // then
        assertEquals(listOf(Rectangle(10, 20, 300, 16)), highlightableAreas.textAreas)
        assertEquals(listOf(Rectangle(0, 100, 120, 80)), highlightableAreas.imageAreas)
        assertEquals(listOf(Rectangle(40, 20, 30, 16)), highlightableAreas.findKeywordAreas(Keyword("재입고")))
    }
}
