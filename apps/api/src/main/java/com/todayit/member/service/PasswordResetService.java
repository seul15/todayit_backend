package com.todayit.member.service;

import com.todayit.common.auth.service.LoginAttemptService;
import com.todayit.common.exception.InvalidRequestException;
import com.todayit.member.entity.BlocklistMatchType;
import com.todayit.member.entity.EmailVerificationPurpose;
import com.todayit.member.entity.Member;
import com.todayit.member.entity.MemberProvider;
import com.todayit.member.exception.InvalidEmailVerificationTokenException;
import com.todayit.member.repository.MemberRepository;
import com.todayit.member.repository.PasswordBlocklistRepository;
import com.todayit.member.util.EmailNormalizer;
import com.todayit.member.util.PasswordValidator;
import java.time.LocalDateTime;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** LOCAL 회원의 비밀번호 재설정을 처리합니다. */
@Service
public class PasswordResetService {

  private final MemberRepository memberRepository;
  private final PasswordBlocklistRepository passwordBlocklistRepository;
  private final EmailVerificationService emailVerificationService;
  private final PasswordEncoder passwordEncoder;
  private final LoginAttemptService loginAttemptService;

  /**
   * 비밀번호 재설정에 필요한 기존 서비스를 주입받습니다.
   *
   * @param memberRepository 회원 Repository
   * @param passwordBlocklistRepository 비밀번호 금칙어 Repository
   * @param emailVerificationService 이메일 인증 Service
   * @param passwordEncoder 비밀번호 암호화 도구
   * @param loginAttemptService 로그인 실패 횟수 관리 Service
   */
  public PasswordResetService(
      MemberRepository memberRepository,
      PasswordBlocklistRepository passwordBlocklistRepository,
      EmailVerificationService emailVerificationService,
      PasswordEncoder passwordEncoder,
      LoginAttemptService loginAttemptService) {

    this.memberRepository = memberRepository;
    this.passwordBlocklistRepository = passwordBlocklistRepository;
    this.emailVerificationService = emailVerificationService;
    this.passwordEncoder = passwordEncoder;
    this.loginAttemptService = loginAttemptService;
  }

  /**
   * 재설정 대상 회원에게 이메일 인증번호를 발송합니다.
   *
   * <p>대상이 아닌 이메일도 발송 제한을 동일하게 적용하고, 인증번호는 발급하지 않습니다.
   *
   * @param email 인증번호를 요청한 이메일
   */
  @Transactional(readOnly = true)
  public void requestVerificationCode(String email) {
    String normalizedEmail = EmailNormalizer.normalize(email);

    boolean eligible =
        memberRepository.existsByEmailAndProviderAndActiveTrue(
            normalizedEmail, MemberProvider.LOCAL);

    if (!eligible) {
      emailVerificationService.recordSkippedPasswordResetRequest(normalizedEmail);
      return;
    }

    emailVerificationService.issueCode(normalizedEmail, EmailVerificationPurpose.PASSWORD_RESET);
  }

  /**
   * 인증된 LOCAL 회원의 비밀번호를 재설정합니다.
   *
   * <p>토큰은 한 번만 사용할 수 있으며, 재설정 성공 시 로그인 실패 횟수를 초기화합니다. 기존 로그인 세션은 유지합니다.
   *
   * @param resetToken 인증 완료 토큰
   * @param newPassword 변경할 새 비밀번호
   * @throws InvalidRequestException 비밀번호 정책에 맞지 않는 경우
   * @throws InvalidEmailVerificationTokenException 인증 정보가 유효하지 않은 경우
   */
  @Transactional
  public void resetPassword(String resetToken, String newPassword) {

    // 회원가입과 동일한 비밀번호 형식 검증
    PasswordValidator.validate(newPassword);

    // 기존 비밀번호 금칙어 검사
    if (passwordBlocklistRepository.existsByWordAndMatchTypeAndEnabledTrue(
        newPassword, BlocklistMatchType.EXACT)) {
      throw new InvalidRequestException("쉽게 추측되거나 유출된 비밀번호입니다. 다른 비밀번호를 입력해 주세요.");
    }

    // resetToken에 연결된 이메일 확인
    String email = emailVerificationService.findPasswordResetEmail(resetToken);

    // 비밀번호 변경 대상 회원 행을 잠금
    Member member =
        memberRepository
            .findByEmailAndProviderForUpdate(email, MemberProvider.LOCAL)
            .filter(Member::isActive)
            .orElseThrow(InvalidEmailVerificationTokenException::new);

    // 기존 비밀번호와 동일한 값은 거부
    if (passwordEncoder.matches(newPassword, member.getPassword())) {
      throw new InvalidRequestException("기존 비밀번호와 다른 비밀번호를 입력해 주세요.");
    }

    // 현재 유효한 resetToken을 한 번만 소비
    emailVerificationService.consumePasswordResetToken(email, resetToken);

    // 새 비밀번호를 기존 BCrypt 방식으로 암호화
    String encodedPassword = passwordEncoder.encode(newPassword);

    // 회원 비밀번호 UPDATE
    int updated =
        memberRepository.updatePassword(member.getId(), encodedPassword, LocalDateTime.now());

    if (updated != 1) {
      throw new InvalidEmailVerificationTokenException();
    }

    // 기존 로그인 실패 횟수 삭제 및 잠금 해제
    loginAttemptService.resetFailures(email);
  }
}
