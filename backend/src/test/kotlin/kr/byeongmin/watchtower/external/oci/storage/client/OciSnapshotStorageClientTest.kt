package kr.byeongmin.watchtower.external.oci.storage.client

import com.oracle.bmc.model.BmcException
import com.oracle.bmc.objectstorage.ObjectStorageClient
import com.oracle.bmc.objectstorage.requests.PutObjectRequest
import com.oracle.bmc.objectstorage.responses.GetObjectResponse
import kr.byeongmin.watchtower.domain.tower.vo.HighlightableAreasObjectName
import kr.byeongmin.watchtower.domain.tower.vo.Keyword
import kr.byeongmin.watchtower.domain.tower.vo.Screenshot
import kr.byeongmin.watchtower.domain.tower.vo.ScreenshotObjectName
import kr.byeongmin.watchtower.domain.tower.vo.TextObjectName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertDoesNotThrow
import org.junit.jupiter.api.assertThrows
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import tools.jackson.module.kotlin.jacksonObjectMapper
import java.awt.Rectangle
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertSame

class OciSnapshotStorageClientTest {
    private val objectStorageClient = mock<ObjectStorageClient>()
    private val objectMapper = jacksonObjectMapper()
    private val ociSnapshotStorageClient = OciSnapshotStorageClient(
        objectStorageClient = objectStorageClient,
        objectMapper = objectMapper,
        namespaceName = "namespace",
        bucketName = "bucket",
    )

    @Test
    fun `크롤러가 UTF-8 평문으로 저장한 텍스트를 그대로 읽음`() {
        // given
        val text = "재입고 알림"
        whenever(objectStorageClient.getObject(any())).thenReturn(
            GetObjectResponse.builder().inputStream(text.toByteArray().inputStream()).build(),
        )

        // when
        val result = ociSnapshotStorageClient.getText(TextObjectName("towers/7/2026-11-04T01:00:00.000Z.txt"))

        // then
        assertEquals(text, result)
    }

    @Test
    fun `크롤러가 저장한 칠할 수 있는 영역을 글자, 이미지, 키워드 위치로 읽음`() {
        // given
        val highlightableAreasJson = objectMapper.writeValueAsBytes(
            mapOf(
                "textAreas" to listOf(mapOf("x" to 10, "y" to 20, "width" to 300, "height" to 16)),
                "imageAreas" to listOf(mapOf("x" to 0, "y" to 100, "width" to 120, "height" to 80)),
                "keywordAreas" to mapOf("재입고" to listOf(mapOf("x" to 40, "y" to 20, "width" to 30, "height" to 16))),
            ),
        )
        whenever(objectStorageClient.getObject(any())).thenReturn(
            GetObjectResponse.builder().inputStream(highlightableAreasJson.inputStream()).build(),
        )

        // when
        val highlightableAreas = ociSnapshotStorageClient.getHighlightableAreas(
            HighlightableAreasObjectName("towers/7/2026-11-04T01:00:00.000Z-highlightable-areas.json"),
        )

        // then
        assertEquals(listOf(Rectangle(10, 20, 300, 16)), highlightableAreas.textAreas)
        assertEquals(listOf(Rectangle(0, 100, 120, 80)), highlightableAreas.imageAreas)
        assertEquals(listOf(Rectangle(40, 20, 30, 16)), highlightableAreas.findKeywordAreas(Keyword("재입고")))
    }

    @Test
    fun `스크린샷은 PNG 형식으로 저장함`() {
        // given
        val png = byteArrayOf(1, 2, 3)
        val screenshot = mock<Screenshot> {
            on { toPng() } doReturn png
        }

        // when
        ociSnapshotStorageClient.saveScreenshot(
            ScreenshotObjectName("towers/7/2026-11-04T01:00:00.000Z-highlighted.png"),
            screenshot,
        )

        // then
        val putObjectRequest = argumentCaptor<PutObjectRequest>()
        verify(objectStorageClient).putObject(putObjectRequest.capture())
        assertEquals("towers/7/2026-11-04T01:00:00.000Z-highlighted.png", putObjectRequest.firstValue.objectName)
        assertEquals("image/png", putObjectRequest.firstValue.contentType)
        assertContentEquals(png, putObjectRequest.firstValue.putObjectBody.readAllBytes())
    }

    @Test
    fun `스크린샷은 저장된 바이트를 그대로 돌려줌`() {
        // given
        val png = byteArrayOf(1, 2, 3)
        whenever(objectStorageClient.getObject(any())).thenReturn(
            GetObjectResponse.builder().inputStream(png.inputStream()).build(),
        )

        // when
        val result = ociSnapshotStorageClient.getScreenshotBytes(
            ScreenshotObjectName("towers/7/2026-11-04T01:00:00.000Z-highlighted.png"),
        )

        // then
        assertContentEquals(png, result)
    }

    @Test
    fun `이미 없는 객체를 지우면 지운 것으로 보고 넘어감`() {
        // given
        whenever(objectStorageClient.deleteObject(any()))
            .thenThrow(BmcException(404, "ObjectNotFound", "없음", "request-id"))

        // when, then
        assertDoesNotThrow {
            ociSnapshotStorageClient.deleteObject(
                TextObjectName("towers/7/2026-11-04T01:00:00.000Z.txt"),
            )
        }
    }

    @Test
    fun `객체를 지우다 404 외의 오류가 나면 실패함`() {
        // given
        val storageFailure = BmcException(500, "InternalServerError", "오류", "request-id")
        whenever(objectStorageClient.deleteObject(any())).thenThrow(storageFailure)

        // when
        val exception = assertThrows<BmcException> {
            ociSnapshotStorageClient.deleteObject(TextObjectName("towers/7/2026-11-04T01:00:00.000Z.txt"))
        }

        // then
        assertSame(storageFailure, exception)
    }
}
