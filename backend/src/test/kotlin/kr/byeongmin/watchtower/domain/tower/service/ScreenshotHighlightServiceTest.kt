package kr.byeongmin.watchtower.domain.tower.service

import ch.qos.logback.classic.Level
import kr.byeongmin.watchtower.LogRecorder
import kr.byeongmin.watchtower.domain.tower.dto.CrawlResultMessageDto.PageContent
import kr.byeongmin.watchtower.domain.tower.entity.Tower
import kr.byeongmin.watchtower.domain.tower.entity.TowerSnapshot
import kr.byeongmin.watchtower.domain.tower.vo.HighlightableAreasObjectName
import kr.byeongmin.watchtower.domain.tower.vo.HighlightedScreenshots
import kr.byeongmin.watchtower.domain.tower.vo.ScreenshotObjectName
import kr.byeongmin.watchtower.domain.tower.vo.TextHash
import kr.byeongmin.watchtower.global.port.storage.ObjectStorage
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.RegisterExtension
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.springframework.http.MediaType
import tools.jackson.module.kotlin.jacksonObjectMapper
import java.awt.Color
import java.awt.Graphics2D
import java.awt.Rectangle
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ScreenshotHighlightServiceTest {
    @JvmField
    @RegisterExtension
    val logRecorder = LogRecorder(ScreenshotHighlightService::class)

    private val screenshotObjectName = ScreenshotObjectName("towers/7/2026-11-03T01:00:01.000Z.png")
    private val previousScreenshotObjectName = ScreenshotObjectName("towers/7/2026-11-02T01:00:01.000Z.png")
    private val currentHighlightedScreenshotObjectName =
        ScreenshotObjectName("towers/7/2026-11-03T01:00:01.000Z-highlighted.png")
    private val previousHighlightedScreenshotObjectName =
        ScreenshotObjectName("towers/7/2026-11-03T01:00:01.000Z-previous-highlighted.png")
    private val highlightableAreasObjectName =
        HighlightableAreasObjectName("towers/7/2026-11-03T01:00:01.000Z-highlightable-areas.json")
    private val previousHighlightableAreasObjectName =
        HighlightableAreasObjectName("towers/7/2026-11-02T01:00:01.000Z-highlightable-areas.json")

    private val objectMapper = jacksonObjectMapper()
    private val highlightableAreasJson = objectMapper.writeValueAsBytes(
        mapOf(
            "textAreas" to emptyList<Any>(),
            "imageAreas" to emptyList<Any>(),
            "keywordAreas" to emptyMap<String, Any>(),
        ),
    )
    private val objectStorage = mock<ObjectStorage> {
        on { getObject(highlightableAreasObjectName) } doReturn highlightableAreasJson
        on { getObject(previousHighlightableAreasObjectName) } doReturn highlightableAreasJson
    }
    private val screenshotHighlightService = ScreenshotHighlightService(objectStorage, objectMapper)

    private val topArea = Rectangle(0, 0, 300, 20)
    private val areaBelowScreenshot = Rectangle(0, 100, 300, 20)

    private fun tower(
        changedAreas: List<Rectangle> = emptyList(),
        disappearedAreas: List<Rectangle> = emptyList(),
    ): Tower {
        return mock {
            on { findChangedAreas(any(), any(), any()) } doReturn changedAreas
            on { findDisappearedAreas(any(), any(), any()) } doReturn disappearedAreas
        }
    }

    private fun stubScreenshots(previous: ByteArray, current: ByteArray) {
        whenever(objectStorage.getObject(previousScreenshotObjectName)).thenReturn(previous)
        whenever(objectStorage.getObject(screenshotObjectName)).thenReturn(current)
    }

    private fun highlightChanges(
        tower: Tower,
        previousScreenshotObjectName: ScreenshotObjectName? = this.previousScreenshotObjectName,
        previousHighlightableAreasObjectName: HighlightableAreasObjectName? = this.previousHighlightableAreasObjectName,
        highlightableAreasObjectName: HighlightableAreasObjectName? = this.highlightableAreasObjectName,
    ): HighlightedScreenshots {
        val previousSnapshot = mock<TowerSnapshot> {
            on { screenshotObjectName } doReturn previousScreenshotObjectName
            on { this.highlightableAreasObjectName } doReturn previousHighlightableAreasObjectName
        }
        val pageContent = PageContent(
            textHash = TextHash("a".repeat(64)),
            dateTimeIgnoredTextHash = TextHash("a".repeat(64)),
            detectionAreaSelector = null,
            textObjectName = null,
            screenshotObjectName = screenshotObjectName,
            highlightableAreasObjectName = highlightableAreasObjectName,
            imageHash = null,
        )
        return screenshotHighlightService.highlightChanges(
            tower = tower,
            previousSnapshot = previousSnapshot,
            previousDetectionContent = mock(),
            pageContent = pageContent,
            currentDetectionContent = mock(),
        )
    }

    private fun screenshotPng(draw: Graphics2D.() -> Unit = {}): ByteArray {
        val image = BufferedImage(300, 100, BufferedImage.TYPE_INT_RGB)
        image.createGraphics().apply {
            color = Color.WHITE
            fillRect(0, 0, image.width, image.height)
            color = Color.BLACK
            draw()
            dispose()
        }
        val png = ByteArrayOutputStream()
        ImageIO.write(image, "png", png)
        return png.toByteArray()
    }

    @Test
    fun `이번 화면에 새로 생긴 곳은 이번 스크린샷에 칠해 저장함`() {
        // given
        stubScreenshots(previous = screenshotPng(), current = screenshotPng { fillRect(10, 5, 50, 10) })

        // when
        val result = highlightChanges(tower(changedAreas = listOf(topArea)))

        // then
        verify(objectStorage).putObject(
            eq(currentHighlightedScreenshotObjectName),
            any(),
            eq(MediaType.IMAGE_PNG_VALUE),
        )
        assertEquals(currentHighlightedScreenshotObjectName, result.current.objectName)
        assertNull(result.previous.objectName)
    }

    @Test
    fun `이번 화면에서 사라진 곳은 그 내용이 남아 있는 직전 스크린샷에 칠해 저장함`() {
        // given
        stubScreenshots(previous = screenshotPng { fillRect(10, 5, 50, 10) }, current = screenshotPng())

        // when
        val result = highlightChanges(tower(disappearedAreas = listOf(topArea)))

        // then
        val savedPng = argumentCaptor<ByteArray>()
        verify(objectStorage).putObject(
            eq(previousHighlightedScreenshotObjectName),
            savedPng.capture(),
            eq(MediaType.IMAGE_PNG_VALUE),
        )
        val savedImage = ImageIO.read(ByteArrayInputStream(savedPng.firstValue))
        val disappearedContentColor = Color(savedImage.getRGB(20, 10))
        assertTrue(disappearedContentColor.red > 0)
        assertEquals(0, disappearedContentColor.green)
        assertNull(result.current.objectName)
        assertEquals(previousHighlightedScreenshotObjectName, result.previous.objectName)
    }

    @Test
    fun `새로 생긴 곳과 사라진 곳이 함께 있으면 두 스크린샷을 서로 다른 이름으로 저장함`() {
        // given
        stubScreenshots(
            previous = screenshotPng { fillRect(10, 5, 50, 10) },
            current = screenshotPng { fillRect(150, 2, 50, 7) },
        )

        // when
        val result = highlightChanges(tower(changedAreas = listOf(topArea), disappearedAreas = listOf(topArea)))

        // then
        assertEquals(currentHighlightedScreenshotObjectName, result.current.objectName)
        assertEquals(previousHighlightedScreenshotObjectName, result.previous.objectName)
        assertNotEquals(previousScreenshotObjectName.toHighlighted(), result.previous.objectName)
    }

    @Test
    fun `스크린샷에 달라진 곳이 없고 칠할 위치가 스크린샷보다 아래에 있으면 범위 밖에서 바뀐 것으로 봄`() {
        // given
        stubScreenshots(previous = screenshotPng(), current = screenshotPng())

        // when
        val result = highlightChanges(tower(changedAreas = listOf(areaBelowScreenshot)))

        // then
        assertNull(result.current.objectName)
        assertTrue(result.hasChangeOutsideScreenshot())
    }

    @Test
    fun `칠할 위치가 없으면 스크린샷을 읽지 않음`() {
        // when
        val result = highlightChanges(tower())

        // then
        assertNull(result.current.objectName)
        assertNull(result.previous.objectName)
        verify(objectStorage, never()).getObject(screenshotObjectName)
        verify(objectStorage, never()).getObject(previousScreenshotObjectName)
    }

    @Test
    fun `크롤러가 칠할 수 있는 영역을 보내지 않은 결과는 새로 생긴 곳을 칠하지 않음`() {
        // when
        val result = highlightChanges(
            tower(changedAreas = listOf(topArea)),
            highlightableAreasObjectName = null,
        )

        // then
        assertNull(result.current.objectName)
        verify(objectStorage, never()).getObject(screenshotObjectName)
    }

    @Test
    fun `직전 버전에 칠할 수 있는 영역이 남아 있지 않으면 사라진 곳을 칠하지 않음`() {
        // when
        val result = highlightChanges(
            tower(disappearedAreas = listOf(topArea)),
            previousHighlightableAreasObjectName = null,
        )

        // then
        assertNull(result.previous.objectName)
        verify(objectStorage, never()).getObject(previousScreenshotObjectName)
    }

    @Test
    fun `직전 버전에 스크린샷이 없으면 새로 생긴 곳과 사라진 곳을 모두 칠하지 않음`() {
        // when
        val result = highlightChanges(
            tower(changedAreas = listOf(topArea), disappearedAreas = listOf(topArea)),
            previousScreenshotObjectName = null,
        )

        // then
        assertNull(result.current.objectName)
        assertNull(result.previous.objectName)
        verify(objectStorage, never()).getObject(screenshotObjectName)
    }

    @Test
    fun `스크린샷을 읽지 못하면 칠하지 않은 것으로 보고 운영자에게 알림`() {
        // given
        whenever(objectStorage.getObject(screenshotObjectName)).thenThrow(RuntimeException("외부 서비스 실패"))

        // when
        val result = highlightChanges(tower(changedAreas = listOf(topArea)))

        // then
        assertNull(result.current.objectName)
        assertEquals(1, logRecorder.findMessages(Level.ERROR).size)
    }
}
