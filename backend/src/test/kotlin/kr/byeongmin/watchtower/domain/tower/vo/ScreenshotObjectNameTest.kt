package kr.byeongmin.watchtower.domain.tower.vo

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

class ScreenshotObjectNameTest {
    @Test
    fun `스크린샷 이름에 강조 표시를 붙인 이름으로 바꿈`() {
        // given
        val screenshotObjectName = ScreenshotObjectName("towers/7/2026-11-03T01:00:01.000Z.png")

        // when
        val highlightedObjectName = screenshotObjectName.toHighlighted()

        // then
        assertEquals(ScreenshotObjectName("towers/7/2026-11-03T01:00:01.000Z-highlighted.png"), highlightedObjectName)
    }

    @Test
    fun `이미 강조 표시가 붙은 스크린샷 이름은 그대로 돌려줌`() {
        // given
        val screenshotObjectName = ScreenshotObjectName("towers/7/2026-11-03T01:00:01.000Z-highlighted.png")

        // when
        val highlightedObjectName = screenshotObjectName.toHighlighted()

        // then
        assertEquals(screenshotObjectName, highlightedObjectName)
    }

    @Test
    fun `스크린샷 이름에 사라진 곳 표시를 붙인 이름으로 바꿈`() {
        // given
        val screenshotObjectName = ScreenshotObjectName("towers/7/2026-11-03T01:00:01.000Z.png")

        // when
        val previousHighlightedObjectName = screenshotObjectName.toPreviousHighlighted()

        // then
        assertEquals(
            ScreenshotObjectName("towers/7/2026-11-03T01:00:01.000Z-previous-highlighted.png"),
            previousHighlightedObjectName,
        )
    }
}
