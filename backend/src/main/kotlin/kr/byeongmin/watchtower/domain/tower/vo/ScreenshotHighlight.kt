package kr.byeongmin.watchtower.domain.tower.vo

class ScreenshotHighlight private constructor(
    val objectName: ScreenshotObjectName?,
    val hasChangeOutsideScreenshot: Boolean,
) {
    companion object {
        val NOT_HIGHLIGHTED = ScreenshotHighlight(objectName = null, hasChangeOutsideScreenshot = false)
        val OUTSIDE_SCREENSHOT = ScreenshotHighlight(objectName = null, hasChangeOutsideScreenshot = true)

        fun from(objectName: ScreenshotObjectName): ScreenshotHighlight {
            return ScreenshotHighlight(objectName = objectName, hasChangeOutsideScreenshot = false)
        }
    }
}
