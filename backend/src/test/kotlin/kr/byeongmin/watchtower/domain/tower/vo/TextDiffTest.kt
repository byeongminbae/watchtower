package kr.byeongmin.watchtower.domain.tower.vo

import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TextDiffTest {
    @Test
    fun `사라진 줄은 - 로, 새로 생긴 줄은 + 로 표시한 git 방식의 diff 를 만듦`() {
        /** given */
        val previousText = "상품명 키보드\n가격 12,000원\n품절\n"
        val currentText = "상품명 키보드\n가격 9,900원\n품절\n"

        /** when */
        val textDiff = TextDiff.of(previousText, currentText)

        /** then */
        assertEquals(
            "@@ -1,3 +1,3 @@\n" +
                    " 상품명 키보드\n" +
                    "-가격 12,000원\n" +
                    "+가격 9,900원\n" +
                    " 품절\n",
            textDiff.gitStyleDiff
        )
    }

    @Test
    fun `키워드로 거르면 바뀐 줄에 키워드가 있는 부분만 남고 키워드가 바뀌지 않은 줄에만 있는 부분은 빠짐`() {
        /** given */
        val unchangedLines = "변하지 않는 줄\n".repeat(10)
        val textDiff = TextDiff.of(
            previousText = "조회수 1\n채용 안내\n${unchangedLines}디자이너 모집\n",
            currentText = "조회수 2\n채용 안내\n${unchangedLines}디자이너 모집\n개발자 채용\n"
        )

        /** when */
        val keywordDiff = textDiff.findChangesContaining(listOf("채용", "재입고"))

        /** then */
        assertEquals(
            "@@ -11,3 +11,4 @@\n" +
                    " 변하지 않는 줄\n" +
                    " 변하지 않는 줄\n" +
                    " 디자이너 모집\n" +
                    "+개발자 채용\n",
            keywordDiff?.gitStyleDiff
        )
        assertEquals(listOf("채용", "재입고"), keywordDiff?.towerKeywords)
    }

    @Test
    fun `바뀐 줄에 키워드가 없으면 키워드로 거른 차이가 없음`() {
        /** given */
        val textDiff = TextDiff.of(previousText = "조회수 1\n채용 안내\n", currentText = "조회수 2\n채용 안내\n")

        /** when */
        val keywordDiff = textDiff.findChangesContaining(listOf("채용"))

        /** then */
        assertNull(keywordDiff)
    }

    @Test
    fun `키워드가 - 나 + 로 시작해도 페이지 글자에 그 키워드가 있으면 찾음`() {
        /** given */
        val textDiff = TextDiff.of(previousText = "정가\n", currentText = "-10%\n")

        /** when */
        val keywordDiff = textDiff.findChangesContaining(listOf("-10%"))

        /** then */
        assertEquals(textDiff.gitStyleDiff, keywordDiff?.gitStyleDiff)
    }

    @ParameterizedTest
    @CsvSource(
        "10%, 정가, -10%",
        "정가, 신규, +신규"
    )
    fun `줄 앞의 - 와 + 표시는 키워드의 일부로 보지 않음`(previousLine: String, currentLine: String, keyword: String) {
        /** given */
        val textDiff = TextDiff.of(previousText = "$previousLine\n", currentText = "$currentLine\n")

        /** when */
        val keywordDiff = textDiff.findChangesContaining(listOf(keyword))

        /** then */
        assertNull(keywordDiff)
    }
}
