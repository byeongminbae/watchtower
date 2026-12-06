package kr.byeongmin.watchtower.domain.tower.vo

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DetectionContentTest {
    private fun content(
        textHash: TextHash = TextHash("a".repeat(64)),
        detectionAreaSelector: CssSelector? = null,
        imageHash: ImageHash? = null,
        textLoader: () -> String = { "재고 있음" },
    ): DetectionContent {
        return DetectionContent(
            textHash = textHash,
            detectionAreaSelector = detectionAreaSelector,
            imageHash = imageHash,
            textLoader = textLoader,
        )
    }

    @Test
    fun `텍스트 해시와 감시 영역과 이미지 해시가 모두 같아야 같은 내용으로 봄`() {
        // given
        val previous = content(detectionAreaSelector = CssSelector(".stock"), imageHash = ImageHash("b".repeat(64)))

        // when
        val results = listOf(
            previous == content(detectionAreaSelector = CssSelector(".stock"), imageHash = ImageHash("b".repeat(64))),
            previous == content(
                textHash = TextHash("c".repeat(64)),
                detectionAreaSelector = CssSelector(".stock"),
                imageHash = ImageHash("b".repeat(64)),
            ),
            previous == content(detectionAreaSelector = CssSelector(".price"), imageHash = ImageHash("b".repeat(64))),
            previous == content(detectionAreaSelector = CssSelector(".stock"), imageHash = null),
        )

        // then
        assertEquals(listOf(true, false, false, false), results)
    }

    @Test
    fun `감시 영역이 같아야 같은 범위에서 뽑은 내용으로 봄`() {
        // when, then
        assertTrue(
            content(
                detectionAreaSelector = CssSelector(".stock"),
            ).hasSameDetectionArea(content(detectionAreaSelector = CssSelector(".stock"))),
        )
        assertFalse(
            content(
                detectionAreaSelector = CssSelector(".stock"),
            ).hasSameDetectionArea(content(detectionAreaSelector = null)),
        )
    }

    @Test
    fun `텍스트 해시가 다르면 텍스트가 달라졌다고 봄`() {
        // given
        val previous = content(textHash = TextHash("a".repeat(64)))

        // when
        val changed = previous.hasDifferentText(content(textHash = TextHash("b".repeat(64))))
        val unchanged = previous.hasDifferentText(content(textHash = TextHash("a".repeat(64))))

        // then
        assertTrue(changed)
        assertFalse(unchanged)
    }

    @Test
    fun `이미지를 수집하지 않은 버전과는 이미지가 달라졌다고 보지 않음`() {
        // when
        val changed = content(
            imageHash = ImageHash("a".repeat(64)),
        ).hasDifferentImage(content(imageHash = ImageHash("b".repeat(64))))
        val notCollectedBefore = content(
            imageHash = null,
        ).hasDifferentImage(content(imageHash = ImageHash("b".repeat(64))))

        // then
        assertTrue(changed)
        assertFalse(notCollectedBefore)
    }

    @Test
    fun `텍스트는 처음 읽을 때 한 번만 불러옴`() {
        // given
        var loadCount = 0
        val content = content(textLoader = {
            loadCount++
            "재고 있음"
        })

        // when
        val beforeRead = loadCount
        val texts = listOf(content.text, content.text)

        // then
        assertEquals(0, beforeRead)
        assertEquals(listOf("재고 있음", "재고 있음"), texts)
        assertEquals(1, loadCount)
    }
}
