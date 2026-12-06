package kr.byeongmin.watchtower.domain.tower.vo

import kr.byeongmin.watchtower.domain.tower.policy.TowerPolicy
import org.springframework.http.HttpStatus
import org.springframework.web.server.ResponseStatusException

@JvmInline
value class CssSelector(val value: String) {
    init {
        if (value.isBlank() || value.length > TowerPolicy.MAX_DETECTION_AREA_SELECTOR_LENGTH) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, "감시 영역을 다시 선택해 주세요.")
        }
    }
}
