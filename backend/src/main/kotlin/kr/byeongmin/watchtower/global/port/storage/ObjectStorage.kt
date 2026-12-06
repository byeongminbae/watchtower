package kr.byeongmin.watchtower.global.port.storage

interface ObjectStorage {
    fun getObject(objectName: ObjectName): ByteArray

    fun putObject(objectName: ObjectName, content: ByteArray, contentType: String)

    fun deleteObject(objectName: ObjectName)
}
