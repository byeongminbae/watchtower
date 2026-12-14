package kr.byeongmin.watchtower.global.security

enum class LoginErrorCode {
    PROVIDER_ALREADY_LINKED,
    LINKED_TO_OTHER_MEMBER,
    BANNED_ACCOUNT,
    ALREADY_DELETED_ACCOUNT,
    REJOIN_RESTRICTED,
}
