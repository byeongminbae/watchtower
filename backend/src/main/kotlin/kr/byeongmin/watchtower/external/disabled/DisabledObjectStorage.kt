package kr.byeongmin.watchtower.external.disabled

import kr.byeongmin.watchtower.external.oci.OciObjectStorage
import kr.byeongmin.watchtower.global.port.storage.ObjectName
import kr.byeongmin.watchtower.global.port.storage.ObjectStorage
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.stereotype.Component

@Component
@ConditionalOnProperty(name = [OciObjectStorage.ENABLED_PROPERTY], havingValue = "false")
class DisabledObjectStorage : ObjectStorage {
    override fun getObject(objectName: ObjectName): ByteArray {
        error(DISABLED_MESSAGE)
    }

    override fun putObject(objectName: ObjectName, content: ByteArray, contentType: String) {
        error(DISABLED_MESSAGE)
    }

    override fun deleteObject(objectName: ObjectName) {
        error(DISABLED_MESSAGE)
    }

    companion object {
        const val DISABLED_MESSAGE = "스냅샷 저장소를 끈 환경임"
    }
}
