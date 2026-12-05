package kr.byeongmin.watchtower.domain.tower.service

import kr.byeongmin.watchtower.domain.member.accessor.MemberAccessor
import kr.byeongmin.watchtower.domain.tower.accessor.TowerAccessor
import kr.byeongmin.watchtower.domain.tower.accessor.TowerRequestHistoryAccessor
import kr.byeongmin.watchtower.domain.tower.client.CrawlQueueClient
import kr.byeongmin.watchtower.domain.tower.dto.CrawlResultMessageDto
import kr.byeongmin.watchtower.domain.tower.entity.Tower
import kr.byeongmin.watchtower.domain.tower.entity.TowerRequestHistory
import kr.byeongmin.watchtower.global.config.TimeProvider
import kr.byeongmin.watchtower.global.utils.forceNotNull
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.stereotype.Service

@Service
@ConditionalOnProperty(name = [CrawlQueueClient.ENABLED_PROPERTY], havingValue = "true", matchIfMissing = true)
class CrawlResultService(
    private val towerAccessor: TowerAccessor,
    private val towerRequestHistoryAccessor: TowerRequestHistoryAccessor,
    private val memberAccessor: MemberAccessor,
    private val towerSnapshotService: TowerSnapshotService,
    private val timeProvider: TimeProvider,
) {
    fun applyCrawlResult(crawlResult: CrawlResultMessageDto) {
        if (towerRequestHistoryAccessor.isCrawlResultApplied(crawlResult.towerId, crawlResult.crawlingStartedAt)) {
            return
        }
        val tower = towerAccessor.findTower(crawlResult.towerId) ?: return
        if (crawlResult.isOutdated(tower.lastFetchedAt)) {
            crawlResult.pageContent?.let { towerSnapshotService.deletePageContentObjects(it) }
            return
        }

        val requestHistory = recordCrawlResult(tower, crawlResult)
        if (crawlResult.isCrawlingSucceed()) {
            towerSnapshotService.recordSnapshot(tower, requestHistory, crawlResult.pageContent.forceNotNull())
        }
    }

    private fun recordCrawlResult(tower: Tower, crawlResult: CrawlResultMessageDto): TowerRequestHistory {
        tower.recordCrawlResult(
            crawlingEndedAt = crawlResult.crawlingEndedAt,
            crawlerResultCode = crawlResult.crawlerResultCode,
            isCrawlingSucceed = crawlResult.isCrawlingSucceed(),
        )
        val requestHistory = TowerRequestHistory.of(
            tower = tower,
            requestedUrl = crawlResult.requestedUrl,
            finalUrl = crawlResult.finalUrl,
            jobStartedAt = crawlResult.jobStartedAt,
            jobEndedAt = timeProvider.now(),
            crawlingStartedAt = crawlResult.crawlingStartedAt,
            crawlingEndedAt = crawlResult.crawlingEndedAt,
            triggeredBy = crawlResult.triggeredByMemberId?.let { memberAccessor.findMember(it) },
            crawlerResultCode = crawlResult.crawlerResultCode,
            pageHttpStatusCode = crawlResult.pageHttpStatusCode,
        )
        towerRequestHistoryAccessor.save(requestHistory)
        return requestHistory
    }
}
