package kr.byeongmin.watchtower.domain.tower.client

import kr.byeongmin.watchtower.domain.tower.vo.TextDiff

interface TextDiffSummaryClient {
    fun summarize(textDiff: TextDiff): String
}
