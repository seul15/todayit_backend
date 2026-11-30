package com.todayit.member.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.todayit.common.auth.service.LoginAttemptService;
import com.todayit.common.exception.InvalidRequestException;
import com.todayit.member.entity.BlocklistMatchType;
import com.todayit.member.entity.EmailVerificationPurpose;
import com.todayit.member.entity.Member;
import com.todayit.member.entity.MemberProvider;
import com.todayit.member.exception.InvalidEmailVerificationTokenException;
import com.todayit.member.exception.MemberErrorCode;
import com.todayit.member.repository.MemberRepository;
import com.todayit.member.repository.PasswordBlocklistRepository;
import java.time.LocalDateTime;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
class PasswordResetServiceTest {

  private static final String EMAIL = "test@test.com";
  private static final String RESET_TOKEN = "reset-token";
  private static final String NEW_PASSWORD = "NewPassword123!";

  @Mock private MemberRepository memberRepository;
  @Mock private PasswordBlocklistRepository passwordBlocklistRepository;
  @Mock private EmailVerificationService emailVerificationService;
  @Mock private PasswordEncoder passwordEncoder;
  @Mock private LoginAttemptService loginAttemptService;

  private PasswordResetService passwordResetService;

  @BeforeEach
  void setUp() {
    passwordResetService =
        new PasswordResetService(
            memberRepository,
            passwordBlocklistRepository,
            emailVerificationService,
            passwordEncoder,
            loginAttemptService);
  }

  @Test
  @DisplayName("인증된 LOCAL 회원의 비밀번호를 변경하고 로그인 잠금을 해제한다")
  void resetsPasswordAndUnlocksLogin() {
    // Given
    Member member = Member.createLocal(EMAIL, "old-password-hash", "테스트");

    when(emailVerificationService.findPasswordResetEmail(RESET_TOKEN)).thenReturn(EMAIL);

    when(memberRepository.findByEmailAndProviderForUpdate(EMAIL, MemberProvider.LOCAL))
        .thenReturn(Optional.of(member));

    when(passwordEncoder.encode(NEW_PASSWORD)).thenReturn("new-password-hash");

    when(memberRepository.updatePassword(
            eq(member.getId()), eq("new-password-hash"), any(LocalDateTime.class)))
        .thenReturn(1);

    // When
    passwordResetService.resetPassword(RESET_TOKEN, NEW_PASSWORD);

    // Then
    verify(emailVerificationService).consumePasswordResetToken(EMAIL, RESET_TOKEN);

    verify(memberRepository)
        .updatePassword(eq(member.getId()), eq("new-password-hash"), any(LocalDateTime.class));

    verify(loginAttemptService).resetFailures(EMAIL);
  }

  @Test
  @DisplayName("기존 비밀번호와 동일하면 변경하지 않는다")
  void rejectsSamePassword() {
    // Given
    Member member = Member.createLocal(EMAIL, "old-password-hash", "테스트");

    when(emailVerificationService.findPasswordResetEmail(RESET_TOKEN)).thenReturn(EMAIL);

    when(memberRepository.findByEmailAndProviderForUpdate(EMAIL, MemberProvider.LOCAL))
        .thenReturn(Optional.of(member));

    when(passwordEncoder.matches(NEW_PASSWORD, member.getPassword())).thenReturn(true);

    // When
    InvalidRequestException exception =
        assertThrows(
            InvalidRequestException.class,
            () -> passwordResetService.resetPassword(RESET_TOKEN, NEW_PASSWORD));

    // Then
    assertEquals("기존 비밀번호와 다른 비밀번호를 입력해 주세요.", exception.getMessage());

    verify(emailVerificationService, never()).consumePasswordResetToken(EMAIL, RESET_TOKEN);

    verify(loginAttemptService, never()).resetFailures(EMAIL);
  }

  @Test
  @DisplayName("만료되거나 유효하지 않은 토큰은 거부한다")
  void rejectsInvalidResetToken() {
    // Given
    when(emailVerificationService.findPasswordResetEmail(RESET_TOKEN))
        .thenThrow(new InvalidEmailVerificationTokenException());

    // When
    InvalidEmailVerificationTokenException exception =
        assertThrows(
            InvalidEmailVerificationTokenException.class,
            () -> passwordResetService.resetPassword(RESET_TOKEN, NEW_PASSWORD));

    // Then
    assertEquals(MemberErrorCode.EMAIL_VERIFICATION_TOKEN_INVALID, exception.getErrorCode());

    verify(loginAttemptService, never()).resetFailures(EMAIL);
  }

  @Test
  @DisplayName("탈퇴한 LOCAL 회원은 비밀번호를 재설정할 수 없다")
  void rejectsInactiveMember() {
    // Given
    when(emailVerificationService.findPasswordResetEmail(RESET_TOKEN)).thenReturn(EMAIL);

    when(memberRepository.findByEmailAndProviderForUpdate(EMAIL, MemberProvider.LOCAL))
        .thenReturn(Optional.empty());

    // When
    assertThrows(
        InvalidEmailVerificationTokenException.class,
        () -> passwordResetService.resetPassword(RESET_TOKEN, NEW_PASSWORD));

    // Then
    verify(emailVerificationService, never()).consumePasswordResetToken(EMAIL, RESET_TOKEN);
  }

  @Test
  @DisplayName("금칙 비밀번호는 변경하지 않는다")
  void rejectsBlockedPassword() {
    // Given
    when(passwordBlocklistRepository.existsByWordAndMatchTypeAndEnabledTrue(
            NEW_PASSWORD, BlocklistMatchType.EXACT))
        .thenReturn(true);

    // When
    assertThrows(
        InvalidRequestException.class,
        () -> passwordResetService.resetPassword(RESET_TOKEN, NEW_PASSWORD));

    // Then
    verify(emailVerificationService, never()).findPasswordResetEmail(RESET_TOKEN);
  }

  @Test
  @DisplayName("활성 LOCAL 회원에게만 인증번호를 발송한다")
  void sendsVerificationForActiveLocalMember() {
    // Given
    when(memberRepository.existsByEmailAndProviderAndActiveTrue(EMAIL, MemberProvider.LOCAL))
        .thenReturn(true);

    // When
    passwordResetService.requestVerificationCode(EMAIL);

    // Then
    verify(emailVerificationService).issueCode(EMAIL, EmailVerificationPurpose.PASSWORD_RESET);
  }

  @Test
  @DisplayName("재설정 대상이 아니면 인증번호 없이 발송 제한만 처리한다")
  void skipsVerificationForUnknownMember() {
    // When
    passwordResetService.requestVerificationCode(EMAIL);

    // Then
    verify(emailVerificationService).recordSkippedPasswordResetRequest(EMAIL);

    verify(emailVerificationService, never())
        .issueCode(EMAIL, EmailVerificationPurpose.PASSWORD_RESET);
  }
}
