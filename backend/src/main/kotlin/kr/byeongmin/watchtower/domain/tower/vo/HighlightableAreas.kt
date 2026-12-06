package kr.byeongmin.watchtower.domain.tower.vo

import java.awt.Rectangle

class HighlightableAreas(
    val textAreas: List<Rectangle>,
    val imageAreas: List<Rectangle>,
    private val keywordAreas: Map<String, List<Rectangle>>,
) {
    fun findKeywordAreas(keyword: Keyword): List<Rectangle> {
        return keywordAreas[keyword.value].orEmpty()
    }
}
