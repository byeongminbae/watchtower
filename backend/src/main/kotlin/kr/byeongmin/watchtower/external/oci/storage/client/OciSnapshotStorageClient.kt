package kr.byeongmin.watchtower.external.oci.storage.client

import com.oracle.bmc.model.BmcException
import com.oracle.bmc.objectstorage.ObjectStorageClient
import com.oracle.bmc.objectstorage.requests.DeleteObjectRequest
import com.oracle.bmc.objectstorage.requests.GetObjectRequest
import com.oracle.bmc.objectstorage.requests.PutObjectRequest
import kr.byeongmin.watchtower.domain.tower.client.SnapshotStorageClient
import kr.byeongmin.watchtower.domain.tower.vo.HighlightableAreas
import kr.byeongmin.watchtower.domain.tower.vo.HighlightableAreasObjectName
import kr.byeongmin.watchtower.domain.tower.vo.ObjectName
import kr.byeongmin.watchtower.domain.tower.vo.Screenshot
import kr.byeongmin.watchtower.domain.tower.vo.ScreenshotObjectName
import kr.byeongmin.watchtower.domain.tower.vo.TextObjectName
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.stereotype.Component
import tools.jackson.databind.ObjectMapper
import tools.jackson.module.kotlin.readValue

/**
 * 크롤러가 스냅샷을 저장하는 OCI Object Storage 버킷. 버킷은 실행 프로파일(local, dev, prod)마다 다름
 *
 * Spring Cloud OCI 의 스토리지 기능 설정([SnapshotStorageClient.ENABLED_PROPERTY])을 끈 환경(OCI 자격 증명이 없는 CI 등)에서는 만들지 않음
 */
@Component
@ConditionalOnProperty(name = [SnapshotStorageClient.ENABLED_PROPERTY], havingValue = "true", matchIfMissing = true)
class OciSnapshotStorageClient(
    private val objectStorageClient: ObjectStorageClient,
    private val objectMapper: ObjectMapper,
    @Value("\${watchtower.snapshot-storage.namespace}") private val namespaceName: String,
    @Value("\${watchtower.snapshot-storage.bucket-name}") private val bucketName: String,
) : SnapshotStorageClient {
    override fun getText(objectName: TextObjectName): String {
        return getObjectBytes(objectName).toString(Charsets.UTF_8)
    }

    override fun getScreenshot(objectName: ScreenshotObjectName): Screenshot {
        return Screenshot.from(objectName, getObjectBytes(objectName))
    }

    override fun getScreenshotBytes(objectName: ScreenshotObjectName): ByteArray {
        return getObjectBytes(objectName)
    }

    override fun getHighlightableAreas(objectName: HighlightableAreasObjectName): HighlightableAreas {
        return objectMapper.readValue<HighlightableAreas>(getObjectBytes(objectName))
    }

    override fun saveScreenshot(objectName: ScreenshotObjectName, screenshot: Screenshot) {
        val png = screenshot.toPng()
        val putObjectRequest = PutObjectRequest.builder()
            .namespaceName(namespaceName)
            .bucketName(bucketName)
            .objectName(objectName.value)
            .contentType(MediaType.IMAGE_PNG_VALUE)
            .contentLength(png.size.toLong())
            .putObjectBody(png.inputStream())
            .build()

        objectStorageClient.putObject(putObjectRequest)
    }

    /** 앞선 정리가 객체만 지우고 실패했을 때 다시 지울 수 있도록 이미 없는 객체는 지운 것으로 봄 */
    override fun deleteObject(objectName: ObjectName) {
        val deleteObjectRequest = DeleteObjectRequest.builder()
            .namespaceName(namespaceName)
            .bucketName(bucketName)
            .objectName(objectName.value)
            .build()

        try {
            objectStorageClient.deleteObject(deleteObjectRequest)
        } catch (exception: BmcException) {
            if (!isObjectNotFound(exception)) {
                throw exception
            }
        }
    }

    private fun getObjectBytes(objectName: ObjectName): ByteArray {
        val getObjectRequest = GetObjectRequest.builder()
            .namespaceName(namespaceName)
            .bucketName(bucketName)
            .objectName(objectName.value)
            .build()

        return objectStorageClient.getObject(getObjectRequest).inputStream.use { it.readAllBytes() }
    }

    private fun isObjectNotFound(exception: BmcException): Boolean {
        return exception.statusCode == HttpStatus.NOT_FOUND.value()
    }
}
