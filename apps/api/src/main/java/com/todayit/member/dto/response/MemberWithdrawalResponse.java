package com.todayit.member.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 회원 탈퇴 응답입니다.
 *
 * @param memberId 탈퇴한 회원 식별자
 * @param withdrawn 회원 탈퇴 완료 여부
 */
@Schema(description = "회원 탈퇴 응답")
public record MemberWithdrawalResponse(
    @Schema(
            description = "탈퇴한 회원 식별자입니다.",
            example = "123e4567-e89b-12d3-a456-426614174000",
            requiredMode = Schema.RequiredMode.REQUIRED)
        String memberId,
    @Schema(
            description = "회원 탈퇴 완료 여부입니다.",
            example = "true",
            requiredMode = Schema.RequiredMode.REQUIRED)
        boolean withdrawn) {}
