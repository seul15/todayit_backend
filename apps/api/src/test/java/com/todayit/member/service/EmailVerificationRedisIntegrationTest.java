package com.todayit.member.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;

import com.todayit.member.client.external.ResendEmailClient;
import com.todayit.member.entity.EmailVerificationPurpose;
import com.todayit.member.exception.InvalidEmailVerificationTokenException;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

@Testcontainers
class EmailVerificationRedisIntegrationTest {

  @Container
  private static final GenericContainer<?> REDIS =
      new GenericContainer<>(DockerImageName.parse("redis:7-alpine")).withExposedPorts(6379);

  private LettuceConnectionFactory connectionFactory;
  private EmailVerificationService service;

  @BeforeEach
  void setUp() {
    connectionFactory = new LettuceConnectionFactory(REDIS.getHost(), REDIS.getMappedPort(6379));
    connectionFactory.afterPropertiesSet();

    StringRedisTemplate redisTemplate = new StringRedisTemplate(connectionFactory);
    redisTemplate.afterPropertiesSet();

    service =
        new EmailVerificationService(
            redisTemplate,
            mock(ResendEmailClient.class),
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
  void replacesPreviousResetTokenAndConsumesOnlyOnce() {
    String email = UUID.randomUUID() + "@test.com";

    String firstCode = service.issueCode(email, EmailVerificationPurpose.PASSWORD_RESET);

    String firstToken =
        service
            .confirmCode(email, EmailVerificationPurpose.PASSWORD_RESET, firstCode)
            .verificationToken();

    String secondCode = service.issueCode(email, EmailVerificationPurpose.PASSWORD_RESET);

    String secondToken =
        service
            .confirmCode(email, EmailVerificationPurpose.PASSWORD_RESET, secondCode)
            .verificationToken();

    // 새 토큰 발급 시 이전 토큰 무효화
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
  void rejectsSignupTokenForPasswordReset() {
    String email = UUID.randomUUID() + "@test.com";

    String code = service.issueCode(email, EmailVerificationPurpose.SIGNUP);

    String signupToken =
        service.confirmCode(email, EmailVerificationPurpose.SIGNUP, code).verificationToken();

    assertThrows(
        InvalidEmailVerificationTokenException.class,
        () -> service.findPasswordResetEmail(signupToken));
  }
}
