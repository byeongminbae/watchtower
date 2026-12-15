package kr.byeongmin.watchtower.domain.tower.vo

data class ScreenshotHighlight(val objectName: ScreenshotObjectName?, val hasChangeOutsideScreenshot: Boolean) {
    companion object {
        val NONE = ScreenshotHighlight(objectName = null, hasChangeOutsideScreenshot = false)
    }
}
