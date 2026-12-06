package kr.byeongmin.watchtower.domain.member.entity

import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.FetchType
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.ManyToOne
import jakarta.persistence.OneToMany
import jakarta.persistence.SequenceGenerator
import kr.byeongmin.watchtower.domain.auth.entity.SocialAccount
import kr.byeongmin.watchtower.domain.member.enums.MemberRole
import kr.byeongmin.watchtower.domain.subscription.entity.Plan
import kr.byeongmin.watchtower.global.entity.Base
import kr.byeongmin.watchtower.global.utils.isNotNull
import org.springframework.security.authentication.DisabledException
import org.springframework.security.authentication.LockedException
import java.time.LocalDateTime

/**
 * @property [lastSignInAt] 가입하거나 로그인할 때 갱신됨
 */
@Entity
class Member private constructor(
    var nickname: String,
    var profileImageUrl: String,
    @Enumerated(EnumType.STRING)
    var role: MemberRole,
    var lastSignInAt: LocalDateTime,
    plan: Plan,
) : Base() {
    @Id
    @GeneratedValue(
        strategy = GenerationType.SEQUENCE,
        generator = "member_seq",
    )
    @SequenceGenerator(
        name = "member_seq",
        sequenceName = "member_id_seq",
        allocationSize = 30,
    )
    override val id: Long? = null

    var bannedAt: LocalDateTime? = null
        protected set

    var banReason: String? = null
        protected set

    @ManyToOne(fetch = FetchType.LAZY)
    var plan: Plan = plan
        protected set

    @OneToMany(mappedBy = "member", fetch = FetchType.LAZY)
    val socialAccounts: MutableSet<SocialAccount> = mutableSetOf()

    override fun delete() {
        super.delete()
        socialAccounts.forEach {
            if (!it.isDeleted()) {
                it.delete()
            }
        }
    }

    internal fun addSocialAccount(socialAccount: SocialAccount) {
        socialAccounts.add(socialAccount)
    }

    fun ensureSignInAllowed() {
        if (isDeleted()) {
            throw DisabledException("이미 탈퇴한 계정이에요.")
        }
        if (bannedAt.isNotNull()) {
            throw LockedException("정지된 계정이에요.")
        }
    }

    fun isTowerAddable(currentTowerQuantity: Long): Boolean {
        return currentTowerQuantity < plan.maxTowerQuantity
    }

    fun ban(now: LocalDateTime, banReason: String) {
        bannedAt = now
        this.banReason = banReason
    }

    fun unban() {
        bannedAt = null
        banReason = null
    }

    companion object {
        fun of(nickname: String, profileImageUrl: String, lastSignInAt: LocalDateTime, plan: Plan): Member {
            return Member(
                nickname = nickname,
                profileImageUrl = profileImageUrl,
                role = MemberRole.NORMAL,
                lastSignInAt = lastSignInAt,
                plan = plan,
            )
        }
    }
}
