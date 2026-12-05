package kr.byeongmin.watchtower.domain.tower.vo

import com.twelvemonkeys.image.ImageUtil
import java.awt.Color
import java.awt.Rectangle
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO

class Screenshot private constructor(private val objectName: String, private val image: BufferedImage) {
    fun toHighlightedObjectName(): String {
        if (objectName.endsWith(HIGHLIGHTED_SUFFIX)) {
            return objectName
        }
        return objectName.removeSuffix(PNG_EXTENSION) + HIGHLIGHTED_SUFFIX
    }

    fun toHighlightedChanges(previous: Screenshot, areasToHighlight: List<Rectangle>): Screenshot? {
        val highlights = findChangedCells(splitToColumns(), previous.splitToColumns())
            .mapNotNull { findOverlap(it, areasToHighlight) }
        if (highlights.isEmpty()) {
            return null
        }
        return Screenshot(objectName, cropWithHighlights(encloseWithPadding(highlights), highlights))
    }

    fun toPng(): ByteArray {
        val png = ByteArrayOutputStream()
        ImageIO.write(image, PNG_FORMAT, png)
        return png.toByteArray()
    }

    private fun findChangedCells(
        columns: List<ScreenshotColumn>,
        previousColumns: List<ScreenshotColumn>,
    ): List<Rectangle> {
        return columns.flatMapIndexed { index, column ->
            val changedRows = column.detectChangedRows(previousColumns.getOrNull(index))
            column.cellsToHighlight(changedRows, CELL_SIZE)
        }
    }

    private fun findOverlap(cell: Rectangle, areasToHighlight: List<Rectangle>): Rectangle? {
        return areasToHighlight
            .filter { it.intersects(cell) }
            .map { it.intersection(cell) }
            .reduceOrNull(Rectangle::union)
    }

    private fun encloseWithPadding(highlights: List<Rectangle>): Rectangle {
        val highlightBounds = highlights.reduce(Rectangle::union)
        return Rectangle(highlightBounds)
            .apply { grow(CROP_PADDING, CROP_PADDING) }
            .intersection(Rectangle(image.width, image.height))
    }

    private fun cropWithHighlights(cropArea: Rectangle, highlights: List<Rectangle>): BufferedImage {
        val croppedImage = BufferedImage(cropArea.width, cropArea.height, BufferedImage.TYPE_3BYTE_BGR)
        val graphics = croppedImage.createGraphics()
        graphics.translate(-cropArea.x, -cropArea.y)
        graphics.drawImage(image, 0, 0, null)
        graphics.color = TRANSLUCENT_RED
        highlights.forEach { graphics.fill(it) }
        graphics.dispose()
        return croppedImage
    }

    private fun splitToColumns(): List<ScreenshotColumn> {
        return (0 until image.width step CELL_SIZE).map { columnStartX ->
            val columnWidth = minOf(CELL_SIZE, image.width - columnStartX)
            ScreenshotColumn(
                image.raster.createChild(
                    columnStartX,
                    0,
                    columnWidth,
                    image.height,
                    columnStartX,
                    0,
                    null,
                ),
            )
        }
    }

    companion object {
        private const val PNG_FORMAT = "png"
        private const val PNG_EXTENSION = ".png"
        private const val HIGHLIGHTED_SUFFIX = "-highlighted.png"
        private const val CELL_SIZE = 32
        private const val HIGHLIGHT_OPACITY = 0.35
        private val TRANSLUCENT_RED = Color(1f, 0f, 0f, HIGHLIGHT_OPACITY.toFloat())
        private const val CROP_PADDING = 50

        fun from(objectName: String, png: ByteArray): Screenshot {
            val image = ImageIO.read(ByteArrayInputStream(png))
                ?: throw IllegalStateException("이미지로 읽을 수 없는 스크린샷 objectName=$objectName")

            // PNG 는 저장 방식에 따라 ARGB, int RGB, 팔레트 등 서로 다른 형식으로 읽힘.
            // 형식이 다르면 같은 화면이어도 픽셀 바이트가 달라 전부 바뀐 것으로 잡히고, 로우를 바이트 배열로 꺼낼 수도 없어서
            // 비교 전에 모든 스크린샷을 같은 형식으로 맞춤
            return Screenshot(objectName, ImageUtil.toBuffered(image, BufferedImage.TYPE_3BYTE_BGR))
        }
    }
}
