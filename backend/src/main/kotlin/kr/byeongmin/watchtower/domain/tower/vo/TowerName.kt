package kr.byeongmin.watchtower.domain.tower.vo

import kr.byeongmin.watchtower.domain.tower.policy.TowerPolicy
import org.springframework.http.HttpStatus
import org.springframework.web.server.ResponseStatusException

@JvmInline
value class TowerName(val value: String) {
    init {
        if (value.isBlank() || value.length > TowerPolicy.MAX_NAME_LENGTH) {
            throw ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "타워 이름은 ${TowerPolicy.MAX_NAME_LENGTH}자까지 입력할 수 있어요.",
            )
        }
    }
}
