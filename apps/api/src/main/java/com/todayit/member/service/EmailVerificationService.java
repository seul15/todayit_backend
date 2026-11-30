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
import java.util.UUID;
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
  // 이메일 인증번호 발급 작업 중복 실행 방지
  private static final String PENDING_KEY_PREFIX = "auth:email-verification:pending:";

  // 이메일 제공자 호출 중 서버가 중단되더라도 발급 상태가 영구히 남지 않도록 제한
  private static final Duration PENDING_ISSUE_TTL = Duration.ofMinutes(2);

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

-- 재발송 제한은 발급 요청 식별자와 분리하여 관리
redis.call('SET', KEYS[3], '1', 'PX', tonumber(ARGV[4]))

                  return count
                  """,
          Long.class);

  /**
   * 발송 성공 후 인증번호를 원자적으로 활성화합니다.
   *
   * <p>1분 재발송 제한과 무관하게 발급 진행 중 요청 식별자를 검증합니다.
   *
   * <p>KEYS[1]: 인증번호 Key KEYS[2]: 입력 실패 횟수 Key KEYS[3]: 발급 진행 중 Key
   *
   * <p>ARGV[1]: 새 인증번호 ARGV[2]: 인증번호 유효시간(ms) ARGV[3]: 발급 요청 식별자
   *
   * <p>반환값: 1(성공), 0(유효하지 않은 발급 요청)
   */
  private static final RedisScript<Long> ACTIVATE_SENT_CODE_SCRIPT =
      RedisScript.of(
          """
                  if redis.call('GET', KEYS[3]) ~= ARGV[3] then
                    return 0
                  end

                  redis.call('SET', KEYS[1], ARGV[1], 'PX', tonumber(ARGV[2]))
                  redis.call('DEL', KEYS[2], KEYS[3])

                  return 1
                  """,
          Long.class);

  /**
   * 이메일 발송 실패 시 해당 요청의 발급 상태와 재발송 제한을 정리합니다.
   *
   * <p>KEYS[1]: 발급 진행 중 Key KEYS[2]: 재발송 제한 Key
   *
   * <p>ARGV[1]: 발급 요청 식별자
   *
   * <p>다른 요청의 발급 상태는 변경하지 않습니다.
   */
  private static final RedisScript<Long> RELEASE_RESEND_SCRIPT =
      RedisScript.of(
          """
                  if redis.call('GET', KEYS[1]) ~= ARGV[1] then
                    return 0
                  end

                  redis.call('DEL', KEYS[1], KEYS[2])
                  return 1
                  """,
          Long.class);

  /**
   * 발급 처리 종료 시 현재 요청의 진행 상태만 해제합니다.
   *
   * <p>KEYS[1]: 발급 진행 중 Key ARGV[1]: 발급 요청 식별자
   */
  private static final RedisScript<Long> RELEASE_PENDING_SCRIPT =
      RedisScript.of(
          """
                  if redis.call('GET', KEYS[1]) == ARGV[1] then
                    return redis.call('DEL', KEYS[1])
                  end

                  return 0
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
   * 인증번호 검증과 입력 실패 횟수 변경을 원자적으로 처리합니다.
   *
   * <p>KEYS[1]: 인증번호 Key KEYS[2]: 입력 실패 횟수 Key KEYS[3]: 재발송 제한 Key KEYS[4]: 발급 진행 중 Key
   *
   * <p>ARGV[1]: 사용자가 제출한 인증번호 ARGV[2]: 최대 입력 실패 횟수
   *
   * <p>반환값: -1: 인증 성공 -2: 인증번호 없음 또는 만료 -3: 최대 실패 횟수 도달, 기존 번호 무효화 양수: 현재 입력 실패 횟수
   */
  private static final RedisScript<Long> VERIFY_CODE_SCRIPT =
      RedisScript.of(
          """
                  local currentCode = redis.call('GET', KEYS[1])

                  if not currentCode then
                    return -2
                  end

                  -- 올바른 번호는 한 번만 소비하고 관련 상태를 함께 정리
                  if currentCode == ARGV[1] then
                    redis.call('DEL', KEYS[1], KEYS[2], KEYS[3], KEYS[4])
                    return -1
                  end

                  -- 기존 번호가 존재할 때만 실패 횟수 증가
                  local remainingTtl = redis.call('PTTL', KEYS[1])
                  local failureCount = redis.call('INCR', KEYS[2])

                  -- 실패 횟수는 현재 인증번호가 만료될 때 함께 만료
                  if failureCount == 1 then
                    redis.call('PEXPIRE', KEYS[2], remainingTtl)
                  end

                  -- 3회 실패 시 현재 번호만 원자적으로 무효화
                  if failureCount >= tonumber(ARGV[2]) then
                    redis.call('DEL', KEYS[1], KEYS[2])
                    return -3
                  end

                  return failureCount
                  """,
          Long.class);

  /**
   * 비밀번호 재설정 토큰의 인증 목적과 최신 발급 여부를 검증하고 토큰을 원자적으로 소비합니다.
   *
   * <p>KEYS[1]: 이메일별 최신 재설정 토큰 Key KEYS[2]: 재설정 토큰 정보 Key
   *
   * <p>ARGV[1]: 사용자가 제출한 재설정 토큰 ARGV[2]: 예상 인증 목적과 이메일
   *
   * <p>반환값: 1(소비 성공), 0(유효하지 않은 토큰)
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
   * 이메일 인증번호를 생성하고 발송합니다.
   *
   * <p>동일 이메일과 인증 목적에 대해 발급 작업을 중복 실행하지 않습니다. 발송에 성공한 경우에만 기존 인증번호를 교체하며, 발송에 실패하면 기존 유효 인증번호를
   * 유지합니다.
   *
   * @param email 인증할 이메일
   * @param purpose 인증 목적
   * @return 생성된 6자리 인증번호
   * @throws EmailVerificationResendTooSoonException 발급 중이거나 재발송 대기 중인 경우
   * @throws BusinessException 발송 제한 초과, 이메일 발송 또는 인증번호 활성화 실패
   */
  public String issueCode(String email, EmailVerificationPurpose purpose) {
    String normalizedEmail = EmailNormalizer.normalize(email);
    String keySuffix = createKeySuffix(normalizedEmail, purpose);

    // 동일 이메일·목적의 중복 발급 방지
    String requestId = reservePendingIssuance(keySuffix);

    try {
      // 기존 재발송 대기시간과 발송 횟수 제한 검사
      recordEmailSendAttempt(normalizedEmail, keySuffix, true);

      // 이메일 전송 성공 전에는 현재 인증번호를 변경하지 않음
      String previousCode = redisTemplate.opsForValue().get(CODE_KEY_PREFIX + keySuffix);

      String verificationCode = generateVerificationCode(previousCode);

      sendVerificationEmail(normalizedEmail, verificationCode, keySuffix, requestId);

      // 발송 성공 후 기존 번호 교체 및 실패 횟수 초기화
      activateSentCode(keySuffix, verificationCode, requestId);

      return verificationCode;
    } finally {
      // 정상 종료와 오류 종료 모두 발급 진행 상태 정리
      releasePendingIssuance(keySuffix, requestId);
    }
  }

  /**
   * 입력한 인증번호를 검증합니다.
   *
   * <p>인증 성공, 실패 횟수 증가, 최대 실패 횟수 도달 시 무효화를 하나의 Redis Lua 스크립트로 처리합니다.
   *
   * @param email 인증할 이메일
   * @param purpose 인증 목적
   * @param verificationCode 사용자가 입력한 인증번호
   * @return 인증 완료 또는 자동 재발급 결과
   * @throws EmailVerificationCodeExpiredException 인증번호가 없거나 만료된 경우
   * @throws InvalidEmailVerificationCodeException 인증번호가 틀린 경우
   * @throws IllegalStateException Redis 인증번호 검증 결과가 없거나 알 수 없는 값인 경우
   */
  public EmailVerificationConfirmResult confirmCode(
      String email, EmailVerificationPurpose purpose, String verificationCode) {

    String normalizedEmail = EmailNormalizer.normalize(email);
    String keySuffix = createKeySuffix(normalizedEmail, purpose);

    String codeKey = CODE_KEY_PREFIX + keySuffix;
    String attemptKey = ATTEMPT_KEY_PREFIX + keySuffix;
    String resendKey = RESEND_KEY_PREFIX + keySuffix;
    String pendingKey = PENDING_KEY_PREFIX + keySuffix;

    // 새 번호가 기존 번호와 같아지는 것을 피하기 위한 참고값
    // 실제 인증 판정은 아래 Lua 스크립트에서만 수행
    String previousCode = redisTemplate.opsForValue().get(codeKey);

    Long result =
        redisTemplate.execute(
            VERIFY_CODE_SCRIPT,
            List.of(codeKey, attemptKey, resendKey, pendingKey),
            verificationCode,
            String.valueOf(maxFailureCount));

    if (result == null) {
      throw new IllegalStateException("이메일 인증번호 검증 결과를 확인할 수 없습니다.");
    }

    // 인증번호가 없거나 이미 소비된 경우
    if (result == -2L) {
      throw new EmailVerificationCodeExpiredException();
    }

    // 인증 성공
    if (result == -1L) {
      String verificationToken = completeVerification(normalizedEmail, purpose);
      return EmailVerificationConfirmResult.verified(verificationToken);
    }

    // 최대 실패 횟수 도달: 기존 번호는 Redis에서 이미 무효화됨
    if (result == -3L) {
      return reissueAfterThreeFailures(normalizedEmail, keySuffix, previousCode);
    }

    if (result <= 0L) {
      throw new IllegalStateException("알 수 없는 이메일 인증번호 검증 결과입니다.");
    }

    // 기존 오류 횟수 응답 형식 유지
    throw new InvalidEmailVerificationCodeException(result, maxFailureCount);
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

  /**
   * 최대 실패 횟수에 도달한 인증번호를 자동 재발급합니다.
   *
   * <p>기존 인증번호는 검증 Lua 스크립트에서 이미 삭제되었습니다. 자동 재발급이 실패하더라도 해당 번호를 복구하지 않습니다.
   *
   * @param email 인증 대상 이메일
   * @param keySuffix 인증 대상 Redis Key 접미사
   * @param previousCode 무효화된 이전 인증번호
   * @return 자동 재발급 결과
   * @throws EmailVerificationResendTooSoonException 다른 발급 요청이 진행 중인 경우
   * @throws BusinessException 발송 제한 또는 이메일 발송 실패
   */
  private EmailVerificationConfirmResult reissueAfterThreeFailures(
      String email, String keySuffix, String previousCode) {

    String requestId = reservePendingIssuance(keySuffix);

    try {
      // 자동 재발급은 기존 1분 재발송 제한 검사 제외
      recordEmailSendAttempt(email, keySuffix, false);

      String verificationCode = generateVerificationCode(previousCode);

      sendVerificationEmail(email, verificationCode, keySuffix, requestId);

      activateSentCode(keySuffix, verificationCode, requestId);

      return EmailVerificationConfirmResult.reissued();
    } finally {
      releasePendingIssuance(keySuffix, requestId);
    }
  }

  /**
   * 이전 인증번호와 다른 6자리 인증번호를 생성합니다.
   *
   * @param previousCode 기존 인증번호, 없으면 null
   * @return 새 인증번호
   */
  private String generateVerificationCode(String previousCode) {
    String verificationCode;

    do {
      verificationCode = String.format("%06d", secureRandom.nextInt(1_000_000));
    } while (verificationCode.equals(previousCode));

    return verificationCode;
  }

  /**
   * 이메일 인증번호 발급 진행 상태를 선점합니다.
   *
   * @param keySuffix 이메일과 인증 목적을 결합한 Redis Key 접미사
   * @return 발급 요청 식별자
   * @throws EmailVerificationResendTooSoonException 다른 발급 요청이 진행 중인 경우
   * @throws IllegalStateException Redis에서 발급 상태를 확인할 수 없는 경우
   */
  private String reservePendingIssuance(String keySuffix) {
    String requestId = UUID.randomUUID().toString();

    Boolean reserved =
        redisTemplate
            .opsForValue()
            .setIfAbsent(PENDING_KEY_PREFIX + keySuffix, requestId, PENDING_ISSUE_TTL);

    if (reserved == null) {
      throw new IllegalStateException("이메일 인증번호 발급 상태를 확인할 수 없습니다.");
    }

    if (!reserved) {
      throw new EmailVerificationResendTooSoonException();
    }

    return requestId;
  }

  /**
   * 현재 발급 요청이 소유한 진행 상태만 정리합니다.
   *
   * @param keySuffix 인증 대상 Redis Key 접미사
   * @param requestId 발급 요청 식별자
   */
  private void releasePendingIssuance(String keySuffix, String requestId) {
    redisTemplate.execute(
        RELEASE_PENDING_SCRIPT, List.of(PENDING_KEY_PREFIX + keySuffix), requestId);
  }

  /**
   * 발송에 성공한 인증번호를 원자적으로 활성화합니다.
   *
   * @param keySuffix 인증 대상 Redis Key 접미사
   * @param verificationCode 새 인증번호
   * @param requestId 발급 요청 식별자
   * @throws BusinessException 인증번호 활성화에 실패한 경우
   */
  private void activateSentCode(String keySuffix, String verificationCode, String requestId) {

    Long activated =
        redisTemplate.execute(
            ACTIVATE_SENT_CODE_SCRIPT,
            List.of(
                CODE_KEY_PREFIX + keySuffix,
                ATTEMPT_KEY_PREFIX + keySuffix,
                PENDING_KEY_PREFIX + keySuffix),
            verificationCode,
            String.valueOf(codeTtl.toMillis()),
            requestId);

    if (!Long.valueOf(1L).equals(activated)) {
      throw new BusinessException(MemberErrorCode.EMAIL_VERIFICATION_ACTIVATION_FAILED);
    }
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

  /**
   * 인증 이메일을 발송하고 실패 시 해당 발송 요청의 제한을 해제합니다.
   *
   * <p>이메일 발송 실패 시 기존 인증번호와 입력 실패 횟수는 삭제하지 않습니다. 발송 횟수 기록은 유지합니다.
   *
   * @param email 수신 이메일
   * @param verificationCode 발송할 인증번호
   * @param keySuffix 인증 대상 Redis Key 접미사
   * @param requestId 발송 요청 식별자
   * @throws BusinessException 이메일 발송 실패
   */
  private void sendVerificationEmail(
      String email, String verificationCode, String keySuffix, String requestId) {

    try {
      resendEmailClient.sendVerificationCode(email, verificationCode);
    } catch (RuntimeException exception) {
      // 해당 발송 요청이 소유한 재발송 제한만 해제
      redisTemplate.execute(
          RELEASE_RESEND_SCRIPT,
          List.of(PENDING_KEY_PREFIX + keySuffix, RESEND_KEY_PREFIX + keySuffix),
          requestId);

      // 기존 인증번호와 실패 횟수는 보존
      throw new BusinessException(MemberErrorCode.EMAIL_DELIVERY_FAILED);
    }
  }

  /**
   * 이메일 발송 제한을 확인하고 발송 시도를 집계합니다.
   *
   * @param email 발송 대상 이메일
   * @param keySuffix 이메일과 인증 목적을 결합한 Redis Key 접미사
   * @param checkCooldown 1분 재발송 제한 검사 여부
   * @throws EmailVerificationResendTooSoonException 재발송 대기 중인 경우
   * @throws BusinessException 발송 횟수 제한을 초과한 경우
   * @throws IllegalStateException Redis 발송 제한 정보를 확인할 수 없는 경우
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
