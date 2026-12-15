package kr.byeongmin.watchtower.domain.tower.entity

import jakarta.persistence.DiscriminatorColumn
import jakarta.persistence.Entity
import jakarta.persistence.FetchType
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Inheritance
import jakarta.persistence.InheritanceType
import jakarta.persistence.ManyToOne
import jakarta.persistence.SequenceGenerator
import kr.byeongmin.watchtower.domain.tower.vo.DetectionContent
import kr.byeongmin.watchtower.domain.tower.vo.HighlightableAreas
import kr.byeongmin.watchtower.global.entity.Base
import java.awt.Rectangle

@Entity
@Inheritance(strategy = InheritanceType.JOINED)
@DiscriminatorColumn
abstract class DetectionCondition(
    @ManyToOne(fetch = FetchType.LAZY)
    protected val tower: Tower,
) : Base() {
    @Id
    @GeneratedValue(
        strategy = GenerationType.SEQUENCE,
        generator = "tower_condition_seq",
    )
    @SequenceGenerator(
        name = "tower_condition_seq",
        sequenceName = "tower_condition_id_seq",
        allocationSize = 30,
    )
    override val id: Long? = null

    abstract fun isConditionSatisfied(previous: DetectionContent, current: DetectionContent): Boolean

    abstract fun findAppearedAreas(
        previous: DetectionContent,
        current: DetectionContent,
        currentAreas: HighlightableAreas,
    ): List<Rectangle>

    abstract fun findDisappearedAreas(
        previous: DetectionContent,
        current: DetectionContent,
        previousAreas: HighlightableAreas,
    ): List<Rectangle>
}
