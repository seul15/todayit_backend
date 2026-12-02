package com.todayit.member.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;

import com.todayit.common.auth.jwt.JwtTokenProvider;
import com.todayit.common.auth.token.RefreshTokenService;
import com.todayit.common.exception.BusinessException;
import com.todayit.common.exception.CommonErrorCode;
import com.todayit.common.exception.InvalidRequestException;
import com.todayit.course.entity.CourseTransport;
import com.todayit.course.entity.CourseVisibility;
import com.todayit.course.service.CourseCommandService;
import com.todayit.course.service.command.CreateCourseCommand;
import com.todayit.member.entity.Member;
import com.todayit.member.exception.LoginFailedException;
import com.todayit.member.exception.MemberErrorCode;
import com.todayit.member.repository.MemberRepository;
import com.todayit.member.service.command.LoginCommand;
import com.todayit.member.service.model.LoginResult;
import com.todayit.member.service.model.MemberLoginResult;
import java.time.LocalDateTime;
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
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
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
  @Autowired private PlatformTransactionManager transactionManager;
  @Autowired private PasswordEncoder passwordEncoder;

  @MockitoSpyBean private RefreshTokenService refreshTokenService;
  @MockitoSpyBean private MemberLoginService memberLoginService;
  @MockitoSpyBean private CourseCommandService courseCommandService;

  private String memberId;
  private String otherMemberId;
  private Integer placeId;
  private Integer regionId;

  @BeforeEach
  void setUp() {
    memberId = UUID.randomUUID().toString();
    otherMemberId = null;
    placeId = null;
    regionId = null;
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
    reset(refreshTokenService, memberLoginService, courseCommandService);
    refreshTokenService.deleteAll(memberId);
    deleteMemberFixture(memberId);
    if (otherMemberId != null) {
      deleteMemberFixture(otherMemberId);
    }
    if (placeId != null) {
      jdbc.update("DELETE FROM place WHERE place_id = ?", placeId);
    }
    if (regionId != null) {
      jdbc.update("DELETE FROM region WHERE region_id = ?", regionId);
    }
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
    // Given: 개인 코스가 존재하고 Redis 세션 삭제 중 오류 발생
    int privateCourseId = insertCourse(memberId, "ACTIVE", "PRIVATE");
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
    assertThat(findCourseIds(memberId)).containsExactly(privateCourseId);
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

  @Test
  @DisplayName("회원 탈퇴 시 공개 확정 코스만 유지하고 개인 코스와 연관 데이터를 삭제한다")
  void keepsPublicActiveCoursesAfterWithdrawal() {
    // Given
    int publicCourseId = insertCourse(memberId, "ACTIVE", "PUBLIC");
    int privateCourseId = insertCourse(memberId, "ACTIVE", "PRIVATE");
    int draftCourseId = insertCourse(memberId, "DRAFT", "PRIVATE");
    int publicDraftCourseId = insertCourse(memberId, "DRAFT", "PUBLIC");
    int deletedCourseId = insertCourse(memberId, "DELETED", "PUBLIC");
    int deletedAtCourseId = insertCourse(memberId, "ACTIVE", "PUBLIC");
    jdbc.update(
        "UPDATE course SET deleted_at = CURRENT_TIMESTAMP WHERE course_id = ?", deletedAtCourseId);

    otherMemberId = UUID.randomUUID().toString();
    jdbc.update(
        "INSERT INTO member (member_id, nickname, provider) VALUES (?, ?, 'GOOGLE')",
        otherMemberId,
        "복사본-" + otherMemberId);
    int otherCourseId = insertCourse(otherMemberId, "ACTIVE", "PUBLIC");

    placeId =
        jdbc.queryForObject(
            """
                    INSERT INTO place (name, latitude, longitude, address, category, is_active, is_deleted)
                    VALUES ('탈퇴 테스트 장소', 37.5, 127.0, '테스트 주소', 'CAFE_DESSERT', TRUE, FALSE)
                    RETURNING place_id
                    """,
            Integer.class);
    regionId =
        jdbc.queryForObject(
            """
                    INSERT INTO region (sido_code, sigungu_code, sido_name, sigungu_name)
                    VALUES ('99', '999', '테스트시', '테스트구')
                    RETURNING region_id
                    """,
            Integer.class);
    int themeId =
        jdbc.queryForObject("SELECT MIN(theme_id) FROM theme WHERE name = '감성적'", Integer.class);

    for (int courseId : List.of(publicCourseId, privateCourseId, draftCourseId)) {
      jdbc.update(
          "INSERT INTO course_place (course_id, place_id, \"order\", stay_minute) VALUES (?, ?, 1, 30)",
          courseId,
          placeId);
      jdbc.update(
          "INSERT INTO region_course (course_id, region_id) VALUES (?, ?)", courseId, regionId);
      jdbc.update(
          "INSERT INTO course_theme (course_id, theme_id) VALUES (?, ?)", courseId, themeId);
    }

    int copiedCourseId =
        courseCommandService.copyCourse(otherMemberId, publicCourseId).getCourseId();

    for (int courseId : List.of(publicCourseId, privateCourseId, otherCourseId)) {
      jdbc.update(
          "INSERT INTO course_member_like (member_id, course_id) VALUES (?, ?), (?, ?)",
          memberId,
          courseId,
          otherMemberId,
          courseId);
      jdbc.update(
          """
              INSERT INTO course_scrap (member_id, course_id, is_active, is_delete)
              VALUES (?, ?, TRUE, FALSE), (?, ?, TRUE, FALSE)
              """,
          memberId,
          courseId,
          otherMemberId,
          courseId);
    }
    jdbc.update(
        "INSERT INTO place_scrap (member_id, place_id, is_deleted) VALUES (?, ?, FALSE)",
        memberId,
        placeId);

    // When: 테스트 자체에는 트랜잭션을 걸지 않아 실제 탈퇴 커밋을 확인합니다.
    memberProfileFacade.withdraw(memberId);

    // Then
    assertInactiveMember();
    assertThat(findCourseIds(memberId)).containsExactly(publicCourseId);
    assertThat(findCourseIds(otherMemberId))
        .containsExactlyInAnyOrder(otherCourseId, copiedCourseId);

    for (int courseId :
        List.of(
            privateCourseId,
            draftCourseId,
            publicDraftCourseId,
            deletedCourseId,
            deletedAtCourseId)) {
      assertThat(countCourseRows("course", courseId)).isZero();
      assertThat(countCourseRows("course_place", courseId)).isZero();
      assertThat(countCourseRows("region_course", courseId)).isZero();
      assertThat(countCourseRows("course_theme", courseId)).isZero();
      assertThat(countCourseRows("course_member_like", courseId)).isZero();
      assertThat(countCourseRows("course_scrap", courseId)).isZero();
    }
    assertThat(countCourseRows("course_place", publicCourseId)).isEqualTo(1);
    assertThat(countCourseRows("region_course", publicCourseId)).isEqualTo(1);
    assertThat(countCourseRows("course_theme", publicCourseId)).isEqualTo(1);
    assertThat(countCourseRows("course_place", copiedCourseId)).isEqualTo(1);
    assertThat(countCourseRows("course_member_like", publicCourseId)).isEqualTo(2);
    assertThat(countCourseRows("course_scrap", publicCourseId)).isEqualTo(2);
    assertThat(countCourseRows("course_member_like", otherCourseId)).isEqualTo(2);
    assertThat(countCourseRows("course_scrap", otherCourseId)).isEqualTo(2);
    assertThat(
            jdbc.queryForObject(
                "SELECT COUNT(*) FROM place_scrap WHERE member_id = ? AND place_id = ?",
                Integer.class,
                memberId,
                placeId))
        .isEqualTo(1);
    assertThat(
            jdbc.queryForObject(
                "SELECT COUNT(*) FROM place WHERE place_id = ?", Integer.class, placeId))
        .isEqualTo(1);
  }

  @Test
  @DisplayName("코스 생성이 먼저 완료되면 탈퇴 시 생성된 임시 코스도 삭제한다")
  void withdrawalDeletesCourseCreatedBeforeWithdrawal() throws Exception {
    CountDownLatch courseCreated = new CountDownLatch(1);
    CountDownLatch continueCommit = new CountDownLatch(1);

    try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
      Future<?> creation =
          executor.submit(
              () ->
                  new TransactionTemplate(transactionManager)
                      .executeWithoutResult(
                          status -> {
                            courseCommandService.createCourse(memberId, createCourseCommand());
                            courseCreated.countDown();
                            awaitRelease(continueCommit);
                          }));
      try {
        assertThat(courseCreated.await(10, TimeUnit.SECONDS)).isTrue();
        Future<?> withdrawal = executor.submit(() -> memberProfileFacade.withdraw(memberId));

        // 코스 생성 트랜잭션이 회원 행을 잠근 상태에서 탈퇴 요청이 대기합니다.
        awaitBlockedRequest();
        continueCommit.countDown();

        creation.get(20, TimeUnit.SECONDS);
        withdrawal.get(20, TimeUnit.SECONDS);
        assertInactiveMember();
        assertThat(findCourseIds(memberId)).isEmpty();
      } finally {
        continueCommit.countDown();
      }
    }
  }

  @Test
  @DisplayName("탈퇴가 먼저 회원 행을 잠그면 대기 중인 코스 생성을 거부한다")
  void rejectsCourseCreationAfterWithdrawal() throws Exception {
    assertCourseRequestRejectedAfterWithdrawal(
        () -> courseCommandService.createCourse(memberId, createCourseCommand()));
    assertThat(findCourseIds(memberId)).isEmpty();
  }

  @Test
  @DisplayName("공개 범위 변경이 먼저 완료되면 최종 공개 범위에 따라 코스를 유지한다")
  void withdrawalUsesCommittedCourseVisibility() throws Exception {
    int courseId = insertCourse(memberId, "ACTIVE", "PRIVATE");
    CountDownLatch visibilityChanged = new CountDownLatch(1);
    CountDownLatch continueCommit = new CountDownLatch(1);

    try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
      Future<?> change =
          executor.submit(
              () ->
                  new TransactionTemplate(transactionManager)
                      .executeWithoutResult(
                          status -> {
                            courseCommandService.updateCourseVisibility(
                                memberId, courseId, CourseVisibility.PUBLIC);
                            visibilityChanged.countDown();
                            awaitRelease(continueCommit);
                          }));
      try {
        assertThat(visibilityChanged.await(10, TimeUnit.SECONDS)).isTrue();
        Future<?> withdrawal = executor.submit(() -> memberProfileFacade.withdraw(memberId));
        awaitBlockedRequest();
        continueCommit.countDown();

        change.get(20, TimeUnit.SECONDS);
        withdrawal.get(20, TimeUnit.SECONDS);
        assertInactiveMember();
        assertThat(findCourseIds(memberId)).containsExactly(courseId);
        assertThat(
                jdbc.queryForObject(
                    "SELECT visibility FROM course WHERE course_id = ?", String.class, courseId))
            .isEqualTo("PUBLIC");
      } finally {
        continueCommit.countDown();
      }
    }
  }

  @Test
  @DisplayName("탈퇴가 먼저 완료되면 유지된 공개 코스의 공개 범위 변경도 거부한다")
  void rejectsCourseVisibilityChangeAfterWithdrawal() throws Exception {
    int courseId = insertCourse(memberId, "ACTIVE", "PUBLIC");

    assertCourseRequestRejectedAfterWithdrawal(
        () ->
            courseCommandService.updateCourseVisibility(
                memberId, courseId, CourseVisibility.PRIVATE));

    assertThat(findCourseIds(memberId)).containsExactly(courseId);
    assertThat(
            jdbc.queryForObject(
                "SELECT visibility FROM course WHERE course_id = ?", String.class, courseId))
        .isEqualTo("PUBLIC");
  }

  @Test
  @DisplayName("개인 코스 삭제 중 예외가 발생하면 개인정보와 권한 및 코스 삭제를 롤백한다")
  void rollsBackWithdrawalWhenCourseDeletionFails() {
    // Given
    int courseId = insertCourse(memberId, "ACTIVE", "PRIVATE");

    // MANDATORY 메서드의 Spy 설정도 트랜잭션 안에서 수행합니다.
    new TransactionTemplate(transactionManager)
        .executeWithoutResult(
            status -> {
              doAnswer(
                      invocation -> {
                        invocation.callRealMethod();
                        assertThat(findCourseIds(memberId)).isEmpty();
                        throw new DataIntegrityViolationException("테스트 코스 삭제 오류");
                      })
                  .when(courseCommandService)
                  .deleteCoursesForWithdrawal(memberId);
            });

    // When
    assertThrows(
        DataIntegrityViolationException.class, () -> memberProfileFacade.withdraw(memberId));

    // Then
    Member member = memberRepository.findById(memberId).orElseThrow();

    assertThat(member.isActive()).isTrue();
    assertThat(member.getWithdrawnAt()).isNull();
    assertThat(member.getNickname()).isEqualTo("동시성-" + memberId);
    assertThat(memberRepository.findRoleNamesByMemberId(memberId)).contains("USER");
    assertThat(findCourseIds(memberId)).containsExactly(courseId);
  }

  @Test
  @DisplayName("LOCAL 회원은 실제 비밀번호 인증에 성공하면 탈퇴한다")
  void withdrawsLocalMemberAfterPasswordVerification() {
    prepareLocalMember();
    int courseId = insertCourse(memberId, "DRAFT", "PRIVATE");

    memberProfileFacade.withdrawLocal(memberId, "CurrentPassword123!");

    assertInactiveMember();
    assertThat(findCourseIds(memberId)).doesNotContain(courseId);
    assertThat(memberRepository.findById(memberId).orElseThrow().getPassword()).isNull();
    assertNoLoginSessions();
  }

  @Test
  @DisplayName("LOCAL 탈퇴 비밀번호가 틀리면 개인정보와 개인 코스를 유지한다")
  void rejectsWithdrawalWithWrongLocalPassword() {
    prepareLocalMember();
    int courseId = insertCourse(memberId, "DRAFT", "PRIVATE");

    assertThrows(
        LoginFailedException.class,
        () -> memberProfileFacade.withdrawLocal(memberId, "wrong-password"));

    assertLocalMemberUnchanged(courseId);
  }

  @Test
  @DisplayName("LOCAL 탈퇴 비밀번호가 누락되면 회원 탈퇴를 수행하지 않는다")
  void rejectsWithdrawalWithoutLocalPassword() {
    prepareLocalMember();
    int courseId = insertCourse(memberId, "DRAFT", "PRIVATE");

    InvalidRequestException exception =
        assertThrows(
            InvalidRequestException.class, () -> memberProfileFacade.withdrawLocal(memberId, null));

    assertThat(exception.getMessage()).isEqualTo("LOCAL 회원은 현재 비밀번호를 입력해 주세요.");
    assertLocalMemberUnchanged(courseId);
  }

  @Test
  @DisplayName("LOCAL 탈퇴 인증 결과의 회원 식별자가 다르면 탈퇴하지 않는다")
  void rejectsWithdrawalWithDifferentLocalMember() {
    String email = prepareLocalMember();
    int courseId = insertCourse(memberId, "DRAFT", "PRIVATE");
    doReturn(new MemberLoginResult("other-member", "다른회원", false, List.of("USER")))
        .when(memberLoginService)
        .login(new LoginCommand(email, "CurrentPassword123!"));

    BusinessException exception =
        assertThrows(
            BusinessException.class,
            () -> memberProfileFacade.withdrawLocal(memberId, "CurrentPassword123!"));

    assertThat(exception.getErrorCode()).isEqualTo(MemberErrorCode.WITHDRAWAL_ACCOUNT_MISMATCH);
    assertLocalMemberUnchanged(courseId);
  }

  private void assertCourseRequestRejectedAfterWithdrawal(Runnable request) throws Exception {
    CountDownLatch beforeDelete = new CountDownLatch(1);
    CountDownLatch continueDelete = new CountDownLatch(1);
    doAnswer(
            invocation -> {
              beforeDelete.countDown();
              awaitRelease(continueDelete);
              return invocation.callRealMethod();
            })
        .when(refreshTokenService)
        .deleteAll(memberId);

    try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
      Future<?> withdrawal = executor.submit(() -> memberProfileFacade.withdraw(memberId));
      try {
        assertThat(beforeDelete.await(10, TimeUnit.SECONDS)).isTrue();
        Future<?> pendingRequest = executor.submit(request);
        awaitBlockedRequest();
        continueDelete.countDown();

        withdrawal.get(20, TimeUnit.SECONDS);
        ExecutionException failure =
            assertThrows(ExecutionException.class, () -> pendingRequest.get(20, TimeUnit.SECONDS));
        assertThat(failure.getCause())
            .isInstanceOfSatisfying(
                BusinessException.class,
                exception ->
                    assertThat(exception.getErrorCode())
                        .isEqualTo(CommonErrorCode.AUTHENTICATION_REQUIRED));
        assertInactiveMember();
      } finally {
        continueDelete.countDown();
      }
    }
  }

  private void awaitRelease(CountDownLatch latch) {
    try {
      if (!latch.await(15, TimeUnit.SECONDS)) {
        throw new IllegalStateException("트랜잭션 재개 대기 시간 초과");
      }
    } catch (InterruptedException exception) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException("트랜잭션 대기 중 인터럽트 발생", exception);
    }
  }

  private CreateCourseCommand createCourseCommand() {
    return new CreateCourseCommand(
        "탈퇴 동시성 코스",
        List.of("감성적"),
        LocalDateTime.of(2026, 12, 1, 10, 0),
        null,
        CourseTransport.WALKING);
  }

  private String prepareLocalMember() {
    String email = "withdraw-" + memberId + "@test.com";
    jdbc.update(
        "UPDATE member SET provider = 'LOCAL', email = ?, password = ? WHERE member_id = ?",
        email,
        passwordEncoder.encode("CurrentPassword123!"),
        memberId);
    return email;
  }

  private void assertLocalMemberUnchanged(int courseId) {
    Member member = memberRepository.findById(memberId).orElseThrow();
    assertThat(member.isActive()).isTrue();
    assertThat(member.getWithdrawnAt()).isNull();
    assertThat(member.getEmail()).isNotNull();
    assertThat(passwordEncoder.matches("CurrentPassword123!", member.getPassword())).isTrue();
    assertThat(memberRepository.findRoleNamesByMemberId(memberId)).contains("USER");
    assertThat(findCourseIds(memberId)).containsExactly(courseId);
  }

  private int insertCourse(String ownerId, String status, String visibility) {
    return jdbc.queryForObject(
        """
            INSERT INTO course (member_id, title, transport, start_at, status, visibility)
            VALUES (?, '탈퇴 테스트 코스', 'WALKING', CURRENT_TIMESTAMP, ?, ?)
            RETURNING course_id
            """,
        Integer.class,
        ownerId,
        status,
        visibility);
  }

  private List<Integer> findCourseIds(String ownerId) {
    return jdbc.queryForList(
        "SELECT course_id FROM course WHERE member_id = ? ORDER BY course_id",
        Integer.class,
        ownerId);
  }

  private int countCourseRows(String table, int courseId) {
    // 테이블 이름은 이 테스트의 고정된 내부 상수만 전달합니다.
    return jdbc.queryForObject(
        "SELECT COUNT(*) FROM " + table + " WHERE course_id = ?", Integer.class, courseId);
  }

  private void deleteMemberFixture(String ownerId) {
    // 실패한 테스트에서도 FK 순서에 맞춰 테스트 회원의 데이터만 정리합니다.
    jdbc.update(
        "DELETE FROM course_member_like WHERE member_id = ? OR course_id IN (SELECT course_id FROM course WHERE member_id = ?)",
        ownerId,
        ownerId);
    jdbc.update(
        "DELETE FROM course_scrap WHERE member_id = ? OR course_id IN (SELECT course_id FROM course WHERE member_id = ?)",
        ownerId,
        ownerId);
    for (String table : List.of("course_place", "region_course", "course_theme")) {
      jdbc.update(
          "DELETE FROM "
              + table
              + " WHERE course_id IN (SELECT course_id FROM course WHERE member_id = ?)",
          ownerId);
    }
    jdbc.update("DELETE FROM course WHERE member_id = ?", ownerId);
    jdbc.update("DELETE FROM place_scrap WHERE member_id = ?", ownerId);
    jdbc.update("DELETE FROM member_roles WHERE member_id = ?", ownerId);
    jdbc.update("DELETE FROM member WHERE member_id = ?", ownerId);
  }
}
