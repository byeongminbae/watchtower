package kr.byeongmin.watchtower.domain.tower.vo

class HighlightedScreenshots(val changed: ScreenshotHighlight, val disappeared: ScreenshotHighlight) {
    fun hasChangeOutsideScreenshot(): Boolean {
        return changed.hasChangeOutsideScreenshot || disappeared.hasChangeOutsideScreenshot
    }
}
