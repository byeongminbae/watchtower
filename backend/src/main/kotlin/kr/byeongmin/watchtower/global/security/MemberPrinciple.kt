package kr.byeongmin.watchtower.global.security

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.oauth2.core.user.DefaultOAuth2User

/** 로그인 세션에 직렬화되어 저장되므로 클래스 이름, 패키지, serialVersionUID 를 바꾸면 배포 때 모든 회원이 로그아웃됨 */
class MemberPrinciple(
    val memberId: Long,
    val role: String,
) : DefaultOAuth2User(
    listOf(SimpleGrantedAuthority("ROLE_$role")),
    mapOf(MEMBER_ID_ATTRIBUTE to memberId),
    MEMBER_ID_ATTRIBUTE,
) {
    fun to(): UsernamePasswordAuthenticationToken {
        return UsernamePasswordAuthenticationToken.authenticated(this, null, authorities)
    }

    companion object {
        private const val serialVersionUID = 1L
        private const val MEMBER_ID_ATTRIBUTE = "memberId"
    }
}
