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
    val currentHighlightedScreenshotObjectName: ScreenshotObjectName?,
    val previousHighlightedScreenshotObjectName: ScreenshotObjectName?,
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
        return listOfNotNull(previousHighlightedScreenshotObjectName, currentHighlightedScreenshotObjectName)
    }

    companion object {
        fun of(
            recipient: Member,
            content: String,
            currentHighlightedScreenshotObjectName: ScreenshotObjectName? = null,
            previousHighlightedScreenshotObjectName: ScreenshotObjectName? = null,
        ): Notification {
            return Notification(
                recipient = recipient,
                content = content,
                currentHighlightedScreenshotObjectName = currentHighlightedScreenshotObjectName,
                previousHighlightedScreenshotObjectName = previousHighlightedScreenshotObjectName,
            )
        }
    }
}
