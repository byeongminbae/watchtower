package kr.byeongmin.watchtower.domain.tower.vo

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

class TextDiffTest {
    @Test
    fun `사라진 줄은 - 로, 새로 생긴 줄은 + 로 표시한 unified diff 를 만듦`() {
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
            textDiff.unifiedDiff
        )
    }
}
