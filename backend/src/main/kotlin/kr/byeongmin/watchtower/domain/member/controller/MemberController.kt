package kr.byeongmin.watchtower.domain.member.controller

import io.swagger.v3.oas.annotations.Operation
import jakarta.validation.Valid
import kr.byeongmin.watchtower.domain.member.dto.MemberResponseDto
import kr.byeongmin.watchtower.domain.member.dto.MemberUpdateRequestDto
import kr.byeongmin.watchtower.domain.member.service.MemberService
import kr.byeongmin.watchtower.domain.tower.dto.TowerResponseDto
import kr.byeongmin.watchtower.global.pagination.BaseSortField
import kr.byeongmin.watchtower.global.pagination.CursorPaginationRequestDto
import kr.byeongmin.watchtower.global.pagination.CursorPaginationResponseDto
import kr.byeongmin.watchtower.global.security.OwnerOnly
import org.springdoc.core.annotations.ParameterObject
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
@RestController
@RequestMapping("/api/v1/member")
class MemberController(private val memberService: MemberService) {
    @Operation(summary = "프로필 조회")
    @GetMapping("/{memberId}")
    @OwnerOnly
    fun getMember(@PathVariable memberId: Long): MemberResponseDto {
        return memberService.getMember(memberId)
    }

    @Operation(summary = "타워 목록 조회 [커서]")
    @GetMapping("/{memberId}/towers")
    @OwnerOnly
    fun getMemberTowers(
        @PathVariable memberId: Long,
        @Valid @ParameterObject pagination: CursorPaginationRequestDto,
        @RequestParam(defaultValue = "ID") sortField: BaseSortField,
    ): CursorPaginationResponseDto<TowerResponseDto> {
        return memberService.getMemberTowers(
            memberId = memberId,
            cursorPaginationRequestDto = pagination,
            sortField = sortField,
        )
    }

    @Operation(summary = "프로필 정보 수정")
    @PutMapping("/{memberId}")
    @OwnerOnly
    fun updateMember(
        @PathVariable memberId: Long,
        @RequestBody memberUpdateRequestDto: MemberUpdateRequestDto,
    ): MemberResponseDto {
        return memberService.updateMember(
            memberId = memberId,
            memberUpdateRequestDto = memberUpdateRequestDto,
        )
    }

    @Operation(summary = "회원에 연결된 계정으로 테스트 알림 발송")
    @PostMapping("/{memberId}/test-notification")
    @OwnerOnly
    fun sendTestNotification(@PathVariable memberId: Long) {
        memberService.sendTestNotification(memberId)
    }

    @Operation(summary = "회원 탈퇴 (회원과 소유 리소스 논리 삭제)")
    @DeleteMapping("/{memberId}")
    @OwnerOnly
    fun deleteMember(@PathVariable memberId: Long) {
        memberService.deleteMember(memberId)
    }
}
