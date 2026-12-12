package com.todayit.member.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.todayit.member.entity.Member;
import com.todayit.member.service.model.LoginResult;
import com.todayit.member.service.model.SignupResult;
import com.todayit.member.service.model.SignupResult.ProfileImageStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;

/**
 * 회원가입 성공 및 이미지 등록과 자동 로그인 처리 결과를 전달하는 응답이다.
 *
 * @param memberId 회원 식별자
 * @param email 회원 이메일
 * @param nickname 회원 닉네임
 * @param coupleConnected 커플 연결 여부
 * @param createdAt 회원 생성 시각
 * @param profileImage 등록한 프로필 이미지 URL. 미첨부 또는 등록 성공 미확인 시 null
 * @param profileImageStatus 이미지 등록 결과
 * @param accessToken 자동 로그인 Access Token. 발급 실패 시 null
 * @param refreshToken 자동 로그인 Refresh Token. 발급 실패 시 null
 * @param expiresIn Access Token 유효 시간(초). 발급 실패 시 null
 */
@JsonInclude(JsonInclude.Include.ALWAYS)
@Schema(description = "회원가입 성공 응답 데이터")
public record SignupResponse(
    @Schema(description = "생성된 회원 식별자입니다.", example = "123e4567-e89b-12d3-a456-426614174000")
        String memberId,
    @Schema(
            description = "LOCAL 회원 이메일입니다. GOOGLE·KAKAO 회원은 null입니다.",
            example = "user@example.com")
        String email,
    @Schema(description = "회원 닉네임입니다.", example = "오늘") String nickname,
    @Schema(description = "커플 연결 여부입니다.", example = "false") boolean coupleConnected,
    @Schema(description = "회원 생성 시각입니다. ISO-8601 형식입니다.", example = "2026-10-11T09:00:00")
        LocalDateTime createdAt,
    @Schema(description = "등록한 이미지 URL입니다. 미첨부 또는 등록 성공 미확인 시 null입니다.", nullable = true)
        String profileImage,
    @Schema(
            description = "이미지 등록 결과입니다. NOT_REQUESTED: 미첨부, UPLOADED: 등록 성공, FAILED: 등록 성공 미확인.",
            example = "UPLOADED")
        ProfileImageStatus profileImageStatus,
    @Schema(
            description = "자동 로그인 및 인증 API 호출에 사용할 Access Token입니다. 발급 실패 시 null입니다.",
            example = "eyJ...",
            nullable = true)
        String accessToken,
    @Schema(
            description = "토큰 갱신 및 로그아웃에 사용할 Refresh Token입니다. 발급 실패 시 null입니다.",
            example = "example-refresh-token",
            nullable = true)
        String refreshToken,
    @Schema(
            description = "Access Token의 유효 시간(초)입니다. 실제 설정값을 반환하며 발급 실패 시 null입니다.",
            example = "3600",
            nullable = true)
        Long expiresIn) {

  /**
   * 회원가입 및 후속 처리 결과를 회원가입 응답으로 변환한다.
   *
   * <p>이미지 미첨부와 등록 실패를 구분하고, 자동 로그인 실패 시 토큰 관련 필드를 모두 null로 반환한다.
   *
   * @param result 회원가입 처리 결과
   * @return 회원가입 응답
   */
  public static SignupResponse from(SignupResult result) {
    Member member = result.member();
    LoginResult loginResult = result.loginResult();

    return new SignupResponse(
        member.getId(),
        member.getEmail(),
        member.getNickname(),
        false,
        member.getCreatedAt(),
        result.profileImage(),
        result.profileImageStatus(),
        loginResult != null ? loginResult.accessToken() : null,
        loginResult != null ? loginResult.refreshToken() : null,
        loginResult != null ? loginResult.expiresIn() : null);
  }
}
