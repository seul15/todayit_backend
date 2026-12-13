package com.todayit.common.exception;

/** 여러 기능에서 공통으로 사용하는 오류 코드입니다. */
public enum CommonErrorCode implements ErrorCode {
  /** 일반적인 요청값이 올바르지 않은 경우입니다. */
  INVALID_REQUEST("INVALID_REQUEST", "요청값이 올바르지 않습니다.", ErrorStatus.BAD_REQUEST),

  /** 페이지 번호 또는 크기가 올바르지 않은 경우입니다. */
  INVALID_PAGINATION("INVALID_PAGINATION", "페이지 요청값이 올바르지 않습니다.", ErrorStatus.BAD_REQUEST),

  /** 인증되지 않은 사용자가 인증이 필요한 API를 요청한 경우입니다. */
  AUTHENTICATION_REQUIRED("AUTHENTICATION_REQUIRED", "인증이 필요합니다.", ErrorStatus.UNAUTHORIZED),

  /** 인증된 사용자에게 요청한 API의 접근 권한이 없는 경우입니다. */
  ACCESS_DENIED("ACCESS_DENIED", "접근 권한이 없습니다.", ErrorStatus.FORBIDDEN);

  /** 클라이언트에 전달할 오류 코드입니다. */
  private final String code;

  /** 클라이언트에 전달할 오류 메시지입니다. */
  private final String message;

  /** 오류를 변환할 HTTP 상태입니다. */
  private final ErrorStatus status;

  /**
   * 공통 오류 코드를 생성합니다.
   *
   * @param code 클라이언트에 전달할 오류 코드
   * @param message 클라이언트에 전달할 오류 메시지
   * @param status 오류를 변환할 HTTP 상태
   */
  CommonErrorCode(String code, String message, ErrorStatus status) {
    this.code = code;
    this.message = message;
    this.status = status;
  }

  /**
   * 클라이언트에 전달할 오류 코드를 반환합니다.
   *
   * @return 오류 코드
   */
  @Override
  public String code() {
    return code;
  }

  /**
   * 클라이언트에 전달할 오류 메시지를 반환합니다.
   *
   * @return 오류 메시지
   */
  @Override
  public String message() {
    return message;
  }

  /**
   * 오류를 변환할 HTTP 상태를 반환합니다.
   *
   * @return 오류 상태
   */
  @Override
  public ErrorStatus status() {
    return status;
  }
}
