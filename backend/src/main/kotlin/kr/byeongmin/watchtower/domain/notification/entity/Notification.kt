package kr.byeongmin.watchtower.domain.notification.entity

import jakarta.persistence.Entity
import jakarta.persistence.FetchType
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.ManyToOne
import jakarta.persistence.SequenceGenerator
import kr.byeongmin.watchtower.domain.member.entity.Member
import kr.byeongmin.watchtower.domain.tower.vo.ScreenshotObjectName
import kr.byeongmin.watchtower.global.entity.Base

@Entity
class Notification private constructor(
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    val recipient: Member,
    val content: String,
    val screenshotObjectName: ScreenshotObjectName?,
    val disappearedScreenshotObjectName: ScreenshotObjectName?,
) : Base() {
    @Id
    @GeneratedValue(
        strategy = GenerationType.SEQUENCE,
        generator = "notification_seq",
    )
    @SequenceGenerator(
        name = "notification_seq",
        sequenceName = "notification_id_seq",
        allocationSize = 30,
    )
    override val id: Long? = null

    fun getAllScreenshotObjectNames(): List<ScreenshotObjectName> {
        return listOfNotNull(disappearedScreenshotObjectName, screenshotObjectName)
    }

    companion object {
        fun of(
            recipient: Member,
            content: String,
            screenshotObjectName: ScreenshotObjectName? = null,
            disappearedScreenshotObjectName: ScreenshotObjectName? = null,
        ): Notification {
            return Notification(
                recipient = recipient,
                content = content,
                screenshotObjectName = screenshotObjectName,
                disappearedScreenshotObjectName = disappearedScreenshotObjectName,
            )
        }
    }
}
