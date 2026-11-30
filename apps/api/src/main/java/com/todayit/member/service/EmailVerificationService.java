package com.todayit.member.service;

import com.todayit.common.exception.BusinessException;
import com.todayit.member.client.external.ResendEmailClient;
import com.todayit.member.entity.EmailVerificationPurpose;
import com.todayit.member.exception.EmailVerificationCodeExpiredException;
import com.todayit.member.exception.EmailVerificationResendTooSoonException;
import com.todayit.member.exception.InvalidEmailVerificationCodeException;
import com.todayit.member.exception.InvalidEmailVerificationTokenException;
import com.todayit.member.exception.MemberErrorCode;
import com.todayit.member.service.model.EmailVerificationConfirmResult;
import com.todayit.member.util.EmailNormalizer;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Service;

/** 이메일 인증번호와 목적별 인증 완료 토큰의 발급·검증·무효화를 관리합니다. */
@Service
public class EmailVerificationService {
  // 실제 인증번호를 저장하는 Redis Key prefix
  private static final String CODE_KEY_PREFIX = "auth:email-verification:code:";
  // 인증번호 재발송 제한을 저장하는 Redis Key prefix
  private static final String RESEND_KEY_PREFIX = "auth:email-verification:resend:";
  // 인증번호 입력 실패 횟수를 저장하는 Redis Key prefix
  private static final String ATTEMPT_KEY_PREFIX = "auth:email-verification:attempt:";
  // 이메일 인증 완료 토큰을 저장하는 Redis Key prefix
  private static final String TOKEN_KEY_PREFIX = "auth:email-verification:token:";
  private static final String SEND_COUNT_KEY_PREFIX = "auth:email-verification:send-count:";
  private static final String SEND_BLOCK_KEY_PREFIX = "auth:email-verification:send-block:";
  // 이메일별 최신 비밀번호 재설정 토큰을 가리키는 Redis Key prefix
  private static final String RESET_TOKEN_KEY_PREFIX = "auth:email-verification:reset-token:";

  /**
   * 인증번호 조회와 삭제를 원자적으로 처리하는 Redis Lua 스크립트 동시에 여러 인증 요청이 들어와도 동일한 인증번호가 중복 사용되지 않도록 함 KEYS[1]은 인증번호
   * Redis 키, ARGV[1]은 사용자가 입력한 인증번호 인증번호가 일치하여 삭제에 성공하면 1, 그렇지 않으면 0을 반환
   */
  private static final RedisScript<Long> CONSUME_CODE_SCRIPT =
      RedisScript.of(
          """
                          if redis.call('GET',KEYS[1]) == ARGV[1] then
                            return redis.call('DEL',KEYS[1])
                          end
                          return 0
                          """,
          Long.class);

  /**
   * 인증메일 발송 제한을 원자적으로 검사합니다.
   *
   * <p>KEYS[1]: 10분 발송 횟수 KEYS[2]: 30분 발송 차단 KEYS[3]: 1분 재발송 제한
   *
   * <p>ARGV[1]: 집계 시간(ms) ARGV[2]: 최대 발송 횟수 ARGV[3]: 차단 시간(ms) ARGV[4]: 재발송 제한 시간(ms) ARGV[5]: 1분
   * 제한 검사 여부(1: 검사, 0: 생략)
   *
   * <p>-1: 30분 제한, -2: 1분 제한 양수: 허용된 발송 횟수
   */
  private static final RedisScript<Long> SEND_LIMIT_SCRIPT =
      RedisScript.of(
          """
                  -- 30분 발송 제한을 가장 먼저 확인
                  if redis.call('EXISTS', KEYS[2]) == 1 then
                    return -1
                  end

                  -- 일반 재발송일 때만 1분 제한 확인
                  if ARGV[5] == '1'
                      and redis.call('EXISTS', KEYS[3]) == 1 then
                    return -2
                  end

                  -- 발송 시도 횟수 증가
                  local count = redis.call('INCR', KEYS[1])

                  -- 첫 시도에서만 10분 집계 시간 설정
                  if count == 1 then
                    redis.call('PEXPIRE', KEYS[1], tonumber(ARGV[1]))
                  end

                  -- 5회 한도 도달 시 30분 제한 시작
                  if count >= tonumber(ARGV[2]) then
                    redis.call('SET', KEYS[2], '1', 'PX', tonumber(ARGV[3]))
                  end

                  -- 허용된 발송에 대해서만 1분 재발송 제한 설정
                  redis.call('SET', KEYS[3], '1', 'PX', tonumber(ARGV[4]))

                  return count
                  """,
          Long.class);

  /**
   * 새 재설정 토큰을 발급하면서 이전 토큰을 무효화합니다.
   *
   * <p>KEYS[1]: 이메일별 최신 토큰 키 KEYS[2]: 새 토큰 정보 키 ARGV[1]: 토큰 정보 키 접두사 ARGV[2]: 인증 목적과 이메일 ARGV[3]:
   * 유효시간(ms) ARGV[4]: 새 토큰
   */
  private static final RedisScript<Long> REPLACE_RESET_TOKEN_SCRIPT =
      RedisScript.of(
          """
                  local previous = redis.call('GET', KEYS[1])

                  if previous then
                    redis.call('DEL', ARGV[1] .. previous)
                  end

                  redis.call('SET', KEYS[2], ARGV[2], 'PX', ARGV[3])
                  redis.call('SET', KEYS[1], ARGV[4], 'PX', ARGV[3])

                  return 1
                  """,
          Long.class);

  /**
   * 인증 목적과 최신 토큰을 검증한 후 한 번만 소비합니다.
   *
   * <p>KEYS[1]: 이메일별 최신 토큰 키 KEYS[2]: 토큰 정보 키 ARGV[1]: 사용자가 제출한 토큰 ARGV[2]: 인증 목적과 이메일
   */
  private static final RedisScript<Long> CONSUME_RESET_TOKEN_SCRIPT =
      RedisScript.of(
          """
                  if redis.call('GET', KEYS[1]) ~= ARGV[1] then
                    return 0
                  end

                  if redis.call('GET', KEYS[2]) ~= ARGV[2] then
                    return 0
                  end

                  redis.call('DEL', KEYS[1], KEYS[2])
                  return 1
                  """,
          Long.class);

  private final StringRedisTemplate redisTemplate;
  private final SecureRandom secureRandom = new SecureRandom();
  private final ResendEmailClient resendEmailClient;
  private final Duration codeTtl;
  private final Duration resendCooldown;
  private final long maxFailureCount;
  private final Duration verificationTokenTtl;
  private final Duration sendWindow;
  private final int maxSendCount;
  private final Duration sendBlockDuration;

  /**
   * 이메일 인증 상태 저장소, 이메일 발송 Client와 인증 정책 설정값을 받습니다.
   *
   * @param redisTemplate 문자열 기반 Redis 접근 객체
   * @param resendEmailClient Resend 이메일 발송 Client
   * @param codeTtl 인증번호 유효 시간
   * @param resendCooldown 인증번호 재발송 대기 시간
   * @param maxFailureCount 인증번호 입력 최대 실패 횟수
   * @param verificationTokenTtl 이메일 인증 완료 토큰 유효 시간
   * @param sendWindow 이메일 발송 횟수 집계 시간
   * @param maxSendCount 집계 시간 내 최대 이메일 발송 횟수
   * @param sendBlockDuration 발송 한도 초과 시 차단 시간
   */
  public EmailVerificationService(
      StringRedisTemplate redisTemplate,
      ResendEmailClient resendEmailClient,
      @Value("${todayit.email.verification.code-ttl}") Duration codeTtl,
      @Value("${todayit.email.verification.resend-cooldown}") Duration resendCooldown,
      @Value("${todayit.email.verification.max-failure-count}") long maxFailureCount,
      @Value("${todayit.email.verification.verification-token-ttl}") Duration verificationTokenTtl,
      @Value("${todayit.email.verification.send-window}") Duration sendWindow,
      @Value("${todayit.email.verification.max-send-count}") int maxSendCount,
      @Value("${todayit.email.verification.send-block-duration}") Duration sendBlockDuration) {

    this.redisTemplate = redisTemplate;
    this.resendEmailClient = resendEmailClient;
    this.codeTtl = codeTtl;
    this.resendCooldown = resendCooldown;
    this.maxFailureCount = maxFailureCount;
    this.verificationTokenTtl = verificationTokenTtl;
    this.sendWindow = sendWindow;
    this.maxSendCount = maxSendCount;
    this.sendBlockDuration = sendBlockDuration;
  }

  /**
   * 이메일 인증번호를 생성하고 Redis에 저장합니다.
   *
   * @param email 인증할 이메일
   * @param purpose 인증 목적
   * @return 생성된 6자리 인증번호
   * @throws EmailVerificationResendTooSoonException 재발송 대기 시간이 지나지 않은 경우
   * @throws BusinessException 인증 이메일 발송에 실패한 경우
   */
  public String issueCode(String email, EmailVerificationPurpose purpose) {
    String normalizedEmail = EmailNormalizer.normalize(email);
    String keySuffix = createKeySuffix(email, purpose);

    // 정규화한 이메일을 기준으로 발송 제한 확인
    recordEmailSendAttempt(normalizedEmail, keySuffix, true);

    // 인증번호 생성, 저장 및 실패 횟수 초기화
    String verificationCode = createAndStoreVerificationCode(keySuffix);

    sendVerificationEmail(normalizedEmail, verificationCode, keySuffix);

    return verificationCode;
  }

  /**
   * 입력한 이메일 인증번호를 확인합니다.
   *
   * @param email 인증할 이메일
   * @param purpose 인증 목적
   * @param verificationCode 사용자가 입력한 인증번호
   * @return 인증 성공 또는 새 인증번호 재발급 결과
   * @throws EmailVerificationCodeExpiredException 저장된 인증번호가 존재하지 않는 경우
   * @throws InvalidEmailVerificationCodeException 인증번호가 틀렸고 실패 횟수가 최대 허용 횟수 미만인 경우
   */
  public EmailVerificationConfirmResult confirmCode(
      String email, EmailVerificationPurpose purpose, String verificationCode) {
    String normalizedEmail = EmailNormalizer.normalize(email);
    String keySuffix = createKeySuffix(normalizedEmail, purpose);

    String codeKey = CODE_KEY_PREFIX + keySuffix;

    String storedCode = redisTemplate.opsForValue().get(codeKey);

    // Key가 없으면 인증번호가 발급되지 않았거나 설정된 유효 시간이 지난 것으로 처리한다.
    if (storedCode == null) {
      throw new EmailVerificationCodeExpiredException();
    }

    // 인증번호가 일치하면 일회성 인증 완료 토큰을 발급하고 기존 인증 상태를 정리한다.
    if (storedCode.equals(verificationCode)) {
      // 인증번호 확인과 삭제를 원자적으로 실행하여 동시에 들어온 중복 인증 요청을 방지
      Long consumed =
          redisTemplate.execute(CONSUME_CODE_SCRIPT, List.of(codeKey), verificationCode);

      // 다른 요청이 먼저 인증번호를 사용했거나 이미 삭제된 경우 인증 실패 처리
      if (!Long.valueOf(1L).equals(consumed)) {
        throw new EmailVerificationCodeExpiredException();
      }

      // 인증 성공 시
      String verificationToken = completeVerification(normalizedEmail, purpose);

      return EmailVerificationConfirmResult.verified(verificationToken);
    }

    // 인증번호 불일치 시
    return handleVerificationFailure(normalizedEmail, keySuffix);
  }

  /**
   * 이메일 인증 완료 토큰의 이메일과 인증 목적을 검증합니다.
   *
   * @param email 검증할 이메일
   * @param purpose 인증 목적
   * @param verificationToken 이메일 인증 완료 토큰
   * @throws InvalidEmailVerificationTokenException 토큰이 없거나 인증 정보가 일치하지 않는 경우
   */
  public void validateVerificationToken(
      String email, EmailVerificationPurpose purpose, String verificationToken) {

    String tokenKey = TOKEN_KEY_PREFIX + verificationToken;

    String storedVerification = redisTemplate.opsForValue().get(tokenKey);

    String expectedVerification = createKeySuffix(email, purpose);

    // Redis Key가 만료됐거나 토큰에 저장된 이메일·목적이 다르면 사용할 수 없다.
    if (!expectedVerification.equals(storedVerification)) {
      throw new InvalidEmailVerificationTokenException();
    }
  }

  /**
   * 사용이 완료된 이메일 인증 토큰을 무효화합니다.
   *
   * @param verificationToken 무효화할 이메일 인증 완료 토큰
   */
  public void invalidateVerificationToken(String verificationToken) {
    redisTemplate.delete(TOKEN_KEY_PREFIX + verificationToken);
  }

  private EmailVerificationConfirmResult handleVerificationFailure(String email, String keySuffix) {

    String attemptKey = ATTEMPT_KEY_PREFIX + keySuffix;

    // Redis increment를 사용해 현재 실패 횟수를 증가시킨다.
    Long failureCount = redisTemplate.opsForValue().increment(attemptKey);

    // 인증번호가 만료된 뒤 실패 횟수만 남지 않도록 동일한 유효시간을 설정한다.
    redisTemplate.expire(attemptKey, codeTtl);

    // 최대 실패 횟수 도달
    if (failureCount != null && failureCount >= maxFailureCount) {
      // 최대 실패 횟수에 도달한 기존 인증번호는 자동 재발급 가능 여부와 관계없이 무효화
      redisTemplate.delete(CODE_KEY_PREFIX + keySuffix);

      // 발송 제한 중이면 새 인증번호를 발급하지 않음
      recordEmailSendAttempt(email, keySuffix, false);

      String reissuedVerificationCode = createAndStoreVerificationCode(keySuffix);

      // 이메일 전송
      sendVerificationEmail(email, reissuedVerificationCode, keySuffix);

      // 새 번호는 HTTP 응답용이 아니라 이후 메일 전송 계층으로 전달하기 위한 내부 결과다.
      return EmailVerificationConfirmResult.reissued();
    }

    long currentFailureCount = failureCount == null ? 1L : failureCount;

    throw new InvalidEmailVerificationCodeException(currentFailureCount, maxFailureCount);
  }

  private String createAndStoreVerificationCode(String keySuffix) {

    // 앞자리가 0이어도 항상 6자리를 유지하기 위해 문자열로 생성한다.
    String verificationCode = String.format("%06d", secureRandom.nextInt(1_000_000));

    String codeKey = CODE_KEY_PREFIX + keySuffix;

    // 동일한 Key에 저장하므로 재발급 시 이전 인증번호는 자동으로 무효화된다.
    redisTemplate.opsForValue().set(codeKey, verificationCode, codeTtl);

    String attemptKey = ATTEMPT_KEY_PREFIX + keySuffix;

    // 새 인증번호가 발급되면 이전 인증번호의 실패 횟수 초기화
    redisTemplate.delete(attemptKey);

    return verificationCode;
  }

  /**
   * 인증 목적에 맞는 이메일 인증 완료 토큰을 발급합니다.
   *
   * <p>SIGNUP은 기존 Redis 저장 방식을 그대로 사용합니다. PASSWORD_RESET은 Lua 스크립트로 이전 재설정 토큰을 무효화하고 이메일별 최신 토큰 하나만
   * 유지합니다.
   *
   * <p>새 인증번호 발송만으로 기존 resetToken을 무효화하지 않으며, 새로운 인증번호 확인이 완료됐을 때 기존 토큰을 교체합니다.
   *
   * @param email 인증이 완료된 이메일
   * @param purpose 이메일 인증 목적
   * @return 30분 동안 유효한 인증 완료 토큰
   * @throws IllegalStateException 재설정 토큰 발급 결과를 확인하지 못한 경우
   */
  private String completeVerification(String email, EmailVerificationPurpose purpose) {

    String keySuffix = createKeySuffix(email, purpose);
    String verificationToken = generateVerificationToken();
    String tokenKey = TOKEN_KEY_PREFIX + verificationToken;

    if (purpose == EmailVerificationPurpose.PASSWORD_RESET) {
      String resetTokenKey = RESET_TOKEN_KEY_PREFIX + EmailNormalizer.normalize(email);

      Long result =
          redisTemplate.execute(
              REPLACE_RESET_TOKEN_SCRIPT,
              List.of(resetTokenKey, tokenKey),
              TOKEN_KEY_PREFIX,
              keySuffix,
              String.valueOf(verificationTokenTtl.toMillis()),
              verificationToken);

      if (!Long.valueOf(1L).equals(result)) {
        throw new IllegalStateException("비밀번호 재설정 토큰을 발급할 수 없습니다.");
      }
    } else {
      // 회원가입 인증 토큰은 기존 저장 방식 유지
      redisTemplate.opsForValue().set(tokenKey, keySuffix, verificationTokenTtl);
    }

    redisTemplate.delete(ATTEMPT_KEY_PREFIX + keySuffix);
    redisTemplate.delete(RESEND_KEY_PREFIX + keySuffix);

    return verificationToken;
  }

  private String createKeySuffix(String email, EmailVerificationPurpose purpose) {
    // 이메일 대소문자가 달라도 동일한 Redis Key 사용
    return purpose.name() + ":" + EmailNormalizer.normalize(email);
  }

  /**
   * 이메일 인증 완료 여부를 증명할 임의의 토큰을 생성합니다.
   *
   * @return URL-safe Base64 형식의 인증 토큰
   */
  private String generateVerificationToken() {
    byte[] tokenBytes = new byte[32];

    secureRandom.nextBytes(tokenBytes);
    // URL이나 JSON으로 전달하기 편하도록 padding 없는 URL-safe Base64를 사용한다.
    return Base64.getUrlEncoder().withoutPadding().encodeToString(tokenBytes);
  }

  /**
   * 인증번호 유효 시간을 초 단위로 반환합니다.
   *
   * @return 인증번호 유효 시간(초)
   */
  public long getCodeExpirationSeconds() {
    return codeTtl.toSeconds();
  }

  /**
   * 인증번호 재발급 대기 시간을 초 단위로 반환합니다.
   *
   * @return 재발급 대기 시간(초)
   */
  public long getResendCooldownSeconds() {
    return resendCooldown.toSeconds();
  }

  /**
   * 이메일 인증 완료 토큰의 유효 시간을 초 단위로 반환합니다.
   *
   * @return 인증 완료 토큰 유효 시간(초)
   */
  public long getVerificationTokenExpirationSeconds() {
    return verificationTokenTtl.toSeconds();
  }

  /**
   * 인증번호 입력 최대 실패 횟수를 반환합니다.
   *
   * @return 인증번호 입력 최대 실패 횟수
   */
  public long getMaxFailureCount() {
    return maxFailureCount;
  }

  private void sendVerificationEmail(String email, String verificationCode, String keySuffix) {

    try {
      resendEmailClient.sendVerificationCode(email, verificationCode);
    } catch (RuntimeException exception) {
      // 이메일이 실제로 전달되지 않았다면 바로 다시 요청할 수 있도록 인증 상태 제거
      redisTemplate.delete(CODE_KEY_PREFIX + keySuffix);
      redisTemplate.delete(ATTEMPT_KEY_PREFIX + keySuffix);
      redisTemplate.delete(RESEND_KEY_PREFIX + keySuffix);

      throw new BusinessException(MemberErrorCode.EMAIL_DELIVERY_FAILED);
    }
  }

  /**
   * 이메일 인증메일 발송 가능 여부를 확인하고 발송 시도를 집계합니다.
   *
   * @param email 발송 대상 이메일
   * @param keySuffix 인증 목적과 이메일을 결합한 Redis 키
   * @param checkCooldown 재발송 대기 시간 검사 여부
   */
  private void recordEmailSendAttempt(String email, String keySuffix, boolean checkCooldown) {
    String normalizedEmail = EmailNormalizer.normalize(email);

    String countKey = SEND_COUNT_KEY_PREFIX + normalizedEmail;
    String blockKey = SEND_BLOCK_KEY_PREFIX + normalizedEmail;
    String resendKey = RESEND_KEY_PREFIX + keySuffix;

    Long result =
        redisTemplate.execute(
            SEND_LIMIT_SCRIPT,
            List.of(countKey, blockKey, resendKey),
            String.valueOf(sendWindow.toMillis()),
            String.valueOf(maxSendCount),
            String.valueOf(sendBlockDuration.toMillis()),
            String.valueOf(resendCooldown.toMillis()),
            checkCooldown ? "1" : "0");

    if (result == null) {
      throw new IllegalStateException("이메일 발송 제한 정보를 확인할 수 없습니다.");
    }

    // 30분 제한을 1분 재발송 제한보다 우선 처리
    if (result == -1L) {
      throw new BusinessException(MemberErrorCode.EMAIL_VERIFICATION_SEND_LIMIT_EXCEEDED);
    }

    if (result == -2L) {
      throw new EmailVerificationResendTooSoonException();
    }
  }

  /**
   * 비밀번호 재설정 대상이 아닌 이메일의 발송 요청을 집계합니다.
   *
   * <p>등록된 회원과 동일한 Redis 발송 횟수·재발송 제한을 적용합니다. 다만 인증번호는 생성하지 않으며 이메일도 발송하지 않습니다.
   *
   * @param email 재설정 인증번호를 요청한 이메일
   * @throws EmailVerificationResendTooSoonException 1분 재발송 제한에 해당하는 경우
   * @throws BusinessException 10분 발송 횟수 한도를 초과한 경우
   */
  public void recordSkippedPasswordResetRequest(String email) {
    String normalizedEmail = EmailNormalizer.normalize(email);
    String keySuffix = createKeySuffix(normalizedEmail, EmailVerificationPurpose.PASSWORD_RESET);

    recordEmailSendAttempt(normalizedEmail, keySuffix, true);
  }

  /**
   * 재설정 토큰에 연결된 이메일을 조회합니다.
   *
   * <p>SIGNUP 토큰은 사용할 수 없습니다.
   *
   * @param resetToken 비밀번호 재설정 토큰
   * @return 인증된 이메일
   * @throws InvalidEmailVerificationTokenException 토큰이 유효하지 않은 경우
   */
  public String findPasswordResetEmail(String resetToken) {
    if (resetToken == null || resetToken.isBlank()) {
      throw new InvalidEmailVerificationTokenException();
    }

    String storedVerification = redisTemplate.opsForValue().get(TOKEN_KEY_PREFIX + resetToken);

    String purposePrefix = EmailVerificationPurpose.PASSWORD_RESET.name() + ":";

    if (storedVerification == null
        || !storedVerification.startsWith(purposePrefix)
        || storedVerification.length() <= purposePrefix.length()) {
      throw new InvalidEmailVerificationTokenException();
    }

    return storedVerification.substring(purposePrefix.length());
  }

  /**
   * 비밀번호 재설정 토큰을 원자적으로 검증하고 소비합니다.
   *
   * <p>Redis Lua 스크립트에서 제출한 토큰이 해당 이메일의 최신 토큰인지, 저장된 인증 목적이 PASSWORD_RESET인지 확인합니다.
   *
   * <p>검증에 성공하면 이메일별 최신 토큰 키와 토큰 정보 키를 함께 삭제합니다. 다른 요청에서 이미 소비했거나 새 토큰으로 교체된 경우에는 실패합니다.
   *
   * @param email 토큰으로 인증한 이메일
   * @param resetToken 소비할 재설정 토큰
   * @throws InvalidEmailVerificationTokenException 토큰이 만료·교체·사용되었거나 목적이 다른 경우
   */
  public void consumePasswordResetToken(String email, String resetToken) {

    String normalizedEmail = EmailNormalizer.normalize(email);

    String resetTokenKey = RESET_TOKEN_KEY_PREFIX + normalizedEmail;

    String tokenKey = TOKEN_KEY_PREFIX + resetToken;

    String expectedVerification =
        createKeySuffix(normalizedEmail, EmailVerificationPurpose.PASSWORD_RESET);

    Long consumed =
        redisTemplate.execute(
            CONSUME_RESET_TOKEN_SCRIPT,
            List.of(resetTokenKey, tokenKey),
            resetToken,
            expectedVerification);

    if (!Long.valueOf(1L).equals(consumed)) {
      throw new InvalidEmailVerificationTokenException();
    }
  }
}
