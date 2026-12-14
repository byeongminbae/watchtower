package kr.byeongmin.watchtower.domain.auth.service

import kr.byeongmin.watchtower.domain.auth.accessor.DiscordAccountAccessor
import kr.byeongmin.watchtower.domain.auth.entity.DiscordAccount
import kr.byeongmin.watchtower.domain.member.accessor.MemberAccessor
import kr.byeongmin.watchtower.domain.member.entity.Member
import kr.byeongmin.watchtower.domain.subscription.accessor.PlanAccessor
import kr.byeongmin.watchtower.domain.subscription.enums.PlanType
import kr.byeongmin.watchtower.global.config.TimeProvider
import kr.byeongmin.watchtower.global.entity.persistedId
import kr.byeongmin.watchtower.global.port.account.AccountProvider
import kr.byeongmin.watchtower.global.port.account.ProviderAccount
import kr.byeongmin.watchtower.global.security.LoginErrorCode
import kr.byeongmin.watchtower.global.security.MemberPrinciple
import kr.byeongmin.watchtower.global.utils.isNotNull
import org.springframework.security.authentication.InternalAuthenticationServiceException
import org.springframework.security.core.AuthenticationException
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest
import org.springframework.security.oauth2.client.userinfo.OAuth2UserService
import org.springframework.security.oauth2.core.OAuth2AuthenticationException
import org.springframework.security.oauth2.core.OAuth2Error
import org.springframework.security.oauth2.core.user.OAuth2User
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
class DiscordAuthService(
    private val accountProvider: AccountProvider,
    private val memberAccessor: MemberAccessor,
    private val discordAccountAccessor: DiscordAccountAccessor,
    private val planAccessor: PlanAccessor,
    private val timeProvider: TimeProvider,
) : OAuth2UserService<OAuth2UserRequest, OAuth2User> {
    @Transactional
    override fun loadUser(userRequest: OAuth2UserRequest): OAuth2User {
        val accessToken = userRequest.accessToken.tokenValue
        try {
            val providerAccount = accountProvider.fetchAccount(accessToken)
            val signedInMember = SecurityContextHolder.getContext().authentication?.principal as? MemberPrinciple
            if (signedInMember.isNotNull()) {
                throwIfMemberHasDiscordAccount(signedInMember.memberId)
                throwIfLinkedToOtherMember(providerAccount.id)
                saveDiscordAccount(memberAccessor.getMember(signedInMember.memberId), providerAccount.id, accessToken)
                return signedInMember
            }

            val member = discordAccountAccessor.findDiscordAccount(providerAccount.id)?.member
                ?: signUpWithDiscord(providerAccount).also { saveDiscordAccount(it, providerAccount.id, accessToken) }
            return signIn(member)
        } catch (exception: AuthenticationException) {
            throw exception
        } catch (exception: Exception) {
            throw InternalAuthenticationServiceException("Discord 로그인 처리 실패", exception)
        }
    }

    private fun signIn(member: Member): MemberPrinciple {
        member.ensureSignInAllowed()

        member.lastSignInAt = timeProvider.now()
        return MemberPrinciple(member.persistedId, member.role.name)
    }

    private fun throwIfMemberHasDiscordAccount(memberId: Long) {
        if (discordAccountAccessor.findDiscordAccountOfMember(memberId).isNotNull()) {
            throw OAuth2AuthenticationException(OAuth2Error(LoginErrorCode.PROVIDER_ALREADY_LINKED.toString()))
        }
    }

    private fun throwIfLinkedToOtherMember(discordUserId: String) {
        if (discordAccountAccessor.findDiscordAccount(discordUserId).isNotNull()) {
            throw OAuth2AuthenticationException(OAuth2Error(LoginErrorCode.LINKED_TO_OTHER_MEMBER.toString()))
        }
    }

    private fun signUpWithDiscord(providerAccount: ProviderAccount): Member {
        if (!discordAccountAccessor.isMemberJoinable(providerAccount.id)) {
            throw OAuth2AuthenticationException(OAuth2Error(LoginErrorCode.REJOIN_RESTRICTED.toString()))
        }

        val freePlan = planAccessor.findPlan(PlanType.FREE)
            ?: error("DB 에 무료 플랜이 존재하지 않음")

        return memberAccessor.save(
            Member.of(
                nickname = providerAccount.displayName,
                profileImageUrl = providerAccount.avatarUrl,
                lastSignInAt = timeProvider.now(),
                plan = freePlan,
            ),
        )
    }

    private fun saveDiscordAccount(member: Member, discordUserId: String, accessToken: String) {
        accountProvider.allowDirectMessages(discordUserId, accessToken)
        discordAccountAccessor.save(DiscordAccount.of(member = member, providerId = discordUserId))
    }
}
