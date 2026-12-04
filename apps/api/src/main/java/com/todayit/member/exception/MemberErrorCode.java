package com.todayit.member.exception;

import com.todayit.common.exception.ErrorCode;
import com.todayit.common.exception.ErrorStatus;

/** 회원 기능에서 사용하는 오류 코드입니다. */
public enum MemberErrorCode implements ErrorCode {
  LOGIN_FAILED("LOGIN_FAILED", "이메일 또는 비밀번호가 올바르지 않습니다.", ErrorStatus.UNAUTHORIZED),

  LOGIN_LOCKED("LOGIN_LOCKED", "로그인 시도 횟수를 초과했습니다. 비밀번호를 변경해주세요.", ErrorStatus.UNAUTHORIZED),

  EMAIL_VERIFICATION_CODE_EXPIRED(
      "EMAIL_VERIFICATION_CODE_EXPIRED", "인증번호가 만료되었거나 존재하지 않습니다.", ErrorStatus.BAD_REQUEST),

  EMAIL_VERIFICATION_CODE_INVALID(
      "EMAIL_VERIFICATION_CODE_INVALID", "인증번호가 올바르지 않습니다.", ErrorStatus.BAD_REQUEST),

  EMAIL_VERIFICATION_RESEND_TOO_SOON(
      "EMAIL_VERIFICATION_RESEND_TOO_SOON", "인증번호는 1분 후 다시 요청할 수 있습니다.", ErrorStatus.BAD_REQUEST),

  EMAIL_VERIFICATION_TOKEN_INVALID(
      "EMAIL_VERIFICATION_TOKEN_INVALID", "이메일 인증 정보가 유효하지 않습니다.", ErrorStatus.BAD_REQUEST),

  EMAIL_ALREADY_EXISTS("EMAIL_ALREADY_EXISTS", "이미 사용 중인 이메일입니다.", ErrorStatus.CONFLICT),

  NICKNAME_ALREADY_EXISTS("NICKNAME_ALREADY_EXISTS", "이미 사용 중인 닉네임입니다.", ErrorStatus.CONFLICT),

  NICKNAME_CHANGE_TOO_SOON(
      "NICKNAME_CHANGE_TOO_SOON", "닉네임은 마지막 변경 후 90일이 지나야 다시 변경할 수 있습니다.", ErrorStatus.BAD_REQUEST),

  EMAIL_DELIVERY_FAILED(
      "EMAIL_DELIVERY_FAILED", "인증 이메일 발송에 실패했습니다.", ErrorStatus.INTERNAL_SERVER_ERROR),

  EMAIL_VERIFICATION_SEND_LIMIT_EXCEEDED(
      "EMAIL_VERIFICATION_SEND_LIMIT_EXCEEDED",
      "이메일 인증 요청 횟수를 초과했습니다. 30분 후 다시 시도해 주세요.",
      ErrorStatus.BAD_REQUEST),

  REFRESH_TOKEN_INVALID(
      "REFRESH_TOKEN_INVALID", "Refresh Token이 유효하지 않습니다.", ErrorStatus.UNAUTHORIZED),

  GOOGLE_SIGNUP_TOKEN_INVALID(
      "GOOGLE_SIGNUP_TOKEN_INVALID",
      "Google 회원가입 인증 정보가 만료되었거나 유효하지 않습니다.",
      ErrorStatus.BAD_REQUEST),

  GOOGLE_ACCOUNT_ALREADY_EXISTS(
      "GOOGLE_ACCOUNT_ALREADY_EXISTS", "이미 가입된 Google 계정입니다.", ErrorStatus.CONFLICT),

  GOOGLE_AUTHENTICATION_FAILED(
      "GOOGLE_AUTHENTICATION_FAILED", "Google 인증에 실패했습니다.", ErrorStatus.UNAUTHORIZED),

  GOOGLE_AUTH_SERVER_ERROR(
      "GOOGLE_AUTH_SERVER_ERROR", "Google 인증 서버에 연결할 수 없습니다.", ErrorStatus.INTERNAL_SERVER_ERROR),

  KAKAO_SIGNUP_TOKEN_INVALID(
      "KAKAO_SIGNUP_TOKEN_INVALID", "Kakao 회원가입 인증 정보가 만료되었거나 유효하지 않습니다.", ErrorStatus.BAD_REQUEST),

  KAKAO_AUTHENTICATION_FAILED(
      "KAKAO_AUTHENTICATION_FAILED", "Kakao 인증에 실패했습니다.", ErrorStatus.UNAUTHORIZED),

  KAKAO_AUTH_SERVER_ERROR(
      "KAKAO_AUTH_SERVER_ERROR", "Kakao 인증 서버에 연결할 수 없습니다.", ErrorStatus.INTERNAL_SERVER_ERROR),

  KAKAO_ACCOUNT_ALREADY_EXISTS(
      "KAKAO_ACCOUNT_ALREADY_EXISTS", "이미 가입된 Kakao 계정입니다.", ErrorStatus.CONFLICT),

  WITHDRAWAL_ACCOUNT_MISMATCH(
      "WITHDRAWAL_ACCOUNT_MISMATCH", "현재 로그인한 회원과 재인증한 계정이 일치하지 않습니다.", ErrorStatus.UNAUTHORIZED),

  KAKAO_UNLINK_FAILED(
      "KAKAO_UNLINK_FAILED",
      "카카오 계정 연결 해제에 실패했습니다. 잠시 후 다시 시도해 주세요.",
      ErrorStatus.INTERNAL_SERVER_ERROR),

  GOOGLE_REVOKE_FAILED(
      "GOOGLE_REVOKE_FAILED",
      "구글 계정 연결 해제에 실패했습니다. 잠시 후 다시 시도해 주세요.",
      ErrorStatus.INTERNAL_SERVER_ERROR),

  LOGIN_IN_PROGRESS("LOGIN_IN_PROGRESS", "로그인 요청을 처리 중입니다. 잠시 후 다시 시도해 주세요.", ErrorStatus.CONFLICT),

  MEMBER_NOT_FOUND("MEMBER_NOT_FOUND", "회원을 찾을 수 없습니다.", ErrorStatus.NOT_FOUND),

  PROFILE_IMAGE_CONSENT_REQUIRED(
      "PROFILE_IMAGE_CONSENT_REQUIRED", "프로필 이미지 등록을 위한 약관 동의가 필요합니다.", ErrorStatus.BAD_REQUEST),

  PREFERENCE_CONSENT_REQUIRED(
      "PREFERENCE_CONSENT_REQUIRED", "선호정보 저장을 위한 약관 동의가 필요합니다.", ErrorStatus.BAD_REQUEST),

  EMAIL_VERIFICATION_ACTIVATION_FAILED(
      "EMAIL_VERIFICATION_ACTIVATION_FAILED",
      "인증번호 발송 후 인증 상태 저장에 실패했습니다. 잠시 후 다시 시도해 주세요.",
      ErrorStatus.INTERNAL_SERVER_ERROR);

  private final String code;
  private final String message;
  private final ErrorStatus status;

  MemberErrorCode(String code, String message, ErrorStatus status) {
    this.code = code;
    this.message = message;
    this.status = status;
  }

  @Override
  public String code() {
    return code;
  }

  @Override
  public String message() {
    return message;
  }

  @Override
  public ErrorStatus status() {
    return status;
  }
}
