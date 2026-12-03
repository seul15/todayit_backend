package com.todayit.member.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.todayit.common.auth.jwt.JwtTokenProvider;
import com.todayit.common.auth.token.RefreshTokenResult;
import com.todayit.common.auth.token.RefreshTokenService;
import com.todayit.common.exception.BusinessException;
import com.todayit.member.repository.MemberRepository;
import com.todayit.member.service.command.LoginCommand;
import com.todayit.member.service.model.LoginResult;
import com.todayit.member.service.model.MemberLoginResult;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class LoginFacadeTest {

  @Mock private MemberLoginService memberLoginService;

  @Mock private JwtTokenProvider jwtTokenProvider;

  @Mock private RefreshTokenService refreshTokenService;
  @Mock private MemberRepository memberRepository;

  private LoginFacade loginFacade;

  @BeforeEach
  void setUp() {
    loginFacade =
        new LoginFacade(
            memberLoginService, jwtTokenProvider, refreshTokenService, memberRepository);
  }

  @Test
  @DisplayName("회원 인증에 성공하면 권한 목록을 포함한 Access Token과 Refresh Token을 발급한다")
  void issuesTokensAfterSuccessfulLogin() {
    // Given
    String email = "test@test.com";
    String password = "password";
    String memberId = "member-1";
    String nickname = "테스트";
    List<String> roles = List.of("DEV", "USER");
    String accessToken = "access-token";
    String refreshToken = "refresh-token";
    String sessionId = "session-1";
    long expiresIn = 1800L;

    LoginCommand command = new LoginCommand(email, password);

    MemberLoginResult memberLoginResult = new MemberLoginResult(memberId, nickname, false, roles);

    RefreshTokenResult refreshTokenResult = new RefreshTokenResult(refreshToken, sessionId);

    when(memberLoginService.login(command)).thenReturn(memberLoginResult);
    when(refreshTokenService.create(memberId)).thenReturn(refreshTokenResult);
    when(jwtTokenProvider.createAccessToken(memberId, roles, sessionId)).thenReturn(accessToken);
    when(jwtTokenProvider.getAccessTokenExpirationSeconds()).thenReturn(expiresIn);
    when(memberRepository.findActiveStatusForUpdate(memberId)).thenReturn(Optional.of(true));

    // When
    LoginResult result = loginFacade.login(command);

    // Then
    assertEquals(memberId, result.member().memberId());
    assertEquals(nickname, result.member().nickname());
    assertEquals(false, result.member().coupleConnected());
    assertEquals(roles, result.member().roles());

    assertEquals(accessToken, result.accessToken());
    assertEquals(refreshToken, result.refreshToken());
    assertEquals(expiresIn, result.expiresIn());

    verify(memberLoginService).login(command);
    verify(refreshTokenService).create(memberId);
    verify(jwtTokenProvider).createAccessToken(memberId, roles, sessionId);
    verify(jwtTokenProvider).getAccessTokenExpirationSeconds();
  }

  @Test
  @DisplayName("탈퇴한 회원에게는 새로운 로그인 세션을 발급하지 않는다")
  void rejectsTokenIssuanceForInactiveMember() {
    // Given
    String memberId = "member-1";

    MemberLoginResult result = new MemberLoginResult(memberId, "테스트", false, List.of("USER"));

    when(memberRepository.findActiveStatusForUpdate(memberId)).thenReturn(Optional.of(false));

    // When & Then
    assertThrows(BusinessException.class, () -> loginFacade.issueTokens(result));

    verifyNoInteractions(refreshTokenService, jwtTokenProvider);
  }

  @Test
  @DisplayName("존재하지 않는 회원에게는 로그인 세션을 발급하지 않는다")
  void rejectsTokenIssuanceForMissingMember() {
    // Given
    String memberId = "missing-member";

    MemberLoginResult result = new MemberLoginResult(memberId, "테스트", false, List.of("USER"));

    when(memberRepository.findActiveStatusForUpdate(memberId)).thenReturn(Optional.empty());

    // When & Then
    assertThrows(BusinessException.class, () -> loginFacade.issueTokens(result));

    verifyNoInteractions(refreshTokenService, jwtTokenProvider);
  }
}
