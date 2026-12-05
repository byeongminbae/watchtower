package kr.byeongmin.watchtower.domain.notification.exception

import org.springframework.http.HttpStatus
import org.springframework.web.server.ResponseStatusException

class RecipientUnreachableException(
    cause: Throwable,
) : ResponseStatusException(
    HttpStatus.CONFLICT,
    "Discord 개인정보 설정에서 서버 멤버의 다이렉트 메시지를 허용해야 알림을 받을 수 있어요.",
    cause,
)
