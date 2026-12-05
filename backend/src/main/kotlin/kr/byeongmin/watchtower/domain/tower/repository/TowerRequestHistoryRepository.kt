package kr.byeongmin.watchtower.domain.tower.repository

import kr.byeongmin.watchtower.domain.tower.entity.TowerRequestHistory
import kr.byeongmin.watchtower.global.repository.HistoryBaseRepository
import java.time.LocalDateTime

interface TowerRequestHistoryRepository : HistoryBaseRepository<TowerRequestHistory, Long> {
    fun existsByTowerIdAndCrawlingStartedAt(towerId: Long, crawlingStartedAt: LocalDateTime): Boolean
}
