package kr.byeongmin.watchtower.external.oci

import com.oracle.bmc.model.BmcException
import com.oracle.bmc.objectstorage.ObjectStorageClient
import com.oracle.bmc.objectstorage.requests.PutObjectRequest
import com.oracle.bmc.objectstorage.responses.GetObjectResponse
import kr.byeongmin.watchtower.domain.tower.vo.ScreenshotObjectName
import kr.byeongmin.watchtower.domain.tower.vo.TextObjectName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertDoesNotThrow
import org.junit.jupiter.api.assertThrows
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertSame

class OciObjectStorageTest {
    private val objectStorageClient = mock<ObjectStorageClient>()
    private val ociObjectStorage = OciObjectStorage(
        objectStorageClient = objectStorageClient,
        namespaceName = "namespace",
        bucketName = "bucket",
    )

    @Test
    fun `객체를 읽으면 저장된 바이트를 그대로 돌려줌`() {
        // given
        val png = byteArrayOf(1, 2, 3)
        whenever(objectStorageClient.getObject(any())).thenReturn(
            GetObjectResponse.builder().inputStream(png.inputStream()).build(),
        )

        // when
        val result = ociObjectStorage.getObject(
            ScreenshotObjectName("towers/7/2026-11-04T01:00:00.000Z-highlighted.png"),
        )

        // then
        assertContentEquals(png, result)
    }

    @Test
    fun `객체를 저장하면 넘긴 이름과 형식과 내용 그대로 버킷에 넣음`() {
        // given
        val png = byteArrayOf(1, 2, 3)

        // when
        ociObjectStorage.putObject(
            ScreenshotObjectName("towers/7/2026-11-04T01:00:00.000Z-highlighted.png"),
            png,
            "image/png",
        )

        // then
        val putObjectRequest = argumentCaptor<PutObjectRequest>()
        verify(objectStorageClient).putObject(putObjectRequest.capture())
        assertEquals("towers/7/2026-11-04T01:00:00.000Z-highlighted.png", putObjectRequest.firstValue.objectName)
        assertEquals("image/png", putObjectRequest.firstValue.contentType)
        assertContentEquals(png, putObjectRequest.firstValue.putObjectBody.readAllBytes())
    }

    @Test
    fun `이미 없는 객체를 지우면 지운 것으로 보고 넘어감`() {
        // given
        whenever(objectStorageClient.deleteObject(any()))
            .thenThrow(BmcException(404, "ObjectNotFound", "없음", "request-id"))

        // when, then
        assertDoesNotThrow {
            ociObjectStorage.deleteObject(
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
            ociObjectStorage.deleteObject(TextObjectName("towers/7/2026-11-04T01:00:00.000Z.txt"))
        }

        // then
        assertSame(storageFailure, exception)
    }
}
