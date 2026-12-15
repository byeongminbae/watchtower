package kr.byeongmin.watchtower.domain.tower.vo

import kr.byeongmin.watchtower.global.port.storage.ObjectName

@JvmInline
value class ScreenshotObjectName(override val value: String) : ObjectName {
    fun toHighlighted(): ScreenshotObjectName {
        if (value.endsWith(HIGHLIGHTED_SUFFIX)) {
            return this
        }
        return ScreenshotObjectName(value.removeSuffix(PNG_EXTENSION) + HIGHLIGHTED_SUFFIX)
    }

    fun toDisappeared(): ScreenshotObjectName {
        return ScreenshotObjectName(value.removeSuffix(PNG_EXTENSION) + DISAPPEARED_SUFFIX)
    }

    private companion object {
        const val PNG_EXTENSION = ".png"
        const val HIGHLIGHTED_SUFFIX = "-highlighted.png"
        const val DISAPPEARED_SUFFIX = "-disappeared.png"
    }
}
