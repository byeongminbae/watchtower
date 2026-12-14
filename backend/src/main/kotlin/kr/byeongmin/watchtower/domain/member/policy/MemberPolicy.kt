package kr.byeongmin.watchtower.domain.member.policy

import java.time.Duration
import java.time.Period

object MemberPolicy {
    val INACTIVITY_PERIOD: Period = Period.ofYears(1)
    val REJOIN_RESTRICTION_PERIOD: Duration = Duration.ofHours(24)
}
