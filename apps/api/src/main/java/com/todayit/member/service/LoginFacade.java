package com.todayit.member.service;

import com.todayit.common.auth.jwt.JwtTokenProvider;
import com.todayit.common.auth.token.RefreshTokenResult;
import com.todayit.common.auth.token.RefreshTokenService;
import com.todayit.common.exception.BusinessException;
import com.todayit.member.exception.LoginFailedException;
import com.todayit.member.exception.LoginLockedException;
import com.todayit.member.service.command.LoginCommand;
import com.todayit.member.service.model.LoginResult;
import com.todayit.member.service.model.MemberLoginResult;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 회원 인증과 Access Token 발급을 연결합니다. */
@Service
public class LoginFacade {

  private final MemberLoginService memberLoginService;
  private final JwtTokenProvider jwtTokenProvider;
  private final RefreshTokenService refreshTokenService;

  /**
   * 회원 인증과 토큰 발급에 필요한 서비스를 주입받습니다.
   *
   * @param memberLoginService 회원 로그인 인증 서비스
   * @param jwtTokenProvider Access Token 발급기
   * @param refreshTokenService 로그인 세션 관리 서비스
   */
  public LoginFacade(
      MemberLoginService memberLoginService,
      JwtTokenProvider jwtTokenProvider,
      RefreshTokenService refreshTokenService) {
    this.memberLoginService = memberLoginService;
    this.jwtTokenProvider = jwtTokenProvider;
    this.refreshTokenService = refreshTokenService;
  }

  /**
   * LOCAL 회원의 이메일과 비밀번호를 검증하고 로그인 토큰을 발급합니다.
   *
   * <p>회원 인증과 토큰 발급 전 활성 상태 확인을 동일한 DB 트랜잭션에서 처리합니다. 회원 행 잠금을 토큰 발급까지 유지하여 이미 탈퇴한 회원의 세션 발급을 방지합니다.
   *
   * @param command 로그인할 이메일과 비밀번호
   * @return 회원 정보와 Access Token·Refresh Token
   * @throws LoginFailedException 이메일 또는 비밀번호가 올바르지 않은 경우
   * @throws LoginLockedException 로그인 실패 횟수가 5회 이상인 경우
   * @throws BusinessException 인증 이후 회원이 탈퇴 상태로 변경된 경우
   * @throws IllegalStateException 인증된 회원에게 유효한 권한이 없는 경우
   */
  @Transactional
  public LoginResult login(LoginCommand command) {
    MemberLoginResult member = memberLoginService.login(command);

    return issueTokens(member);
  }

  /**
   * 인증된 회원의 활성 상태를 다시 확인하고 로그인 토큰을 발급합니다.
   *
   * @param member 인증이 완료된 회원 정보
   * @return 발급된 토큰과 회원 정보
   * @throws BusinessException 회원이 없거나 비활성화된 경우
   */
  @Transactional
  public LoginResult issueTokens(MemberLoginResult member) {
    // 탈퇴 처리와 동일한 회원 행을 잠그고 최신 활성 상태를 확인합니다.
    memberLoginService.validateActiveMemberForTokenIssuance(member.memberId());

    RefreshTokenResult refreshToken = refreshTokenService.create(member.memberId());

    String accessToken =
        jwtTokenProvider.createAccessToken(
            member.memberId(), member.roles(), refreshToken.sessionId());

    long expiresIn = jwtTokenProvider.getAccessTokenExpirationSeconds();

    return new LoginResult(member, accessToken, refreshToken.token(), expiresIn);
  }
}
