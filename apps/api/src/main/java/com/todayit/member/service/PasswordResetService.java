package com.todayit.member.service;

import com.todayit.common.auth.service.LoginAttemptService;
import com.todayit.common.exception.BusinessException;
import com.todayit.common.exception.InvalidRequestException;
import com.todayit.member.entity.BlocklistMatchType;
import com.todayit.member.entity.EmailVerificationPurpose;
import com.todayit.member.entity.Member;
import com.todayit.member.entity.MemberProvider;
import com.todayit.member.exception.EmailVerificationResendTooSoonException;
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
   * 비밀번호 재설정 인증번호 발송 요청을 처리합니다.
   *
   * <p>활성 LOCAL 회원에게만 기존 이메일 인증 서비스를 통해 인증번호를 발송합니다. 재설정 대상이 아닌 이메일도 동일한 발송 제한을 적용하지만, 인증번호를 발급하거나
   * 이메일을 보내지 않습니다. 이를 통해 응답만으로 계정 존재 여부를 구분하기 어렵게 합니다.
   *
   * <p>이 메서드는 외부 이메일 발송이 포함되므로 DB 트랜잭션을 사용하지 않습니다.
   *
   * @param email 인증번호 발송을 요청한 이메일
   * @throws EmailVerificationResendTooSoonException 재발송 대기 시간이 지나지 않은 경우
   * @throws BusinessException 발송 횟수를 초과하거나 이메일 발송에 실패한 경우
   */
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
   * 이메일 인증을 완료한 LOCAL 회원의 비밀번호를 재설정합니다.
   *
   * <p>기존 회원가입과 동일한 비밀번호 정책 및 금칙어 검증을 수행합니다. 인증 토큰에 연결된 회원 행을 잠근 뒤 현재 비밀번호와 비교하고, 유효한 재설정 토큰을 원자적으로
   * 한 번만 소비합니다.
   *
   * <p>새 비밀번호는 BCrypt로 암호화해 저장하고 로그인 실패 횟수를 초기화합니다. 기존 로그인 세션은 유지하며 새 로그인 토큰을 발급하지 않습니다.
   *
   * <p>Redis 오류로 DB 트랜잭션이 롤백되더라도 이미 소비한 재설정 토큰은 복구하지 않습니다. 이 경우 이메일 인증을 다시 진행해야 합니다.
   *
   * @param resetToken PASSWORD_RESET 목적으로 발급한 30분 유효 토큰
   * @param newPassword 변경할 새 비밀번호
   * @throws InvalidRequestException 비밀번호 정책 위반, 금칙어 또는 기존 비밀번호와 동일한 경우
   * @throws InvalidEmailVerificationTokenException 토큰이 무효하거나 회원이 비활성 상태인 경우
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
