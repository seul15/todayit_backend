package com.todayit.member.service;

import com.todayit.common.auth.jwt.JwtTokenProvider;
import com.todayit.common.auth.token.RefreshTokenResult;
import com.todayit.common.auth.token.RefreshTokenService;
import com.todayit.common.exception.BusinessException;
import com.todayit.member.entity.Member;
import com.todayit.member.exception.MemberErrorCode;
import com.todayit.member.repository.MemberRepository;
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
  private final MemberRepository memberRepository;

  /**
   * 회원 인증과 토큰 발급에 필요한 서비스를 주입받습니다.
   *
   * @param memberLoginService 회원 로그인 인증 서비스
   * @param jwtTokenProvider Access Token 발급기
   * @param refreshTokenService 로그인 세션 관리 서비스
   * @param memberRepository 회원 저장소
   */
  public LoginFacade(
      MemberLoginService memberLoginService,
      JwtTokenProvider jwtTokenProvider,
      RefreshTokenService refreshTokenService,
      MemberRepository memberRepository) {
    this.memberLoginService = memberLoginService;
    this.jwtTokenProvider = jwtTokenProvider;
    this.refreshTokenService = refreshTokenService;
    this.memberRepository = memberRepository;
  }

  /**
   * 이메일과 비밀번호로 회원을 인증하고 로그인 토큰을 발급합니다.
   *
   * @param command 이메일과 비밀번호
   * @return 최종 로그인 결과
   */
  @Transactional
  public LoginResult login(LoginCommand command) {
    // 이메일과 비밀번호로 LOCAL 회원 인증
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
  public LoginResult issueTokens(MemberLoginResult member) {
    // 세션 발급 전 회원 상태를 다시 검증하고 탈퇴 처리와 동일한 행을 잠급니다.
    memberRepository
        .findByIdForUpdate(member.memberId())
        .filter(Member::isActive)
        .orElseThrow(() -> new BusinessException(MemberErrorCode.MEMBER_NOT_FOUND));

    // 기존 세션 발급 로직을 그대로 사용합니다.
    RefreshTokenResult refreshToken = refreshTokenService.create(member.memberId());

    // Access Token 생성
    String accessToken =
        jwtTokenProvider.createAccessToken(
            member.memberId(), member.roles(), refreshToken.sessionId());

    long expiresIn = jwtTokenProvider.getAccessTokenExpirationSeconds();

    return new LoginResult(member, accessToken, refreshToken.token(), expiresIn);
  }
}
