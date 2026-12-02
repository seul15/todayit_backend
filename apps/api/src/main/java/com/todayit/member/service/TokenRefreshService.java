package com.todayit.member.service;

import com.todayit.common.auth.jwt.JwtTokenProvider;
import com.todayit.common.auth.token.RefreshTokenResult;
import com.todayit.common.auth.token.RefreshTokenService;
import com.todayit.common.exception.BusinessException;
import com.todayit.member.entity.Member;
import com.todayit.member.exception.MemberErrorCode;
import com.todayit.member.repository.MemberRepository;
import com.todayit.member.service.model.TokenRefreshResult;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Refresh Token으로 Access Token을 갱신합니다. */
@Service
public class TokenRefreshService {

  private final RefreshTokenService refreshTokenService;
  private final JwtTokenProvider jwtTokenProvider;
  private final MemberRepository memberRepository;

  /**
   * 토큰 갱신에 필요한 서비스를 받습니다.
   *
   * @param refreshTokenService Refresh Token 검증 및 회전 Service
   * @param jwtTokenProvider Access Token 발급기
   * @param memberRepository 회원 Repository
   */
  public TokenRefreshService(
      RefreshTokenService refreshTokenService,
      JwtTokenProvider jwtTokenProvider,
      MemberRepository memberRepository) {
    this.refreshTokenService = refreshTokenService;
    this.jwtTokenProvider = jwtTokenProvider;
    this.memberRepository = memberRepository;
  }

  /**
   * 유효한 Refresh Token을 새로운 Access Token과 Refresh Token으로 갱신합니다.
   *
   * <p>회원 행을 잠근 상태에서 활성 여부와 권한을 확인하고 토큰을 회전하여 회원 탈퇴와 동시에 진행되는 경우에도 인증 정보의 일관성을 유지합니다.
   *
   * <p>토큰 회전 시 기존 로그인 세션 ID를 유지합니다.
   *
   * @param refreshToken 클라이언트가 전달한 기존 Refresh Token
   * @return 새 Access Token, 새 Refresh Token 및 Access Token 유효 시간
   * @throws BusinessException Refresh Token이 유효하지 않거나 회원이 비활성 상태인 경우
   * @throws IllegalStateException 회원에게 유효한 권한이 없는 경우
   */
  @Transactional
  public TokenRefreshResult refresh(String refreshToken) {
    // Refresh Token으로 로그인한 회원 식별자 조회
    String memberId =
        refreshTokenService
            .findMemberId(refreshToken)
            .orElseThrow(() -> new BusinessException(MemberErrorCode.REFRESH_TOKEN_INVALID));

    // 회원 탈퇴와 동시에 진행되지 않도록 회원 행을 잠급니다.
    Member member =
        memberRepository
            .findByIdForUpdate(memberId)
            .filter(Member::isActive)
            .orElseThrow(() -> new BusinessException(MemberErrorCode.REFRESH_TOKEN_INVALID));

    // 회원에게 부여된 권한 목록 조회
    List<String> roles = memberRepository.findRoleNamesByMemberId(memberId);

    if (roles.isEmpty()) {
      throw new IllegalStateException("회원 권한 정보가 없습니다.");
    }

    // 기존 Refresh Token을 무효화하고 새 Refresh Token 발급
    RefreshTokenResult rotatedToken =
        refreshTokenService
            .rotate(refreshToken, memberId)
            .orElseThrow(() -> new BusinessException(MemberErrorCode.REFRESH_TOKEN_INVALID));

    // 기존 로그인 세션 ID를 유지하면서 새 Access Token 생성
    String accessToken =
        jwtTokenProvider.createAccessToken(memberId, roles, rotatedToken.sessionId());

    long expiresIn = jwtTokenProvider.getAccessTokenExpirationSeconds();

    return new TokenRefreshResult(accessToken, rotatedToken.token(), expiresIn);
  }
}
