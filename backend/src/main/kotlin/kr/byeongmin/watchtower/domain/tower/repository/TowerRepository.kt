package kr.byeongmin.watchtower.domain.tower.repository

import jakarta.persistence.LockModeType
import kr.byeongmin.watchtower.domain.tower.entity.Tower
import kr.byeongmin.watchtower.domain.tower.enums.TowerStatus
import kr.byeongmin.watchtower.global.repository.BaseRepository
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.Lock
import java.time.LocalDateTime

interface TowerRepository : BaseRepository<Tower, Long> {
    fun findByIdAndCreatedByIdAndDeletedAtIsNull(id: Long, memberId: Long): Tower?

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    fun findTowerForUpdateByIdAndCreatedByIdAndDeletedAtIsNull(id: Long, memberId: Long): Tower?

    fun countByCreatedByIdAndDeletedAtIsNull(memberId: Long): Long

    fun countByCreatedByIdAndCreatedAtAfter(memberId: Long, createdAfter: LocalDateTime): Long

    fun countByStatusAndDeletedAtIsNull(status: TowerStatus): Long

    fun findByNameStartingWith(name: String, pageable: Pageable): Page<Tower>
}
