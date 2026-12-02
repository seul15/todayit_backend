package com.todayit.member.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.todayit.member.entity.EmailVerificationPurpose;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 이메일 인증번호 확인 성공 응답입니다.
 *
 * @param verificationToken 회원가입 인증 완료 토큰
 * @param resetToken 비밀번호 재설정 인증 완료 토큰
 * @param expiresIn 인증 완료 토큰 유효 시간(초)
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "이메일 인증번호 확인 성공 응답 데이터")
public record EmailVerificationConfirmResponse(
    @Schema(
            description = "SIGNUP 인증에 성공한 경우에만 반환하는 회원가입 인증 완료 토큰입니다. " + "유효시간은 30분입니다.",
            example = "example-verification-token")
        String verificationToken,
    @Schema(
            description =
                "PASSWORD_RESET 인증에 성공한 경우에만 반환하는 비밀번호 재설정 토큰입니다. "
                    + "인증을 완료한 회원 식별자에 연결되며 유효시간은 30분입니다. "
                    + "한 번만 사용할 수 있으며 동일 회원에게 새 토큰이 발급되면 기존 토큰은 무효화됩니다.",
            example = "example-reset-token")
        String resetToken,
    @Schema(description = "인증 완료 토큰의 유효시간(초)입니다.", example = "1800") long expiresIn) {

  /**
   * 인증 목적에 맞는 응답을 생성합니다.
   *
   * @param token 인증 완료 토큰
   * @param purpose 이메일 인증 목적
   * @param expiresIn 토큰 유효 시간(초)
   * @return 인증 목적에 맞는 응답
   */
  public static EmailVerificationConfirmResponse from(
      String token, EmailVerificationPurpose purpose, long expiresIn) {

    if (purpose == EmailVerificationPurpose.PASSWORD_RESET) {
      return new EmailVerificationConfirmResponse(null, token, expiresIn);
    }

    return new EmailVerificationConfirmResponse(token, null, expiresIn);
  }
}
