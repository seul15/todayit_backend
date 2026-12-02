package com.todayit.member.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;

import com.todayit.common.auth.jwt.JwtTokenProvider;
import com.todayit.common.auth.token.RefreshTokenService;
import com.todayit.common.exception.BusinessException;
import com.todayit.member.entity.Member;
import com.todayit.member.exception.MemberErrorCode;
import com.todayit.member.repository.MemberRepository;
import com.todayit.member.service.command.LoginCommand;
import com.todayit.member.service.model.LoginResult;
import com.todayit.member.service.model.MemberLoginResult;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/** 실제 PostgreSQL 행 잠금과 Redis 세션을 이용해 로그인과 탈퇴의 경합을 검증합니다. */
@Testcontainers
@ActiveProfiles("test")
@SpringBootTest
@DisplayName("회원 탈퇴와 로그인 동시성")
class MemberWithdrawalConcurrencyTest {

  @Container @ServiceConnection
  static final PostgreSQLContainer POSTGRES =
      new PostgreSQLContainer("postgres:17-alpine")
          .withDatabaseName("todayit")
          .withUsername("todayit")
          .withPassword("test-password")
          .withUrlParam("currentSchema", "todayit");

  @Container
  static final GenericContainer<?> REDIS =
      new GenericContainer<>(DockerImageName.parse("redis:7-alpine")).withExposedPorts(6379);

  @DynamicPropertySource
  static void redisProperties(DynamicPropertyRegistry registry) {
    registry.add("spring.data.redis.host", REDIS::getHost);
    registry.add("spring.data.redis.port", REDIS::getFirstMappedPort);
  }

  @Autowired private JdbcTemplate jdbc;
  @Autowired private StringRedisTemplate redisTemplate;
  @Autowired private LoginFacade loginFacade;
  @Autowired private MemberProfileFacade memberProfileFacade;
  @Autowired private MemberRepository memberRepository;
  @Autowired private JwtTokenProvider jwtTokenProvider;

  @MockitoSpyBean private RefreshTokenService refreshTokenService;
  @MockitoSpyBean private MemberLoginService memberLoginService;

  private String memberId;

  @BeforeEach
  void setUp() {
    memberId = UUID.randomUUID().toString();
    jdbc.update(
        "INSERT INTO member (member_id, nickname, provider) VALUES (?, ?, 'GOOGLE')",
        memberId,
        "동시성-" + memberId);

    jdbc.update(
        """
            INSERT INTO member_roles (member_id, roles_id)
            SELECT ?, roles_id
            FROM roles
            WHERE name = 'USER'
            """,
        memberId);
  }

  @AfterEach
  void tearDown() {
    // 테스트에서 설치한 Spy 동작을 해제하고 Redis 및 DB 데이터를 정리합니다.
    reset(refreshTokenService, memberLoginService);
    refreshTokenService.deleteAll(memberId);
    jdbc.update("DELETE FROM member_roles WHERE member_id = ?", memberId);
    jdbc.update("DELETE FROM member WHERE member_id = ?", memberId);
  }

  @Test
  @DisplayName("로그인이 먼저 락을 얻으면 이후 탈퇴가 발급된 세션까지 삭제한다")
  void withdrawalRemovesSessionCreatedByEarlierLogin() throws Exception {
    CountDownLatch beforeCreate = new CountDownLatch(1);
    CountDownLatch continueCreate = new CountDownLatch(1);

    doAnswer(
            invocation -> {
              beforeCreate.countDown();
              if (!continueCreate.await(15, TimeUnit.SECONDS)) {
                throw new IllegalStateException("로그인 세션 생성 대기 시간 초과");
              }
              return invocation.callRealMethod();
            })
        .when(refreshTokenService)
        .create(memberId);

    try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
      Future<LoginResult> login =
          executor.submit(() -> loginFacade.issueTokens(authenticatedMember()));

      try {
        assertThat(beforeCreate.await(10, TimeUnit.SECONDS)).as("로그인 세션 생성 직전").isTrue();

        Future<?> withdrawal =
            executor.submit(
                () -> {
                  memberProfileFacade.withdraw(memberId);
                  return null;
                });

        // 로그인 트랜잭션이 회원 행을 잠가 탈퇴 UPDATE가 DB에서 대기하는지 검증합니다.
        awaitBlockedRequest();
        continueCreate.countDown();

        LoginResult issued = login.get(20, TimeUnit.SECONDS);
        withdrawal.get(20, TimeUnit.SECONDS);

        assertInactiveMember();
        assertThat(
                refreshTokenService.isSessionActive(
                    jwtTokenProvider.getSessionId(issued.accessToken()), memberId))
            .isFalse();
        assertThat(refreshTokenService.findMemberId(issued.refreshToken())).isEmpty();
      } finally {
        continueCreate.countDown();
      }
    }
  }

  @Test
  @DisplayName("탈퇴가 먼저 락을 얻으면 대기하던 로그인의 세션 발급을 거부한다")
  void loginCannotCreateSessionAfterWithdrawal() throws Exception {
    CountDownLatch beforeDelete = new CountDownLatch(1);
    CountDownLatch continueDelete = new CountDownLatch(1);

    doAnswer(
            invocation -> {
              beforeDelete.countDown();
              if (!continueDelete.await(15, TimeUnit.SECONDS)) {
                throw new IllegalStateException("탈퇴 세션 삭제 대기 시간 초과");
              }
              return invocation.callRealMethod();
            })
        .when(refreshTokenService)
        .deleteAll(memberId);

    try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
      Future<?> withdrawal =
          executor.submit(
              () -> {
                memberProfileFacade.withdraw(memberId);
                return null;
              });

      try {
        assertThat(beforeDelete.await(10, TimeUnit.SECONDS)).as("탈퇴가 행 락을 획득한 상태").isTrue();

        Future<LoginResult> login =
            executor.submit(() -> loginFacade.issueTokens(authenticatedMember()));

        // 탈퇴 트랜잭션이 회원 행을 잠가 로그인이 DB에서 대기하는지 검증합니다.
        awaitBlockedRequest();
        continueDelete.countDown();

        withdrawal.get(20, TimeUnit.SECONDS);
        assertLoginRejected(login);
        assertInactiveMember();
        assertNoLoginSessions();
      } finally {
        continueDelete.countDown();
      }
    }
  }

  @Test
  @DisplayName("로컬 로그인에서 읽은 회원 상태가 오래됐더라도 탈퇴 후 세션을 발급하지 않는다")
  void localLoginRechecksStatusAfterConcurrentWithdrawal() throws Exception {
    CountDownLatch afterInitialRead = new CountDownLatch(1);
    CountDownLatch continueLogin = new CountDownLatch(1);

    doAnswer(
            invocation -> {
              // LoginFacade.login()의 영속성 컨텍스트에 회원 엔티티를 먼저 적재합니다.
              Member cachedMember = memberRepository.findById(memberId).orElseThrow();
              assertThat(cachedMember.isActive()).isTrue();
              afterInitialRead.countDown();
              if (!continueLogin.await(15, TimeUnit.SECONDS)) {
                throw new IllegalStateException("로그인 재개 대기 시간 초과");
              }
              return authenticatedMember();
            })
        .when(memberLoginService)
        .login(any(LoginCommand.class));

    try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
      Future<LoginResult> login =
          executor.submit(() -> loginFacade.login(new LoginCommand("test@example.com", "test")));

      try {
        assertThat(afterInitialRead.await(10, TimeUnit.SECONDS)).as("로컬 로그인 첫 회원 조회 완료").isTrue();
        memberProfileFacade.withdraw(memberId);
        continueLogin.countDown();

        assertLoginRejected(login);
        assertInactiveMember();
        assertNoLoginSessions();
      } finally {
        continueLogin.countDown();
      }
    }
  }

  @Test
  @DisplayName("Redis 전체 세션 삭제 실패 시 회원 탈퇴 DB 변경을 롤백한다")
  void rollsBackWithdrawalWhenSessionDeletionFails() {
    // Given: Redis 세션 삭제 중 오류 발생
    doThrow(new IllegalStateException("테스트 Redis 오류"))
        .when(refreshTokenService)
        .deleteAll(memberId);

    // When: 회원 탈퇴 요청
    assertThrows(IllegalStateException.class, () -> memberProfileFacade.withdraw(memberId));

    // Then: 실제 PostgreSQL에서 활성 상태가 유지되어야 합니다.
    Boolean active =
        jdbc.queryForObject(
            "SELECT is_active FROM member WHERE member_id = ?", Boolean.class, memberId);

    assertThat(active).isTrue();

    Member member = memberRepository.findById(memberId).orElseThrow();

    assertThat(member.getWithdrawnAt()).isNull();

    assertThat(member.getNickname()).isEqualTo("동시성-" + memberId);

    assertThat(memberRepository.findRoleNamesByMemberId(memberId)).contains("USER");
  }

  private MemberLoginResult authenticatedMember() {
    return new MemberLoginResult(memberId, "동시성회원", false, List.of("USER"));
  }

  private void assertInactiveMember() {
    assertThat(
            jdbc.queryForObject(
                "SELECT is_active FROM member WHERE member_id = ?", Boolean.class, memberId))
        .isFalse();
  }

  private void assertNoLoginSessions() {
    assertThat(redisTemplate.opsForSet().size("auth:refresh:member:" + memberId)).isZero();
  }

  private void assertLoginRejected(Future<LoginResult> login) {
    ExecutionException failure =
        assertThrows(ExecutionException.class, () -> login.get(20, TimeUnit.SECONDS));
    assertThat(failure.getCause())
        .isInstanceOfSatisfying(
            BusinessException.class,
            exception ->
                assertThat(exception.getErrorCode()).isEqualTo(MemberErrorCode.MEMBER_NOT_FOUND));
  }

  private void awaitBlockedRequest() throws InterruptedException {
    // 다른 테스트가 아닌 이 컨테이너에서 회원 행 락을 기다리는 요청을 확인합니다.
    long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
    while (System.nanoTime() < deadline) {
      Integer blocked =
          jdbc.queryForObject(
              """
                            SELECT COUNT(*)
                            FROM pg_stat_activity
                            WHERE datname = current_database()
                              AND cardinality(pg_blocking_pids(pid)) > 0
                            """,
              Integer.class);
      if (blocked != null && blocked >= 1) {
        return;
      }
      Thread.sleep(25);
    }
    throw new AssertionError("PostgreSQL 회원 행 락 대기를 확인하지 못했습니다.");
  }

  @Test
  @DisplayName("LOCAL 회원 탈퇴 시 개인정보와 권한을 제거하고 회원 행은 유지한다")
  void clearsLocalMemberPersonalInformation() {
    // Given
    String email = "withdraw-" + memberId + "@test.com";

    jdbc.update(
        """
            UPDATE member
            SET provider = 'LOCAL',
                email = ?,
                password = 'encoded-password',
                preferred_theme = ARRAY['QUIET']::varchar(20)[],
                nickname_updated_at = CURRENT_TIMESTAMP
            WHERE member_id = ?
            """,
        email,
        memberId);

    // When
    memberProfileFacade.withdraw(memberId);

    // Then
    Member member = memberRepository.findById(memberId).orElseThrow();

    assertThat(member.isActive()).isFalse();
    assertThat(member.getEmail()).isNull();
    assertThat(member.getPassword()).isNull();
    assertThat(member.getProviderUserId()).isNull();
    assertThat(member.getNickname()).isEqualTo("withdrawn_" + memberId);
    assertThat(member.getNicknameUpdatedAt()).isNull();
    assertThat(member.getPreferredRegion()).isNull();
    assertThat(member.getPreferredThemes()).isEmpty();
    assertThat(member.getRegisteredProfileImage()).isNull();
    assertThat(member.getWithdrawnAt()).isNotNull();

    assertThat(memberRepository.findRoleNamesByMemberId(memberId)).isEmpty();

    assertNoLoginSessions();
  }

  @Test
  @DisplayName("소셜 회원 탈퇴 시 제공자의 사용자 고유 ID를 제거한다")
  void clearsSocialMemberIdentifier() {
    // Given
    jdbc.update(
        """
            UPDATE member
            SET provider_user_id = ?
            WHERE member_id = ?
            """,
        "google-user-" + memberId,
        memberId);

    // When
    memberProfileFacade.withdraw(memberId);

    // Then
    Member member = memberRepository.findById(memberId).orElseThrow();

    assertThat(member.isActive()).isFalse();
    assertThat(member.getProviderUserId()).isNull();
    assertThat(member.getWithdrawnAt()).isNotNull();

    assertThat(memberRepository.findRoleNamesByMemberId(memberId)).isEmpty();
  }
}
