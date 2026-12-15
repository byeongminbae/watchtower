package kr.byeongmin.watchtower.domain.member.sender

import kr.byeongmin.watchtower.domain.auth.accessor.SocialAccountAccessor
import kr.byeongmin.watchtower.domain.auth.notifier.SocialAccountNotifier
import kr.byeongmin.watchtower.domain.member.entity.Member
import kr.byeongmin.watchtower.global.entity.persistedId
import org.springframework.stereotype.Component

@Component
class MemberNotificationSender(
    private val socialAccountAccessor: SocialAccountAccessor,
    private val socialAccountNotifier: SocialAccountNotifier,
) {
    fun sendTestNotification(member: Member) {
        val content = "### ${member.nickname} 님! 테스트 알림이 잘 도착했어요\n지켜보는 페이지에 변화가 생기면 이렇게 알려드릴게요."
        socialAccountAccessor.getSocialAccountsOfMember(member.persistedId)
            .forEach { it.sendNotification(socialAccountNotifier, content, screenshots = emptyList()) }
    }
}
