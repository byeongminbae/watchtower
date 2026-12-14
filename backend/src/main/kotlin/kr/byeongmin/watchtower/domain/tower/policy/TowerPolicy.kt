package kr.byeongmin.watchtower.domain.tower.policy

import java.time.Duration
import java.time.Period

object TowerPolicy {
    val SNAPSHOT_RETENTION_PERIOD: Period = Period.ofWeeks(1)
    val JOB_TIMEOUT: Duration = Duration.ofMinutes(10)
    val CREATION_LIMIT_PERIOD: Duration = Duration.ofHours(1)
    val CRAWL_RETRY_INTERVAL: Duration = Duration.ofMinutes(1)
    const val MAX_CREATION_QUANTITY_PER_PERIOD = 10L
    const val EXPIRED_SNAPSHOT_BATCH_SIZE = 500L
    const val MIN_FETCH_INTERVAL_MINUTES = 5L
    const val MAX_FETCH_INTERVAL_HOURS = 24L
    const val FETCH_INTERVAL_STEP_SECONDS = 300L
    const val MAX_DETECTION_AREA_SELECTOR_LENGTH = 500
    const val MAX_NAME_LENGTH = 60
}
