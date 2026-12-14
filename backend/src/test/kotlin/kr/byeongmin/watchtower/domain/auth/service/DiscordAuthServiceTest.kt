package kr.byeongmin.watchtower.domain.auth.service

import kr.byeongmin.watchtower.domain.auth.accessor.DiscordAccountAccessor
import kr.byeongmin.watchtower.domain.auth.entity.DiscordAccount
import kr.byeongmin.watchtower.domain.member.accessor.MemberAccessor
import kr.byeongmin.watchtower.domain.member.entity.Member
import kr.byeongmin.watchtower.domain.member.enums.MemberRole
import kr.byeongmin.watchtower.domain.subscription.accessor.PlanAccessor
import kr.byeongmin.watchtower.domain.subscription.entity.Plan
import kr.byeongmin.watchtower.domain.subscription.enums.PlanType
import kr.byeongmin.watchtower.global.config.TimeProvider
import kr.byeongmin.watchtower.global.port.account.AccountProvider
import kr.byeongmin.watchtower.global.port.account.ProviderAccount
import kr.byeongmin.watchtower.global.security.LoginErrorCode
import kr.byeongmin.watchtower.global.security.MemberPrinciple
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.capture
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.doThrow
import org.mockito.kotlin.inOrder
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.whenever
import org.springframework.security.authentication.InternalAuthenticationServiceException
import org.springframework.security.authentication.LockedException
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.oauth2.client.registration.ClientRegistration
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest
import org.springframework.security.oauth2.core.AuthorizationGrantType
import org.springframework.security.oauth2.core.OAuth2AccessToken
import org.springframework.security.oauth2.core.OAuth2AuthenticationException
import java.time.Instant
import java.time.LocalDateTime
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertSame

class DiscordAuthServiceTest {
    private val memberAccessor = mock<MemberAccessor>()
    private val discordAccountAccessor = mock<DiscordAccountAccessor>()
    private val planAccessor = mock<PlanAccessor>()
    private val now = LocalDateTime.of(2026, 10, 20, 12, 0)
    private val timeProvider = mock<TimeProvider> {
        on { now() } doReturn now
    }
    private val accountProvider = mock<AccountProvider>()
    private val freePlan = mock<Plan> {
        on { type } doReturn PlanType.FREE
    }
    private val discordAuthService = DiscordAuthService(
        accountProvider = accountProvider,
        memberAccessor = memberAccessor,
        discordAccountAccessor = discordAccountAccessor,
        planAccessor = planAccessor,
        timeProvider = timeProvider,
    )

    private val accessToken = "Discord-가-발급한-회원-액세스-토큰"
    private val userRequest = OAuth2UserRequest(
        ClientRegistration.withRegistrationId("discord")
            .clientId("discord-application-id")
            .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
            .redirectUri("https://watchtower.test/bff/oauth2/callback/discord")
            .authorizationUri("https://discord.com/oauth2/authorize")
            .tokenUri("https://discord.com/api/v10/oauth2/token")
            .build(),
        OAuth2AccessToken(
            OAuth2AccessToken.TokenType.BEARER,
            accessToken,
            Instant.now(),
            Instant.now().plusSeconds(60),
        ),
    )
    private val providerAccount = ProviderAccount(
        id = "80351110224678912",
        displayName = "넬리",
        avatarUrl = "https://cdn.discordapp.com/embed/avatars/5.png",
    )
    private val member = mock<Member> {
        on { id } doReturn 31L
        on { role } doReturn MemberRole.NORMAL
    }
    private val discordAccount = DiscordAccount.of(member = member, providerId = providerAccount.id)

    @BeforeEach
    fun setUpProviderAccount() {
        whenever(accountProvider.fetchAccount(accessToken)).thenReturn(providerAccount)
        whenever(discordAccountAccessor.isMemberJoinable(providerAccount.id)).thenReturn(true)
    }

    @AfterEach
    fun clearSecurityContext() {
        SecurityContextHolder.clearContext()
    }

    @Nested
    inner class SignInWithDiscordTest {
        @Test
        fun `이미 가입한 Discord 회원은 로그인 시각을 저장하고 회원 정보를 반환함`() {
            // given
            whenever(discordAccountAccessor.findDiscordAccount(providerAccount.id)).thenReturn(discordAccount)

            // when
            val result = assertIs<MemberPrinciple>(discordAuthService.loadUser(userRequest))

            // then
            assertEquals(31L, result.memberId)
            assertEquals(MemberRole.NORMAL.name, result.role)
            inOrder(member) {
                verify(member).ensureSignInAllowed()
                verify(member).lastSignInAt = now
            }
            verify(memberAccessor, never()).save(any<Member>())
            verify(accountProvider, never()).allowDirectMessages(any(), any())
        }

        @Test
        fun `처음 로그인하는 Discord 회원은 무료 플랜으로 가입하고 서버에 참여시킨 뒤 Discord 계정을 연결함`() {
            // given
            whenever(discordAccountAccessor.findDiscordAccount(providerAccount.id)).thenReturn(null)
            whenever(planAccessor.findPlan(PlanType.FREE)).thenReturn(freePlan)
            whenever(memberAccessor.save(any<Member>())).thenReturn(member)

            // when
            val result = assertIs<MemberPrinciple>(discordAuthService.loadUser(userRequest))

            // then
            assertEquals(31L, result.memberId)
            assertEquals(MemberRole.NORMAL.name, result.role)
            val savedMember = argumentCaptor<Member>()
            verify(memberAccessor).save(savedMember.capture())
            assertEquals(providerAccount.displayName, savedMember.firstValue.nickname)
            assertEquals(providerAccount.avatarUrl, savedMember.firstValue.profileImageUrl)
            assertEquals(now, savedMember.firstValue.lastSignInAt)
            assertEquals(PlanType.FREE, savedMember.firstValue.plan.type)
            val savedDiscordAccount = argumentCaptor<DiscordAccount>()
            inOrder(accountProvider, discordAccountAccessor) {
                verify(accountProvider).allowDirectMessages(providerAccount.id, accessToken)
                verify(discordAccountAccessor).save(savedDiscordAccount.capture())
            }
            assertEquals(member, savedDiscordAccount.firstValue.member)
            assertEquals(providerAccount.id, savedDiscordAccount.firstValue.providerId)
            verify(member).ensureSignInAllowed()
            verify(member).lastSignInAt = now
        }

        @Test
        fun `로그인할 수 없는 회원은 로그인 시각을 갱신하지 않고 거부함`() {
            // given
            whenever(discordAccountAccessor.findDiscordAccount(providerAccount.id)).thenReturn(discordAccount)
            val rejection = LockedException("정지된 계정")
            doThrow(rejection).whenever(member).ensureSignInAllowed()

            // when
            val exception = assertFailsWith<LockedException> {
                discordAuthService.loadUser(userRequest)
            }

            // then
            assertSame(rejection, exception)
            verify(member, never()).lastSignInAt = any()
        }

        @Test
        fun `탈퇴하고 재가입 제한 기간이 지나지 않은 Discord 계정은 다시 가입할 수 없음`() {
            // given
            whenever(discordAccountAccessor.findDiscordAccount(providerAccount.id)).thenReturn(null)
            whenever(discordAccountAccessor.isMemberJoinable(providerAccount.id)).thenReturn(false)

            // when
            val exception = assertFailsWith<OAuth2AuthenticationException> {
                discordAuthService.loadUser(userRequest)
            }

            // then
            assertEquals(LoginErrorCode.REJOIN_RESTRICTED.toString(), exception.error.errorCode)
            verifyNoInteractions(memberAccessor)
            verify(accountProvider, never()).allowDirectMessages(any(), any())
            verify(discordAccountAccessor, never()).save(any())
        }

        @Test
        fun `무료 플랜이 준비되지 않으면 신규 회원이 가입할 수 없음`() {
            // given
            whenever(discordAccountAccessor.findDiscordAccount(providerAccount.id)).thenReturn(null)
            whenever(planAccessor.findPlan(PlanType.FREE)).thenReturn(null)

            // when
            val exception = assertFailsWith<InternalAuthenticationServiceException> {
                discordAuthService.loadUser(userRequest)
            }

            // then
            assertIs<IllegalStateException>(exception.cause)
            verifyNoInteractions(memberAccessor)
            verify(accountProvider, never()).allowDirectMessages(any(), any())
            verify(discordAccountAccessor, never()).save(any())
        }
    }

    @Nested
    inner class LinkDiscordTest {
        private val memberPrinciple = MemberPrinciple(31L, MemberRole.NORMAL.name)

        @BeforeEach
        fun signIn() {
            SecurityContextHolder.getContext().authentication = memberPrinciple.to()
        }

        @Test
        fun `로그인한 회원이 연결되지 않은 Discord 계정으로 인증하면 서버에 참여시키고 계정을 연결함`() {
            // given
            whenever(discordAccountAccessor.findDiscordAccount(providerAccount.id)).thenReturn(null)
            whenever(discordAccountAccessor.findDiscordAccountOfMember(memberPrinciple.memberId)).thenReturn(null)
            whenever(memberAccessor.getMember(memberPrinciple.memberId)).thenReturn(member)

            // when
            val result = discordAuthService.loadUser(userRequest)

            // then
            assertSame(memberPrinciple, result)
            val savedDiscordAccount = argumentCaptor<DiscordAccount>()
            inOrder(accountProvider, discordAccountAccessor) {
                verify(accountProvider).allowDirectMessages(providerAccount.id, accessToken)
                verify(discordAccountAccessor).save(savedDiscordAccount.capture())
            }
            assertEquals(member, savedDiscordAccount.firstValue.member)
            assertEquals(providerAccount.id, savedDiscordAccount.firstValue.providerId)
            verify(memberAccessor, never()).save(any<Member>())
        }

        @Test
        fun `다른 회원에 연결된 Discord 계정은 연결할 수 없음`() {
            // given
            val otherMember = mock<Member> {
                on { id } doReturn 99L
            }
            val otherMemberDiscordAccount = DiscordAccount.of(otherMember, providerAccount.id)
            whenever(discordAccountAccessor.findDiscordAccount(providerAccount.id))
                .thenReturn(otherMemberDiscordAccount)

            // when
            val exception = assertFailsWith<OAuth2AuthenticationException> {
                discordAuthService.loadUser(userRequest)
            }

            // then
            assertEquals(LoginErrorCode.LINKED_TO_OTHER_MEMBER.toString(), exception.error.errorCode)
            verify(discordAccountAccessor, never()).save(any())
        }

        @Test
        fun `Discord 계정이 이미 연결된 회원은 같은 계정이어도 Discord 계정을 다시 연결할 수 없음`() {
            // given
            whenever(discordAccountAccessor.findDiscordAccountOfMember(memberPrinciple.memberId))
                .thenReturn(discordAccount)

            // when
            val exception = assertFailsWith<OAuth2AuthenticationException> {
                discordAuthService.loadUser(userRequest)
            }

            // then
            assertEquals(LoginErrorCode.PROVIDER_ALREADY_LINKED.toString(), exception.error.errorCode)
            verify(accountProvider, never()).allowDirectMessages(any(), any())
            verify(discordAccountAccessor, never()).save(any())
        }
    }
}
