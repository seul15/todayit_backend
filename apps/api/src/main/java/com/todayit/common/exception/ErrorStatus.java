package com.todayit.common.exception;

/** API 오류를 HTTP 상태로 변환하기 위한 상태 구분입니다. */
public enum ErrorStatus {
  BAD_REQUEST,
  UNAUTHORIZED,
  FORBIDDEN,
  NOT_FOUND,
  CONFLICT,
  INTERNAL_SERVER_ERROR
}
