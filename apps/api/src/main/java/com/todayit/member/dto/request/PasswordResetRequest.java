package com.todayit.member.dto.request;

import com.todayit.common.exception.InvalidRequestException;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 비밀번호 재설정 요청입니다.
 *
 * @param resetToken 이메일 인증 완료 후 발급된 재설정 토큰
 * @param newPassword 새 비밀번호
 */
@Schema(description = "비밀번호 재설정 요청")
public record PasswordResetRequest(
    @Schema(
            description = "PASSWORD_RESET 이메일 인증 완료 토큰입니다.",
            requiredMode = Schema.RequiredMode.REQUIRED)
        String resetToken,
    @Schema(
            description = "변경할 새 비밀번호입니다. 기존 비밀번호 정책을 적용합니다.",
            requiredMode = Schema.RequiredMode.REQUIRED)
        String newPassword) {

  /** 비밀번호 재설정 요청의 필수 입력값을 확인합니다. */
  public void validate() {
    if (resetToken == null || resetToken.isBlank()) {
      throw new InvalidRequestException("비밀번호 재설정 토큰은 필수입니다.");
    }

    if (newPassword == null || newPassword.isBlank()) {
      throw new InvalidRequestException("새 비밀번호는 필수입니다.");
    }
  }
}
