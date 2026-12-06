package kr.byeongmin.watchtower.domain.admin.service

import kr.byeongmin.watchtower.domain.admin.dto.MemberRoleUpdateRequestDto
import kr.byeongmin.watchtower.domain.admin.dto.MemberStatusUpdateRequestDto
import kr.byeongmin.watchtower.domain.admin.dto.TowerStatusUpdateRequestDto
import kr.byeongmin.watchtower.domain.auth.accessor.MemberSessionAccessor
import kr.byeongmin.watchtower.domain.member.accessor.MemberAccessor
import kr.byeongmin.watchtower.domain.member.entity.Member
import kr.byeongmin.watchtower.domain.member.enums.MemberRole
import kr.byeongmin.watchtower.domain.tower.accessor.TowerAccessor
import kr.byeongmin.watchtower.domain.tower.accessor.TowerSnapshotAccessor
import kr.byeongmin.watchtower.domain.tower.dto.TowerCreateRequestDto
import kr.byeongmin.watchtower.domain.tower.enums.TowerStatus
import kr.byeongmin.watchtower.domain.tower.vo.LatestChangeAiSummary
import kr.byeongmin.watchtower.domain.tower.vo.TowerName
import kr.byeongmin.watchtower.domain.tower.vo.TowerUrl
import kr.byeongmin.watchtower.global.config.TimeProvider
import kr.byeongmin.watchtower.global.pagination.BaseSortField
import kr.byeongmin.watchtower.global.pagination.OffsetPaginationRequestDto
import org.junit.jupiter.api.Test
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.spy
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.whenever
import org.springframework.data.domain.PageImpl
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Sort
import org.springframework.http.HttpStatus
import org.springframework.web.server.ResponseStatusException
import java.time.Duration
import java.time.LocalDateTime
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AdminServiceTest {
    private val towerAccessor = mock<TowerAccessor>()
    private val towerSnapshotAccessor = mock<TowerSnapshotAccessor>()
    private val memberAccessor = mock<MemberAccessor>()
    private val memberSessionAccessor = mock<MemberSessionAccessor>()
    private val timeProvider = mock<TimeProvider>()

    private val adminService = AdminService(
        towerAccessor = towerAccessor,
        towerSnapshotAccessor = towerSnapshotAccessor,
        memberAccessor = memberAccessor,
        memberSessionAccessor = memberSessionAccessor,
        timeProvider = timeProvider,
    )

    private val memberId = 21L
    private val towerId = 7L
    private val now = LocalDateTime.of(2026, 10, 2, 12, 0)

    private val member = spy(
        Member.of(
            nickname = "회원",
            profileImageUrl = "https://example.com/profile.png",
            lastSignInAt = now,
            plan = mock(),
        ).apply {
            role = MemberRole.NORMAL
            unban()
        },
    ) {
        on { id } doReturn memberId
    }
    private val tower = spy(
        TowerCreateRequestDto(
            name = TowerName("타워"),
            url = TowerUrl.from("https://example.com"),
            fetchInterval = Duration.ofMinutes(10),
            includeInStat = true,
        ).to(member),
    ) {
        on { id } doReturn towerId
    }

    @Test
    fun `관리자는 정책을 위반한 타워를 정지할 수 있음`() {
        // given
        whenever(towerAccessor.getTower(towerId)).thenReturn(tower)

        // when
        val response = adminService.updateTowerStatus(
            towerId,
            towerStatusUpdateRequestDto = TowerStatusUpdateRequestDto(TowerStatus.SUSPENDED),
        )

        // then
        assertEquals(TowerStatus.SUSPENDED, response.status)
        assertEquals(TowerStatus.SUSPENDED, tower.status)
    }

    @Test
    fun `관리자도 존재하지 않는 타워의 상태는 변경할 수 없음`() {
        // given
        whenever(towerAccessor.getTower(towerId))
            .thenThrow(ResponseStatusException(HttpStatus.NOT_FOUND))

        // when
        val exception = assertFailsWith<ResponseStatusException> {
            adminService.updateTowerStatus(
                towerId,
                towerStatusUpdateRequestDto = TowerStatusUpdateRequestDto(TowerStatus.SUSPENDED),
            )
        }

        // then
        assertEquals(HttpStatus.NOT_FOUND, exception.statusCode)
    }

    @Test
    fun `관리자는 타워 검색 결과에서 이름과 URL과 마지막 변경의 AI 요약을 확인할 수 있음`() {
        // given
        val request = OffsetPaginationRequestDto(
            query = "타워",
            page = 2,
            size = 10,
            sortDirection = Sort.Direction.DESC,
        )
        val pageable = PageRequest.of(2, 10, Sort.by(Sort.Direction.DESC, "createdAt"))
        whenever(towerAccessor.findTowers(request, BaseSortField.CREATED_AT))
            .thenReturn(PageImpl(listOf(tower), pageable, 21L))
        whenever(towerSnapshotAccessor.findLatestChangeAiSummaries(listOf(towerId)))
            .thenReturn(listOf(LatestChangeAiSummary(towerId = towerId, aiSummary = "재입고됨")))

        // when
        val response = adminService.getTowers(
            request,
            BaseSortField.CREATED_AT,
        )

        // then
        assertEquals(1, response.data.size)
        assertEquals(tower.id, response.data.first().id)
        assertEquals(tower.name.value, response.data.first().name)
        assertEquals(tower.url.value, response.data.first().url)
        assertEquals("재입고됨", response.data.first().latestAiSummary)
    }

    @Test
    fun `검색 조건에 맞는 타워가 없으면 검색 결과는 비어 있음`() {
        // given
        val request = OffsetPaginationRequestDto(
            query = "없는이름",
            page = 0,
            size = 20,
            sortDirection = Sort.Direction.DESC,
        )
        val pageable = PageRequest.of(0, 20, Sort.by(Sort.Direction.DESC, "id"))
        whenever(towerAccessor.findTowers(request, BaseSortField.ID))
            .thenReturn(PageImpl(emptyList(), pageable, 0L))

        // when
        val response = adminService.getTowers(
            request,
            BaseSortField.ID,
        )

        // then
        assertTrue(response.data.isEmpty())
    }

    @Test
    fun `관리자는 회원 목록에서 각 회원의 권한과 정지 여부를 확인할 수 있음`() {
        // given
        val request = OffsetPaginationRequestDto(
            query = "",
            page = 0,
            size = 20,
            sortDirection = Sort.Direction.DESC,
        )
        val pageable = PageRequest.of(0, 20, Sort.by(Sort.Direction.DESC, "updatedAt"))
        whenever(memberAccessor.findMembers(request, BaseSortField.UPDATED_AT))
            .thenReturn(PageImpl(listOf(member), pageable, 1L))

        // when
        val response = adminService.getMembers(
            request,
            BaseSortField.UPDATED_AT,
        )

        // then
        assertEquals(1, response.data.size)
        assertEquals(memberId, response.data.first().id)
        assertEquals(MemberRole.NORMAL, response.data.first().role)
        assertNull(response.data.first().bannedAt)
    }

    @Test
    fun `관리자가 회원의 권한을 바꾸면 그 회원의 세션을 무효화함`() {
        // given
        whenever(memberAccessor.getMember(memberId)).thenReturn(member)

        // when
        val response = adminService.updateMemberRole(memberId, MemberRoleUpdateRequestDto(MemberRole.ADMIN))

        // then
        assertEquals(MemberRole.ADMIN, response.role)
        assertEquals(MemberRole.ADMIN, member.role)
        verify(memberSessionAccessor).invalidateSessions(memberId)
    }

    @Test
    fun `관리자도 존재하지 않는 회원의 권한은 변경할 수 없음`() {
        // given
        whenever(memberAccessor.getMember(memberId))
            .thenThrow(ResponseStatusException(HttpStatus.NOT_FOUND))

        // when
        val exception = assertFailsWith<ResponseStatusException> {
            adminService.updateMemberRole(memberId, MemberRoleUpdateRequestDto(MemberRole.ADMIN))
        }

        // then
        assertEquals(HttpStatus.NOT_FOUND, exception.statusCode)
    }

    @Test
    fun `관리자가 회원을 정지하면 정지한 시각과 사유를 기록하고 그 회원의 세션을 무효화함`() {
        // given
        val banReason = "반복적인 정책 위반"
        whenever(memberAccessor.getMember(memberId)).thenReturn(member)
        whenever(timeProvider.now()).thenReturn(now)

        // when
        val response = adminService.updateMemberStatus(
            memberId,
            MemberStatusUpdateRequestDto(banned = true, banReason = banReason),
        )

        // then
        assertEquals(now, response.bannedAt)
        assertEquals(banReason, response.banReason)
        assertEquals(now, member.bannedAt)
        assertEquals(banReason, member.banReason)
        verify(memberSessionAccessor).invalidateSessions(memberId)
    }

    @Test
    fun `관리자가 회원의 정지를 해제하면 정지 시각과 사유가 지워지고 세션은 무효화하지 않음`() {
        // given
        member.ban(now.minusDays(1), "반복적인 정책 위반")
        whenever(memberAccessor.getMember(memberId)).thenReturn(member)
        whenever(timeProvider.now()).thenReturn(now)

        // when
        val response = adminService.updateMemberStatus(
            memberId,
            MemberStatusUpdateRequestDto(banned = false, banReason = ""),
        )

        // then
        assertNull(response.bannedAt)
        assertNull(response.banReason)
        assertNull(member.bannedAt)
        assertNull(member.banReason)
        verifyNoInteractions(memberSessionAccessor)
    }

    @Test
    fun `관리자도 존재하지 않는 회원을 정지할 수 없음`() {
        // given
        whenever(memberAccessor.getMember(memberId))
            .thenThrow(ResponseStatusException(HttpStatus.NOT_FOUND))

        // when
        val exception = assertFailsWith<ResponseStatusException> {
            adminService.updateMemberStatus(
                memberId,
                MemberStatusUpdateRequestDto(banned = true, banReason = "반복적인 정책 위반"),
            )
        }

        // then
        assertEquals(HttpStatus.NOT_FOUND, exception.statusCode)
    }
}
