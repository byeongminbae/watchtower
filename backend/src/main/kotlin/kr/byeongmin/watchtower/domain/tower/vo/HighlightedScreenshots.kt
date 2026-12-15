package kr.byeongmin.watchtower.domain.tower.vo

class HighlightedScreenshots(val current: ScreenshotHighlight, val previous: ScreenshotHighlight) {
    fun hasChangeOutsideScreenshot(): Boolean {
        return current.hasChangeOutsideScreenshot || previous.hasChangeOutsideScreenshot
    }
}
