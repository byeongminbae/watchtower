package kr.byeongmin.watchtower.domain.tower.client

import kr.byeongmin.watchtower.domain.tower.vo.HighlightableAreas
import kr.byeongmin.watchtower.domain.tower.vo.HighlightableAreasObjectName
import kr.byeongmin.watchtower.domain.tower.vo.ObjectName
import kr.byeongmin.watchtower.domain.tower.vo.Screenshot
import kr.byeongmin.watchtower.domain.tower.vo.ScreenshotObjectName
import kr.byeongmin.watchtower.domain.tower.vo.TextObjectName

interface SnapshotStorageClient {
    fun getText(objectName: TextObjectName): String

    fun getScreenshot(objectName: ScreenshotObjectName): Screenshot

    fun getScreenshotBytes(objectName: ScreenshotObjectName): ByteArray

    fun getHighlightableAreas(objectName: HighlightableAreasObjectName): HighlightableAreas

    fun saveScreenshot(objectName: ScreenshotObjectName, screenshot: Screenshot)

    fun deleteObject(objectName: ObjectName)

    companion object {
        /** Spring Cloud OCI 가 스토리지 자동 설정을 켜고 끄는 설정. 기본값은 true */
        const val ENABLED_PROPERTY = "spring.cloud.oci.storage.enabled"
    }
}
