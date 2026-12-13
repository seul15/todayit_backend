package com.todayit.member.entity;

/** 이메일 인증 목적입니다. */
public enum EmailVerificationPurpose {
  /** 회원가입을 위한 이메일 인증입니다. */
  SIGNUP,

  /** 비밀번호 재설정을 위한 이메일 인증입니다. */
  PASSWORD_RESET
}
