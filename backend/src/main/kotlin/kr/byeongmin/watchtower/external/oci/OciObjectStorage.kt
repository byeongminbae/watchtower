package kr.byeongmin.watchtower.external.oci

import com.oracle.bmc.model.BmcException
import com.oracle.bmc.objectstorage.ObjectStorageClient
import com.oracle.bmc.objectstorage.requests.DeleteObjectRequest
import com.oracle.bmc.objectstorage.requests.GetObjectRequest
import com.oracle.bmc.objectstorage.requests.PutObjectRequest
import kr.byeongmin.watchtower.global.port.storage.ObjectName
import kr.byeongmin.watchtower.global.port.storage.ObjectStorage
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Component

/**
 * 크롤러가 스냅샷을 저장하는 OCI Object Storage 버킷. 버킷은 실행 프로파일(local, dev, prod)마다 다름
 *
 * Spring Cloud OCI 의 스토리지 기능 설정([ENABLED_PROPERTY])을 끈 환경(OCI 자격 증명이 없는 CI 등)에서는 만들지 않음
 */
@Component
@ConditionalOnProperty(name = [OciObjectStorage.ENABLED_PROPERTY], havingValue = "true", matchIfMissing = true)
class OciObjectStorage(
    private val objectStorageClient: ObjectStorageClient,
    @Value("\${watchtower.snapshot-storage.namespace}") private val namespaceName: String,
    @Value("\${watchtower.snapshot-storage.bucket-name}") private val bucketName: String,
) : ObjectStorage {
    override fun getObject(objectName: ObjectName): ByteArray {
        val getObjectRequest = GetObjectRequest.builder()
            .namespaceName(namespaceName)
            .bucketName(bucketName)
            .objectName(objectName.value)
            .build()

        return objectStorageClient.getObject(getObjectRequest).inputStream.use { it.readAllBytes() }
    }

    override fun putObject(objectName: ObjectName, content: ByteArray, contentType: String) {
        val putObjectRequest = PutObjectRequest.builder()
            .namespaceName(namespaceName)
            .bucketName(bucketName)
            .objectName(objectName.value)
            .contentType(contentType)
            .contentLength(content.size.toLong())
            .putObjectBody(content.inputStream())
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

    private fun isObjectNotFound(exception: BmcException): Boolean {
        return exception.statusCode == HttpStatus.NOT_FOUND.value()
    }

    companion object {
        /** Spring Cloud OCI 가 스토리지 자동 설정을 켜고 끄는 설정. 기본값은 true */
        const val ENABLED_PROPERTY = "spring.cloud.oci.storage.enabled"
    }
}
