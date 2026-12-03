package kr.byeongmin.watchtower.domain.member.service

import kr.byeongmin.watchtower.domain.auth.accessor.MemberSessionAccessor
import kr.byeongmin.watchtower.domain.member.accessor.MemberAccessor
import kr.byeongmin.watchtower.domain.member.dto.MemberResponseDto
import kr.byeongmin.watchtower.domain.member.dto.MemberUpdateRequestDto
import kr.byeongmin.watchtower.domain.member.sender.MemberNotificationSender
import kr.byeongmin.watchtower.domain.tower.accessor.TowerAccessor
import kr.byeongmin.watchtower.domain.tower.accessor.TowerSnapshotAccessor
import kr.byeongmin.watchtower.domain.tower.dto.TowerResponseDto
import kr.byeongmin.watchtower.global.config.TimeProvider
import kr.byeongmin.watchtower.global.entity.persistedId
import kr.byeongmin.watchtower.global.pagination.BaseSortField
import kr.byeongmin.watchtower.global.pagination.CursorPaginationRequestDto
import kr.byeongmin.watchtower.global.pagination.CursorPaginationResponseDto
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
class MemberService(
    private val memberAccessor: MemberAccessor,
    private val memberSessionAccessor: MemberSessionAccessor,
    private val towerAccessor: TowerAccessor,
    private val towerSnapshotAccessor: TowerSnapshotAccessor,
    private val memberNotificationSender: MemberNotificationSender,
    private val timeProvider: TimeProvider
) {
    fun getMember(memberId: Long): MemberResponseDto {
        val member = memberAccessor.getMember(memberId)
        val memberResponseDto = MemberResponseDto.from(member)
        return memberResponseDto
    }

    @Transactional(readOnly = true)
    fun getMemberTowers(
        memberId: Long,
        cursorPaginationRequestDto: CursorPaginationRequestDto,
        sortField: BaseSortField
    ): CursorPaginationResponseDto<TowerResponseDto> {
        val towers = towerAccessor.findOwnedTowers(
            memberId = memberId,
            cursorPaginationRequestDto = cursorPaginationRequestDto,
            sortField = sortField
        )

        val latestChangeAiSummaryByTowerId = towerSnapshotAccessor.findLatestChangeAiSummaries(
            towers.map { it.persistedId }
        ).associateBy { it.towerId }

        val cursorPaginationResponseDto = cursorPaginationRequestDto.to(towers, sortField) { tower ->
            TowerResponseDto.from(tower, latestChangeAiSummaryByTowerId[tower.id]?.aiSummary)
        }

        return cursorPaginationResponseDto
    }

    @Transactional
    fun updateMember(
        memberId: Long,
        memberUpdateRequestDto: MemberUpdateRequestDto
    ): MemberResponseDto {
        val member = memberAccessor.getMember(memberId)

        member.nickname = memberUpdateRequestDto.nickname
        member.profileImageUrl = memberUpdateRequestDto.profileImageUrl

        return MemberResponseDto.from(member)
    }

    @Transactional(readOnly = true)
    fun sendTestNotification(memberId: Long) {
        val member = memberAccessor.getMember(memberId)

        memberNotificationSender.sendTestNotification(member)
    }

    // TODO: 결제 넣으면 여기에 환불 로직도 넣어야됨
    @Transactional
    fun deleteMember(memberId: Long) {
        val member = memberAccessor.getMember(memberId)

        val deletedAt = timeProvider.now()
        towerAccessor.deleteAllOwnedTowers(memberId, deletedAt)

        member.delete()
        memberSessionAccessor.invalidateSessions(memberId)
    }
}
