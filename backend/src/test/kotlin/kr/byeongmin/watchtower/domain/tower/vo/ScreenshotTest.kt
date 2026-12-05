package kr.byeongmin.watchtower.domain.tower.vo

import org.junit.jupiter.api.Test
import java.awt.Color
import java.awt.Graphics2D
import java.awt.Rectangle
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class ScreenshotTest {
    private fun screenshot(
        objectName: String = "towers/7/2026-11-03T01:00:01.000Z.png",
        width: Int = 200,
        height: Int = 300,
        draw: Graphics2D.() -> Unit = {},
    ): Screenshot {
        val image = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
        val graphics = image.createGraphics()
        graphics.color = Color.WHITE
        graphics.fillRect(0, 0, width, height)
        graphics.draw()
        graphics.dispose()

        val png = ByteArrayOutputStream()
        ImageIO.write(image, "png", png)
        return Screenshot.from(objectName, png.toByteArray())
    }

    private fun Graphics2D.drawContent(
        top: Int,
        contentId: Int,
        left: Int = CONTENT_LEFT,
        right: Int = CONTENT_RIGHT,
    ) {
        repeat(CONTENT_HEIGHT) { rowInContent ->
            val y = top + rowInContent
            val grayUniqueToContentAndRow = (contentId * CONTENT_HEIGHT) + rowInContent
            color = Color(grayUniqueToContentAndRow, grayUniqueToContentAndRow, grayUniqueToContentAndRow)
            drawLine(left, y, right, y)
            color = Color.BLACK
            (left..right step 8).forEach { x -> drawLine(x, y, x, y) }
        }
    }

    private fun Screenshot.toImage(): BufferedImage {
        return ImageIO.read(ByteArrayInputStream(toPng()))
    }

    private fun Screenshot.highlightedRows(): Set<Int> {
        val image = ImageIO.read(ByteArrayInputStream(toPng()))
        return (0 until image.height).filter { y ->
            (0 until image.width).any { x ->
                val pixel = Color(image.getRGB(x, y))
                (pixel.red - pixel.green) > 60
            }
        }.toSet()
    }

    @Test
    fun `같은 스크린샷끼리 비교하면 칠할 곳이 없어 하이라이트 스크린샷을 만들지 않음`() {
        // given
        val previous = screenshot { drawContent(top = 100, contentId = 1) }
        val current = screenshot { drawContent(top = 100, contentId = 1) }

        // when
        val highlighted = current.toHighlightedChanges(previous, WHOLE_AREA)

        // then
        assertNull(highlighted)
    }

    @Test
    fun `위에 내용이 추가돼 아래 내용이 밀려도 추가된 내용이 걸친 칸만 칠함`() {
        // given
        val previous = screenshot(height = 300) { drawContent(top = 100, contentId = 1) }
        val current = screenshot(height = 340) {
            drawContent(top = 10, contentId = 2)
            drawContent(top = 140, contentId = 1)
        }

        // when
        val highlighted = current.toHighlightedChanges(previous, WHOLE_AREA)

        // then
        assertEquals((0..63).toSet(), highlighted?.highlightedRows())
    }

    @Test
    fun `높이는 그대로고 내용만 페이지 다른 곳에 있는 내용으로 바뀌어도 바뀐 내용이 걸친 칸을 칠함`() {
        // given
        val previous = screenshot {
            drawContent(top = 40, contentId = 1)
            drawContent(top = 100, contentId = 2)
            drawContent(top = 160, contentId = 1)
        }
        val current = screenshot {
            drawContent(top = 40, contentId = 1)
            drawContent(top = 100, contentId = 1)
            drawContent(top = 160, contentId = 1)
        }

        // when
        val highlighted = current.toHighlightedChanges(previous, WHOLE_AREA)

        // then
        val changedCellsInCroppedImage = 50..113
        assertEquals(changedCellsInCroppedImage.toSet(), highlighted?.highlightedRows())
    }

    @Test
    fun `내용이 사라지기만 하면 현재 스크린샷에 칠할 곳이 없어 하이라이트 스크린샷을 만들지 않음`() {
        // given
        val previous = screenshot(height = 300) {
            drawContent(top = 40, contentId = 1)
            drawContent(top = 140, contentId = 2)
        }
        val current = screenshot(height = 240) { drawContent(top = 80, contentId = 2) }

        // when
        val highlighted = current.toHighlightedChanges(previous, WHOLE_AREA)

        // then
        assertNull(highlighted)
    }

    @Test
    fun `칠할 수 있는 영역 밖에서만 바뀌면 하이라이트 스크린샷을 만들지 않음`() {
        // given
        val previous = screenshot { drawContent(top = 200, contentId = 1) }
        val current = screenshot { drawContent(top = 200, contentId = 2) }

        // when
        val highlighted = current.toHighlightedChanges(previous, listOf(Rectangle(0, 0, 200, 100)))

        // then
        assertNull(highlighted)
    }

    @Test
    fun `칠할 수 있는 영역 안의 변화만 칠하고 그 영역 밖의 변화는 잘라냄`() {
        // given
        val previous = screenshot {
            drawContent(top = 40, contentId = 1)
            drawContent(top = 200, contentId = 2)
        }
        val current = screenshot {
            drawContent(top = 40, contentId = 3)
            drawContent(top = 200, contentId = 4)
        }

        // when
        val highlighted = current.toHighlightedChanges(previous, listOf(Rectangle(0, 0, 200, 100)))

        // then
        assertEquals((32..95).toSet(), highlighted?.highlightedRows())
        assertEquals(95 + 50 + 1, highlighted?.toImage()?.height)
    }

    @Test
    fun `바뀐 칸 중 칠할 수 있는 영역과 겹치는 부분만 칠함`() {
        // given
        val previous = screenshot()
        val current = screenshot { drawContent(top = 100, contentId = 1) }

        // when
        val highlighted = current.toHighlightedChanges(previous, listOf(Rectangle(0, 100, 200, 10)))

        // then
        assertEquals((50..59).toSet(), highlighted?.highlightedRows())
    }

    @Test
    fun `칠한 곳의 상하좌우로 50px 만 남기고 나머지는 잘라냄`() {
        // given
        val previous = screenshot(width = 600, height = 600)
        val current = screenshot(width = 600, height = 600) {
            drawContent(top = 300, contentId = 1, left = 300, right = 339)
        }

        // when
        val highlighted = current.toHighlightedChanges(previous, WHOLE_AREA)?.toImage()

        // then
        val changedCellsSize = 64
        assertEquals(changedCellsSize + (50 * 2), highlighted?.width)
        assertEquals(changedCellsSize + (50 * 2), highlighted?.height)
    }

    @Test
    fun `멀리 떨어진 변화도 모두 감싸는 한 구역으로 잘라냄`() {
        // given
        val previous = screenshot(height = 1000)
        val current = screenshot(height = 1000) {
            drawContent(top = 100, contentId = 1)
            drawContent(top = 800, contentId = 2)
        }

        // when
        val highlighted = current.toHighlightedChanges(previous, WHOLE_AREA)

        // then
        val firstChangedCellTop = 96
        val lastChangedCellBottom = 863
        val cropTop = firstChangedCellTop - 50
        assertEquals((lastChangedCellBottom + 50) - cropTop + 1, highlighted?.toImage()?.height)
        assertEquals((50..113).toSet() + ((800 - cropTop)..(863 - cropTop)), highlighted?.highlightedRows())
    }

    @Test
    fun `바뀐 칸은 원래 화면이 비치도록 반투명한 빨간색으로 칠함`() {
        // given
        val previous = screenshot()
        val current = screenshot { drawContent(top = 100, contentId = 1) }

        // when
        val highlighted = current.toHighlightedChanges(previous, WHOLE_AREA)

        // then
        val highlightedImage = assertNotNull(highlighted).toImage()
        val cropTop = 96 - 50
        val backgroundInChangedCell = Color(highlightedImage.getRGB(5, 100 - cropTop))
        assertEquals(255, backgroundInChangedCell.red)
        assertEquals(true, backgroundInChangedCell.green in 150..180)
        assertEquals(Color.WHITE.rgb, highlightedImage.getRGB(5, 50 - cropTop))
    }

    @Test
    fun `하이라이트 스크린샷은 원래 스크린샷 이름에 강조 표시를 붙인 이름을 씀`() {
        // given
        val previous = screenshot()
        val current = screenshot(objectName = "towers/7/2026-11-03T01:00:01.000Z.png") {
            drawContent(top = 100, contentId = 1)
        }

        // when
        val highlighted = current.toHighlightedChanges(previous, WHOLE_AREA)

        // then
        assertEquals("towers/7/2026-11-03T01:00:01.000Z-highlighted.png", highlighted?.toHighlightedObjectName())
    }

    @Test
    fun `이미지가 아닌 값으로는 스크린샷을 만들 수 없음`() {
        // when
        val result = runCatching {
            Screenshot.from("towers/7/2026-11-03T01:00:01.000Z.png", "이미지 아님".toByteArray())
        }

        // then
        assertIs<IllegalStateException>(result.exceptionOrNull())
    }

    @Test
    fun `스크린샷 이름에 강조 표시를 붙인 이름으로 바꿈`() {
        // given
        val screenshot = screenshot(objectName = "towers/7/2026-11-03T01:00:01.000Z.png")

        // when
        val highlightedObjectName = screenshot.toHighlightedObjectName()

        // then
        assertEquals("towers/7/2026-11-03T01:00:01.000Z-highlighted.png", highlightedObjectName)
    }

    @Test
    fun `이미 강조 표시가 붙은 스크린샷 이름은 그대로 돌려줌`() {
        // given
        val screenshot = screenshot(objectName = "towers/7/2026-11-03T01:00:01.000Z-highlighted.png")

        // when
        val highlightedObjectName = screenshot.toHighlightedObjectName()

        // then
        assertEquals("towers/7/2026-11-03T01:00:01.000Z-highlighted.png", highlightedObjectName)
    }

    private companion object {
        val WHOLE_AREA = listOf(Rectangle(0, 0, 10_000, 10_000))
        const val CONTENT_HEIGHT = 40
        const val CONTENT_LEFT = 20
        const val CONTENT_RIGHT = 179
    }
}
