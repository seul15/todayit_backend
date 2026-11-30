package com.todayit.member.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;

import com.todayit.common.exception.BusinessException;
import com.todayit.member.client.external.ResendEmailClient;
import com.todayit.member.entity.EmailVerificationPurpose;
import com.todayit.member.exception.EmailVerificationResendTooSoonException;
import com.todayit.member.exception.InvalidEmailVerificationCodeException;
import com.todayit.member.exception.InvalidEmailVerificationTokenException;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

/** 실제 Redis에서 인증 목적 구분, 최신 토큰 교체 및 일회성 소비를 검증합니다. */
@Testcontainers
@DisplayName("이메일 인증 Redis 통합 테스트")
class EmailVerificationRedisIntegrationTest {

  @Container
  private static final GenericContainer<?> REDIS =
      new GenericContainer<>(DockerImageName.parse("redis:7-alpine")).withExposedPorts(6379);

  private LettuceConnectionFactory connectionFactory;
  private StringRedisTemplate redisTemplate;
  private EmailVerificationService service;
  private ResendEmailClient resendEmailClient;

  @BeforeEach
  void setUp() {
    connectionFactory = new LettuceConnectionFactory(REDIS.getHost(), REDIS.getMappedPort(6379));
    connectionFactory.afterPropertiesSet();

    redisTemplate = new StringRedisTemplate(connectionFactory);
    redisTemplate.afterPropertiesSet();

    resendEmailClient = mock(ResendEmailClient.class);

    service =
        new EmailVerificationService(
            redisTemplate,
            resendEmailClient,
            Duration.ofMinutes(30),
            Duration.ofMinutes(1),
            3L,
            Duration.ofMinutes(30),
            Duration.ofMinutes(10),
            5,
            Duration.ofMinutes(30));
  }

  @AfterEach
  void tearDown() {
    connectionFactory.destroy();
  }

  @Test
  @DisplayName("새 재설정 토큰을 발급하면 이전 토큰이 무효화되고 최신 토큰만 한 번 사용할 수 있다")
  void replacesPreviousResetTokenAndConsumesOnlyOnce() {
    // Given
    String email = UUID.randomUUID() + "@test.com";

    String firstCode = service.issueCode(email, EmailVerificationPurpose.PASSWORD_RESET);

    String firstToken =
        service
            .confirmCode(email, EmailVerificationPurpose.PASSWORD_RESET, firstCode)
            .verificationToken();
    // When
    String secondCode = service.issueCode(email, EmailVerificationPurpose.PASSWORD_RESET);

    String secondToken =
        service
            .confirmCode(email, EmailVerificationPurpose.PASSWORD_RESET, secondCode)
            .verificationToken();

    // Then
    assertThrows(
        InvalidEmailVerificationTokenException.class,
        () -> service.findPasswordResetEmail(firstToken));

    assertEquals(email, service.findPasswordResetEmail(secondToken));

    // 최신 토큰 1회 사용
    service.consumePasswordResetToken(email, secondToken);

    // 동일 토큰 재사용 거부
    assertThrows(
        InvalidEmailVerificationTokenException.class,
        () -> service.consumePasswordResetToken(email, secondToken));
  }

  @Test
  @DisplayName("회원가입 인증 토큰은 비밀번호 재설정에 사용할 수 없다")
  void rejectsSignupTokenForPasswordReset() {
    String email = UUID.randomUUID() + "@test.com";

    String code = service.issueCode(email, EmailVerificationPurpose.SIGNUP);

    String signupToken =
        service.confirmCode(email, EmailVerificationPurpose.SIGNUP, code).verificationToken();

    assertThrows(
        InvalidEmailVerificationTokenException.class,
        () -> service.findPasswordResetEmail(signupToken));
  }

  @Test
  @DisplayName("새 인증번호 발송만으로 기존 resetToken을 무효화하지 않는다")
  void keepsResetTokenWhenOnlyNewCodeIsIssued() {
    // Given: 첫 번째 인증 완료 토큰 발급
    String email = UUID.randomUUID() + "@test.com";

    String firstCode = service.issueCode(email, EmailVerificationPurpose.PASSWORD_RESET);

    String firstToken =
        service
            .confirmCode(email, EmailVerificationPurpose.PASSWORD_RESET, firstCode)
            .verificationToken();

    // When: 새로운 인증번호만 발송하고 인증은 완료하지 않음
    service.issueCode(email, EmailVerificationPurpose.PASSWORD_RESET);

    // Then: 기존 resetToken은 여전히 유효
    assertEquals(email, service.findPasswordResetEmail(firstToken));
  }

  @Test
  @DisplayName("resetToken과 최신 토큰 정보는 30분 TTL로 저장된다")
  void setsThirtyMinuteExpirationForResetToken() {
    // Given
    String email = UUID.randomUUID() + "@test.com";

    String code = service.issueCode(email, EmailVerificationPurpose.PASSWORD_RESET);

    String token =
        service
            .confirmCode(email, EmailVerificationPurpose.PASSWORD_RESET, code)
            .verificationToken();

    // When: Redis에 설정된 유효시간 확인
    Long tokenTtl =
        redisTemplate.getExpire("auth:email-verification:token:" + token, TimeUnit.SECONDS);

    Long latestTokenTtl =
        redisTemplate.getExpire("auth:email-verification:reset-token:" + email, TimeUnit.SECONDS);

    // Then: 두 Key 모두 30분 이내에 만료되도록 설정돼야 합니다.
    assertTrue(tokenTtl != null && tokenTtl > 0 && tokenTtl <= 1800);
    assertTrue(latestTokenTtl != null && latestTokenTtl > 0 && latestTokenTtl <= 1800);

    // 만료되어 토큰 정보가 사라진 상황을 재현합니다.
    redisTemplate.delete("auth:email-verification:token:" + token);

    assertThrows(
        InvalidEmailVerificationTokenException.class, () -> service.findPasswordResetEmail(token));
  }

  @Test
  @DisplayName("동일한 resetToken을 동시에 소비하면 하나의 요청만 성공한다")
  void allowsOnlyOneConcurrentResetTokenConsumption() throws Exception {
    // Given: 하나의 재설정 토큰 준비
    String email = UUID.randomUUID() + "@test.com";

    String code = service.issueCode(email, EmailVerificationPurpose.PASSWORD_RESET);

    String token =
        service
            .confirmCode(email, EmailVerificationPurpose.PASSWORD_RESET, code)
            .verificationToken();

    CountDownLatch ready = new CountDownLatch(2);
    CountDownLatch start = new CountDownLatch(1);

    Callable<Boolean> consume =
        () -> {
          ready.countDown();

          if (!start.await(5, TimeUnit.SECONDS)) {
            throw new IllegalStateException("동시 실행 대기 시간 초과");
          }

          try {
            service.consumePasswordResetToken(email, token);
            return true;
          } catch (InvalidEmailVerificationTokenException exception) {
            return false;
          }
        };

    try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
      Future<Boolean> first = executor.submit(consume);
      Future<Boolean> second = executor.submit(consume);

      // When: 두 요청을 동시에 Redis로 전달
      boolean bothReady = ready.await(5, TimeUnit.SECONDS);
      start.countDown();

      assertTrue(bothReady);

      // Then: 정확히 하나의 요청만 토큰을 소비해야 합니다.
      int successCount =
          (first.get(5, TimeUnit.SECONDS) ? 1 : 0) + (second.get(5, TimeUnit.SECONDS) ? 1 : 0);

      assertEquals(1, successCount);
    }
  }

  @Test
  @DisplayName("비밀번호 재설정 토큰은 회원가입 인증에 사용할 수 없다")
  void rejectsPasswordResetTokenForSignup() {
    // Given
    String email = UUID.randomUUID() + "@test.com";

    String code = service.issueCode(email, EmailVerificationPurpose.PASSWORD_RESET);

    String resetToken =
        service
            .confirmCode(email, EmailVerificationPurpose.PASSWORD_RESET, code)
            .verificationToken();

    // When & Then
    assertThrows(
        InvalidEmailVerificationTokenException.class,
        () ->
            service.validateVerificationToken(email, EmailVerificationPurpose.SIGNUP, resetToken));
  }

  @Test
  @DisplayName("이메일 재발송 실패 시 기존 인증번호와 발송 횟수를 유지한다")
  void preservesPreviousCodeWhenResendFails() {
    // Given
    String email = UUID.randomUUID() + "@test.com";
    EmailVerificationPurpose purpose = EmailVerificationPurpose.SIGNUP;

    String keySuffix = "SIGNUP:" + email;
    String codeKey = "auth:email-verification:code:" + keySuffix;
    String resendKey = "auth:email-verification:resend:" + keySuffix;
    String sendCountKey = "auth:email-verification:send-count:" + email;

    // 최초 인증번호 정상 발급
    String originalCode = service.issueCode(email, purpose);

    // 1분 재발송 대기시간이 지난 상태를 재현
    redisTemplate.delete(resendKey);

    // 두 번째 이메일 발송 실패
    doThrow(new IllegalStateException("Resend 발송 실패"))
        .when(resendEmailClient)
        .sendVerificationCode(eq(email), anyString());

    // When
    assertThrows(BusinessException.class, () -> service.issueCode(email, purpose));

    // Then: 기존 인증번호와 발송 횟수 유지
    assertEquals(originalCode, redisTemplate.opsForValue().get(codeKey));
    assertEquals("2", redisTemplate.opsForValue().get(sendCountKey));

    // 기존 번호로 인증 가능
    assertTrue(service.confirmCode(email, purpose, originalCode).verified());
  }

  @Test
  @DisplayName("정상 재발송 시 이전 인증번호를 무효화하고 새 번호만 유지한다")
  void replacesCodeAfterSuccessfulResend() {
    // Given
    String email = UUID.randomUUID() + "@test.com";
    EmailVerificationPurpose purpose = EmailVerificationPurpose.SIGNUP;

    String suffix = "SIGNUP:" + email;
    String codeKey = "auth:email-verification:code:" + suffix;
    String resendKey = "auth:email-verification:resend:" + suffix;

    String firstCode = service.issueCode(email, purpose);

    // 1분 재발송 대기시간 경과 재현
    redisTemplate.delete(resendKey);

    // When
    String secondCode = service.issueCode(email, purpose);

    // Then
    assertNotEquals(firstCode, secondCode);
    assertEquals(secondCode, redisTemplate.opsForValue().get(codeKey));

    // 이전 인증번호로는 인증할 수 없음
    assertThrows(
        InvalidEmailVerificationCodeException.class,
        () -> service.confirmCode(email, purpose, firstCode));

    // 최신 인증번호는 유효함
    assertTrue(service.confirmCode(email, purpose, secondCode).verified());
  }

  @Test
  @DisplayName("3회 오입력하면 기존 인증번호가 무효화되고 새 번호로 인증할 수 있다")
  void reissuesAfterThreeInvalidAttempts() {
    // Given
    String email = UUID.randomUUID() + "@test.com";
    EmailVerificationPurpose purpose = EmailVerificationPurpose.SIGNUP;

    String codeKey = "auth:email-verification:code:SIGNUP:" + email;

    String firstCode = service.issueCode(email, purpose);
    String invalidCode = firstCode.equals("000000") ? "000001" : "000000";

    // When: 처음 두 번은 입력 실패
    assertThrows(
        InvalidEmailVerificationCodeException.class,
        () -> service.confirmCode(email, purpose, invalidCode));

    assertThrows(
        InvalidEmailVerificationCodeException.class,
        () -> service.confirmCode(email, purpose, invalidCode));

    // 세 번째 오류는 자동 재발급
    var result = service.confirmCode(email, purpose, invalidCode);

    // Then
    assertFalse(result.verified());

    String reissuedCode = redisTemplate.opsForValue().get(codeKey);

    assertNotNull(reissuedCode);
    assertNotEquals(firstCode, reissuedCode);

    // 새 번호로 정상 인증 가능
    assertTrue(service.confirmCode(email, purpose, reissuedCode).verified());
  }

  @Test
  @DisplayName("발급 진행 중에는 재발송 제한이 없어도 중복 발급하지 않는다")
  void rejectsIssuanceWhileAnotherRequestIsPending() {
    // Given
    String email = UUID.randomUUID() + "@test.com";
    EmailVerificationPurpose purpose = EmailVerificationPurpose.SIGNUP;

    String suffix = "SIGNUP:" + email;
    String codeKey = "auth:email-verification:code:" + suffix;
    String resendKey = "auth:email-verification:resend:" + suffix;
    String pendingKey = "auth:email-verification:pending:" + suffix;
    String sendCountKey = "auth:email-verification:send-count:" + email;

    String originalCode = service.issueCode(email, purpose);

    // 재발송 대기시간은 만료됐지만 다른 발급 요청이 진행 중인 상태
    redisTemplate.delete(resendKey);
    redisTemplate.opsForValue().set(pendingKey, "another-request", Duration.ofMinutes(2));

    // When
    assertThrows(
        EmailVerificationResendTooSoonException.class, () -> service.issueCode(email, purpose));

    // Then: 기존 번호와 발송 횟수는 변경되지 않음
    assertEquals(originalCode, redisTemplate.opsForValue().get(codeKey));
    assertEquals("1", redisTemplate.opsForValue().get(sendCountKey));
  }

  @Test
  @DisplayName("기존 번호 인증 성공 후 늦게 완료된 재발송은 인증번호를 활성화하지 않는다")
  void doesNotActivateCodeAfterVerificationCompletes() throws Exception {
    // Given
    String email = UUID.randomUUID() + "@test.com";
    EmailVerificationPurpose purpose = EmailVerificationPurpose.SIGNUP;

    String suffix = "SIGNUP:" + email;
    String codeKey = "auth:email-verification:code:" + suffix;
    String resendKey = "auth:email-verification:resend:" + suffix;

    String originalCode = service.issueCode(email, purpose);

    redisTemplate.delete(resendKey);

    CountDownLatch sendStarted = new CountDownLatch(1);
    CountDownLatch allowSendToFinish = new CountDownLatch(1);

    // 이메일 전송 중 다른 인증 요청이 완료되는 상황 재현
    doAnswer(
            invocation -> {
              sendStarted.countDown();

              if (!allowSendToFinish.await(5, TimeUnit.SECONDS)) {
                throw new IllegalStateException("메일 발송 대기시간 초과");
              }

              return null;
            })
        .when(resendEmailClient)
        .sendVerificationCode(eq(email), anyString());

    try (ExecutorService executor = Executors.newSingleThreadExecutor()) {

      Future<String> resendResult =
          executor.submit(
              () -> {
                try {
                  service.issueCode(email, purpose);
                  return "SUCCESS";
                } catch (BusinessException exception) {
                  return exception.getErrorCode().code();
                }
              });

      try {
        assertTrue(sendStarted.await(5, TimeUnit.SECONDS));

        // 재발송 중 기존 번호로 인증 성공
        assertTrue(service.confirmCode(email, purpose, originalCode).verified());
      } finally {
        allowSendToFinish.countDown();
      }

      // 기존 번호 인증으로 pending이 제거되어 재발송 활성화 실패
      assertEquals("EMAIL_VERIFICATION_ACTIVATION_FAILED", resendResult.get(5, TimeUnit.SECONDS));

      // 인증 성공 후 새 인증번호가 활성화되지 않음
      assertEquals(null, redisTemplate.opsForValue().get(codeKey));
    }
  }
}
