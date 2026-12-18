package com.todayit.course.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.groups.Tuple.tuple;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.todayit.course.entity.Course;
import com.todayit.course.entity.CoursePlace;
import com.todayit.course.entity.CourseStatus;
import com.todayit.course.entity.CourseTransport;
import com.todayit.course.entity.CourseVisibility;
import com.todayit.course.entity.RegionCourse;
import com.todayit.course.entity.Theme;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;

@DataJpaTest(
    properties = {
      "spring.flyway.enabled=false",
      "spring.jpa.hibernate.ddl-auto=create-drop",
      "spring.jpa.properties.hibernate.auto_quote_keyword=true"
    })
@EntityScan({"com.todayit.course.entity", "com.todayit.region.entity"})
@Import(CourseCreationRepositoryTest.RepositoryConfiguration.class)
class CourseCreationRepositoryTest {
  @Test
  @DisplayName("내 코스 목록과 전체 건수에는 본인의 확정·공개 코스만 포함한다")
  void excludesOwnDraftsFromMyCoursesAndTotalCount() {
    // given
    LocalDateTime now = LocalDateTime.of(2026, 12, 2, 10, 0);
    for (CourseStatus status : CourseStatus.values()) {
      for (CourseVisibility visibility : CourseVisibility.values()) {
        Course course =
            Course.createDraft(
                "member-1",
                status.name() + visibility.name(),
                CourseTransport.CAR,
                now,
                now.plusHours(2),
                List.of(),
                now);
        ReflectionTestUtils.setField(course, "status", status);
        ReflectionTestUtils.setField(course, "visibility", visibility);
        courses.save(course);
      }
    }
    Course deleted =
        Course.createDraft(
            "member-1", "삭제된 확정 코스", CourseTransport.CAR, now, now.plusHours(2), List.of(), now);
    ReflectionTestUtils.setField(deleted, "status", CourseStatus.ACTIVE);
    ReflectionTestUtils.setField(deleted, "deletedAt", now);
    courses.save(deleted);
    Course other =
        Course.createDraft(
            "member-2", "다른 회원 코스", CourseTransport.CAR, now, now.plusHours(2), List.of(), now);
    ReflectionTestUtils.setField(other, "status", CourseStatus.ACTIVE);
    courses.saveAndFlush(other);
    entities.clear();
    PageRequest pageable = PageRequest.of(0, 1, Sort.by("courseId"));

    // when
    Page<Course> first = courses.findPublicActiveByMemberId("member-1", pageable);
    Page<Course> second = courses.findPublicActiveByMemberId("member-1", pageable.next());
    // then
    assertThat(first.getTotalElements()).isEqualTo(1);
    assertThat(first.getContent())
        .singleElement()
        .satisfies(
            course -> {
              assertThat(course.getStatus()).isEqualTo(CourseStatus.ACTIVE);
              assertThat(course.getVisibility()).isEqualTo(CourseVisibility.PUBLIC);
            });
    assertThat(second.getTotalElements()).isEqualTo(1);
    assertThat(second.getContent()).isEmpty();
  }

  @TestConfiguration(proxyBeanMethods = false)
  @EnableJpaRepositories(basePackageClasses = CourseRepository.class)
  static class RepositoryConfiguration {}

  @Autowired private CourseRepository courses;
  @Autowired private EntityManager entities;
  @Autowired private JdbcTemplate jdbc;

  @Test
  @DisplayName("종료 시각으로 생성한 DRAFT와 지역·콘셉트 관계를 함께 저장한다")
  void persistsDraftWithEndTime() {
    // given
    LocalDateTime start = LocalDateTime.of(2026, 12, 1, 10, 0);
    LocalDateTime end = start.plusHours(4);
    jdbc.update("insert into theme (theme_id, name) values (3, '감성적'), (4, '여유로움')");
    List<Theme> themes = courses.findThemesByNames(List.of("감성적", "여유로움"));
    Course course =
        Course.createDraft(
            "member-1", "종로 데이트", CourseTransport.WALKING, start, end, themes, start.minusDays(1));
    course.getRegions().add(com.todayit.course.entity.RegionCourse.create(course, 7));
    course.getRegions().add(com.todayit.course.entity.RegionCourse.create(course, 8));

    // when
    int id = courses.saveAndFlush(course).getSnapshot().courseId();
    entities.clear();

    // then
    Map<String, Object> row = jdbc.queryForMap("select * from course where course_id = ?", id);
    assertThat(row.get("MEMBER_ID")).isEqualTo("member-1");
    assertThat(row.get("STATUS")).isEqualTo("DRAFT");
    assertThat(row.get("VISIBILITY")).isEqualTo("PRIVATE");
    assertThat(row.get("VIEW_COUNT")).isEqualTo(0);
    assertThat(row.get("COURSE_SUMMARY")).isNull();
    assertThat(courses.findById(id).orElseThrow().getSnapshot().endAt()).isEqualTo(end);
    assertThat(
            jdbc.queryForList(
                "select region_id from region_course where course_id = ?", Integer.class, id))
        .containsExactlyInAnyOrder(7, 8);
    assertThat(
            jdbc.queryForList(
                "select theme_id from course_theme where course_id = ?", Integer.class, id))
        .containsExactlyInAnyOrder(3, 4);
    assertThat(
            jdbc.queryForObject(
                "select count(*) from course_place where course_id = ?", Integer.class, id))
        .isZero();
  }

  @Test
  @DisplayName("종료 시각 없이 생성한 DRAFT도 정상 저장된다")
  void persistsDraftWithoutEndTime() {
    // given
    LocalDateTime start = LocalDateTime.of(2026, 12, 1, 10, 0);
    jdbc.update("insert into theme (theme_id, name) values (3, '감성적'), (4, '여유로움')");
    List<Theme> themes = courses.findThemesByNames(List.of("감성적", "여유로움"));
    Course course =
        Course.createDraft(
            "member-1", "종로 데이트", CourseTransport.WALKING, start, null, themes, start.minusDays(1));
    course.getRegions().add(com.todayit.course.entity.RegionCourse.create(course, 7));
    course.getRegions().add(com.todayit.course.entity.RegionCourse.create(course, 8));

    // when
    int id = courses.saveAndFlush(course).getSnapshot().courseId();
    entities.clear();

    // then
    Map<String, Object> row = jdbc.queryForMap("select * from course where course_id = ?", id);
    assertThat(row.get("MEMBER_ID")).isEqualTo("member-1");
    assertThat(row.get("END_AT")).isNull();
    assertThat(courses.findById(id).orElseThrow().getSnapshot().endAt()).isNull();
  }

  @Test
  @DisplayName("코스 테마는 존재하지 않는 테마를 FK로 참조할 수 없다")
  void rejectsMissingThemeReference() {
    // given
    LocalDateTime start = LocalDateTime.of(2026, 12, 1, 10, 0);
    LocalDateTime end = start.plusHours(4);
    Course course =
        Course.createDraft(
            "member-1",
            "종로 데이트",
            CourseTransport.WALKING,
            start,
            end,
            List.of(entities.getReference(Theme.class, 999)),
            start);

    // when
    DataIntegrityViolationException exception =
        assertThrows(DataIntegrityViolationException.class, () -> courses.saveAndFlush(course));

    // then
    assertThat(exception.getCause()).isNotNull();
  }

  @Test
  @DisplayName("코스에 장소를 추가하고 저장하면 coursePlaceId가 정상 생성된다")
  void persistsCoursePlacesWithGeneratedId() {
    // given
    Course course =
        Course.createDraft(
            "member-1",
            "종로 데이트",
            CourseTransport.WALKING,
            LocalDateTime.now(),
            null,
            List.of(),
            LocalDateTime.now());
    course = courses.saveAndFlush(course);

    // when
    addPlace(course, 10, null, 60);
    Course savedCourse = courses.saveAndFlush(course);
    CoursePlace savedPlace =
        savedCourse.getCoursePlaces().stream()
            .filter(cp -> cp.getOrder() == 1)
            .findFirst()
            .orElseThrow();

    // then
    assertThat(savedPlace.getCoursePlaceId()).isPositive();
    assertThat(savedPlace.getPlaceId()).isEqualTo(10);
    assertThat(savedPlace.getOrder()).isEqualTo(1);
    assertThat(savedPlace.getStayMinute()).isEqualTo(60);
  }

  @Test
  @DisplayName("동일한 장소를 2회까지 추가하여 저장할 수 있다")
  void persistsDuplicatePlacesUpToTwice() {
    // given
    Course course =
        Course.createDraft(
            "member-1",
            "종로 데이트",
            CourseTransport.WALKING,
            LocalDateTime.now(),
            null,
            List.of(),
            LocalDateTime.now());
    course = courses.saveAndFlush(course);

    // when
    addPlace(course, 10, null, 60);
    addPlace(course, 10, null, 30);
    Course savedCourse = courses.saveAndFlush(course);

    // then
    List<CoursePlace> savedPlaces = savedCourse.getCoursePlaces();
    assertThat(savedPlaces).hasSize(2);
    assertThat(savedPlaces.get(0).getPlaceId()).isEqualTo(10);
    assertThat(savedPlaces.get(0).getOrder()).isEqualTo(1);
    assertThat(savedPlaces.get(0).getCoursePlaceId()).isPositive();
    assertThat(savedPlaces.get(1).getPlaceId()).isEqualTo(10);
    assertThat(savedPlaces.get(1).getOrder()).isEqualTo(2);
    assertThat(savedPlaces.get(1).getCoursePlaceId()).isPositive();
    assertThat(savedPlaces.get(0).getCoursePlaceId())
        .isNotEqualTo(savedPlaces.get(1).getCoursePlaceId());
  }

  @Test
  @DisplayName("코스 장소의 방문 순서를 변경하고 저장하면 DB 순서가 갱신된다")
  void reordersCoursePlacesAndPersists() {
    // given
    Course course =
        Course.createDraft(
            "member-1",
            "종로 데이트",
            CourseTransport.WALKING,
            LocalDateTime.now(),
            null,
            List.of(),
            LocalDateTime.now());
    addPlace(course, 10, null, 60);
    addPlace(course, 20, null, 30);
    addPlace(course, 30, null, 45);
    course = courses.saveAndFlush(course);

    int id1 = course.getCoursePlaces().get(0).getCoursePlaceId();
    int id2 = course.getCoursePlaces().get(1).getCoursePlaceId();
    int id3 = course.getCoursePlaces().get(2).getCoursePlaceId();

    // when: [id3, id1, id2] 순서로 변경
    course.getCoursePlaces().get(2).setOrder(-1);
    course.getCoursePlaces().get(0).setOrder(-2);
    course.getCoursePlaces().get(1).setOrder(-3);
    courses.flush();
    course.getCoursePlaces().get(2).setOrder(1);
    course.getCoursePlaces().get(0).setOrder(2);
    course.getCoursePlaces().get(1).setOrder(3);
    Course savedCourse = courses.saveAndFlush(course);

    // then
    Map<Integer, Integer> orderMap =
        savedCourse.getCoursePlaces().stream()
            .collect(
                java.util.stream.Collectors.toMap(
                    CoursePlace::getCoursePlaceId, CoursePlace::getOrder));
    assertThat(orderMap.get(id3)).isEqualTo(1);
    assertThat(orderMap.get(id1)).isEqualTo(2);
    assertThat(orderMap.get(id2)).isEqualTo(3);
  }

  private CoursePlace addPlace(
      Course course, int placeId, Integer targetOrder, Integer stayMinute) {
    int maxOrder =
        course.getCoursePlaces().stream().mapToInt(CoursePlace::getOrder).max().orElse(0);
    int assignedOrder =
        (targetOrder == null || targetOrder > maxOrder) ? maxOrder + 1 : Math.max(1, targetOrder);
    CoursePlace cp = CoursePlace.create(course, placeId, assignedOrder, stayMinute);
    course.getCoursePlaces().add(cp);
    return cp;
  }

  @Test
  @DisplayName("임시저장 코스의 생성 조건을 수정하면 변경 사항이 DB에 반영된다")
  void updatesConditionsSuccessfully() {
    // given
    Course course =
        Course.createDraft(
            "member-1",
            "내 코스",
            CourseTransport.CAR,
            LocalDateTime.of(2026, 12, 1, 10, 0),
            LocalDateTime.of(2026, 12, 1, 14, 0),
            List.of(),
            LocalDateTime.of(2026, 11, 24, 9, 0));
    course = courses.saveAndFlush(course);
    int courseId = course.getCourseId();
    LocalDateTime calculatedAt = LocalDateTime.of(2026, 11, 24, 10, 0);
    courses.updateTimeEstimate(
        courseId, 30, 90, 1L, calculatedAt, calculatedAt.plusHours(24), calculatedAt);
    entities.clear();

    LocalDateTime newStartAt = LocalDateTime.of(2026, 12, 2, 9, 0);
    LocalDateTime newEndAt = LocalDateTime.of(2026, 12, 2, 18, 0);
    LocalDateTime updatedAt = LocalDateTime.of(2026, 11, 24, 15, 0);

    // when
    int updatedCount =
        courses.updateConditions(
            courseId, newStartAt, newEndAt, CourseTransport.PUBLIC_TRANSPORT, updatedAt);
    entities.clear();

    // then
    assertThat(updatedCount).isEqualTo(1);
    Course updated = courses.findById(courseId).orElseThrow();
    assertThat(updated.getStartAt()).isEqualTo(newStartAt);
    assertThat(updated.getEndAt()).isEqualTo(newEndAt);
    assertThat(updated.getTransport()).isEqualTo(CourseTransport.PUBLIC_TRANSPORT);
    assertThat(updated.getVersion()).isEqualTo(2L);
    assertThat(updated.getTotalTravelMinutes()).isNull();
    assertThat(updated.getEstimatedTotalMinutes()).isNull();
    assertThat(updated.getTimeEstimateVersion()).isNull();
    assertThat(updated.getTimeCalculatedAt()).isNull();
    assertThat(updated.getTimeExpiresAt()).isNull();
    assertThat(updated.getUpdatedAt()).isEqualTo(updatedAt);
  }

  @Test
  @DisplayName("임시저장 코스의 이동수단을 변경하면 변경 사항이 DB에 반영된다")
  void updatesTransportSuccessfully() {
    // given
    Course course =
        Course.createDraft(
            "member-1",
            "내 코스",
            CourseTransport.CAR,
            LocalDateTime.of(2026, 12, 1, 10, 0),
            LocalDateTime.of(2026, 12, 1, 14, 0),
            List.of(),
            LocalDateTime.of(2026, 11, 24, 9, 0));
    course = courses.saveAndFlush(course);
    int courseId = course.getCourseId();
    LocalDateTime calculatedAt = LocalDateTime.of(2026, 11, 24, 10, 0);
    courses.updateTimeEstimate(
        courseId, 30, 90, 1L, calculatedAt, calculatedAt.plusHours(24), calculatedAt);
    entities.clear();

    LocalDateTime updatedAt = LocalDateTime.of(2026, 11, 24, 16, 0);

    // when
    int updatedCount = courses.updateTransport(courseId, CourseTransport.WALKING, updatedAt);
    entities.clear();

    // then
    assertThat(updatedCount).isEqualTo(1);
    Course updated = courses.findById(courseId).orElseThrow();
    assertThat(updated.getTransport()).isEqualTo(CourseTransport.WALKING);
    assertThat(updated.getVersion()).isEqualTo(2L);
    assertThat(updated.getTotalTravelMinutes()).isNull();
    assertThat(updated.getEstimatedTotalMinutes()).isNull();
    assertThat(updated.getTimeEstimateVersion()).isNull();
    assertThat(updated.getTimeCalculatedAt()).isNull();
    assertThat(updated.getTimeExpiresAt()).isNull();
    assertThat(updated.getUpdatedAt()).isEqualTo(updatedAt);
  }

  @Test
  @DisplayName("공개·확정·미삭제 코스를 지역, 콘셉트, 이동수단 조건 및 정렬에 맞게 페이지 조회한다")
  void findsPublicActiveCoursesWithFilters() {
    // given
    jdbc.update("insert into theme (theme_id, name) values (1, '로맨틱'), (2, '아늑함'), (3, '감성적')");
    List<Theme> romanticThemes = courses.findThemesByNames(List.of("로맨틱", "아늑함"));
    List<Theme> emotionalThemes = courses.findThemesByNames(List.of("감성적"));

    LocalDateTime now = LocalDateTime.of(2026, 11, 25, 10, 0);
    Course matchCourse =
        Course.createDraft(
            "member-1", "행궁동 로맨틱 코스", CourseTransport.WALKING, now, null, romanticThemes, now);
    ReflectionTestUtils.setField(matchCourse, "status", CourseStatus.ACTIVE);
    ReflectionTestUtils.setField(matchCourse, "visibility", CourseVisibility.PUBLIC);
    ReflectionTestUtils.setField(matchCourse, "viewCount", 50);
    matchCourse.getRegions().add(RegionCourse.create(matchCourse, 7));
    courses.saveAndFlush(matchCourse);

    Course privateCourse =
        Course.createDraft(
            "member-1", "비공개 코스", CourseTransport.WALKING, now, null, romanticThemes, now);
    ReflectionTestUtils.setField(privateCourse, "status", CourseStatus.ACTIVE);
    ReflectionTestUtils.setField(privateCourse, "visibility", CourseVisibility.PRIVATE);
    privateCourse.getRegions().add(RegionCourse.create(privateCourse, 7));
    courses.saveAndFlush(privateCourse);

    Course otherThemeCourse =
        Course.createDraft(
            "member-1", "다른 콘셉트 코스", CourseTransport.WALKING, now, null, emotionalThemes, now);
    ReflectionTestUtils.setField(otherThemeCourse, "status", CourseStatus.ACTIVE);
    ReflectionTestUtils.setField(otherThemeCourse, "visibility", CourseVisibility.PUBLIC);
    otherThemeCourse.getRegions().add(RegionCourse.create(otherThemeCourse, 7));
    courses.saveAndFlush(otherThemeCourse);
    entities.clear();

    // when
    Page<Course> page =
        courses.findPublicActiveCourses(
            List.of(7),
            true,
            List.of("로맨틱"),
            true,
            CourseTransport.WALKING,
            PageRequest.of(
                0, 20, Sort.by(Sort.Order.desc("viewCount"), Sort.Order.desc("courseId"))));

    // then
    assertThat(page.getTotalElements()).isEqualTo(1L);
    assertThat(page.getContent()).hasSize(1);
    assertThat(page.getContent().getFirst().getTitle()).isEqualTo("행궁동 로맨틱 코스");
  }

  @Test
  @DisplayName("시간 구간 검색은 미만료 예상시간의 분 경계와 만료·미확인 코스를 구분한다")
  void filtersByNonExpiredEstimatedTotalMinutesBoundaries() {
    // given
    LocalDateTime now = LocalDateTime.of(2026, 12, 1, 12, 0);
    LocalDateTime futureExpiresAt = now.plusHours(12);
    LocalDateTime expiredAt = now.minusMinutes(1);
    for (Integer minutes : List.of(120, 121, 240, 241)) {
      Course course =
          Course.createDraft(
              "member-1",
              minutes.toString(),
              CourseTransport.CAR,
              now,
              now.plusHours(1),
              List.of(),
              now);
      ReflectionTestUtils.setField(course, "status", CourseStatus.ACTIVE);
      ReflectionTestUtils.setField(course, "visibility", CourseVisibility.PUBLIC);
      ReflectionTestUtils.setField(course, "estimatedTotalMinutes", minutes);
      ReflectionTestUtils.setField(course, "timeExpiresAt", futureExpiresAt);
      courses.save(course);
    }
    Course missing =
        Course.createDraft(
            "member-1", "미입력", CourseTransport.CAR, now, now.plusHours(1), List.of(), now);
    ReflectionTestUtils.setField(missing, "status", CourseStatus.ACTIVE);
    ReflectionTestUtils.setField(missing, "visibility", CourseVisibility.PUBLIC);
    courses.save(missing);

    Course expired =
        Course.createDraft(
            "member-1", "만료", CourseTransport.CAR, now, now.plusHours(1), List.of(), now);
    ReflectionTestUtils.setField(expired, "status", CourseStatus.ACTIVE);
    ReflectionTestUtils.setField(expired, "visibility", CourseVisibility.PUBLIC);
    ReflectionTestUtils.setField(expired, "estimatedTotalMinutes", 90);
    ReflectionTestUtils.setField(expired, "timeExpiresAt", expiredAt);
    courses.save(expired);

    Course missingExpiry =
        Course.createDraft(
            "member-1", "만료시각없음", CourseTransport.CAR, now, now.plusHours(1), List.of(), now);
    ReflectionTestUtils.setField(missingExpiry, "status", CourseStatus.ACTIVE);
    ReflectionTestUtils.setField(missingExpiry, "visibility", CourseVisibility.PUBLIC);
    ReflectionTestUtils.setField(missingExpiry, "estimatedTotalMinutes", 180);
    courses.saveAndFlush(missingExpiry);
    PageRequest pageable = PageRequest.of(0, 1, Sort.by("courseId"));

    // when
    Page<Course> under =
        courses.findPublicActiveCoursesInDuration(
            List.of(-1), false, List.of(""), false, null, null, 120, now, pageable);
    Page<Course> middle =
        courses.findPublicActiveCoursesInDuration(
            List.of(-1), false, List.of(""), false, null, 120, 240, now, pageable);
    Page<Course> over =
        courses.findPublicActiveCoursesInDuration(
            List.of(-1), false, List.of(""), false, null, 240, null, now, pageable);

    // then
    assertThat(under.getTotalElements()).isEqualTo(1);
    assertThat(under.getContent()).extracting(Course::getTitle).containsExactly("120");
    assertThat(middle.getTotalElements()).isEqualTo(2);
    assertThat(middle.getContent()).extracting(Course::getTitle).containsExactly("121");
    assertThat(over.getTotalElements()).isEqualTo(1);
    assertThat(over.getContent()).extracting(Course::getTitle).containsExactly("241");
  }

  @Test
  @DisplayName("임시저장 코스 목록 조회는 본인의 삭제되지 않은 DRAFT만 최근 수정·생성순과 오래된순으로 조회한다")
  void findsOnlyOwnNonDeletedDraftsOrderedBySavedAt() {
    // given
    LocalDateTime baseTime = LocalDateTime.of(2026, 12, 1, 10, 0);
    Course oldestCreatedUpdatedLater =
        Course.createDraft("member-1", "먼저 생성 후 나중에 수정", null, null, null, List.of(), baseTime);
    ReflectionTestUtils.setField(oldestCreatedUpdatedLater, "updatedAt", baseTime.plusHours(5));
    courses.save(oldestCreatedUpdatedLater);

    Course middleDraft =
        Course.createDraft(
            "member-1", "중간 생성 미수정", null, null, null, List.of(), baseTime.plusHours(2));
    courses.save(middleDraft);

    Course activeCourse =
        Course.createDraft(
            "member-1",
            "확정 코스",
            CourseTransport.CAR,
            baseTime,
            baseTime.plusHours(2),
            List.of(),
            baseTime);
    ReflectionTestUtils.setField(activeCourse, "status", CourseStatus.ACTIVE);
    courses.save(activeCourse);

    Course deletedDraft =
        Course.createDraft("member-1", "삭제된 임시저장", null, null, null, List.of(), baseTime);
    ReflectionTestUtils.setField(deletedDraft, "deletedAt", baseTime.plusHours(1));
    courses.save(deletedDraft);

    Course otherMemberDraft =
        Course.createDraft("member-2", "타인의 임시저장", null, null, null, List.of(), baseTime);
    courses.saveAndFlush(otherMemberDraft);
    entities.clear();

    PageRequest pageable = PageRequest.of(0, 20);

    // when
    Page<Course> latest = courses.findDraftsByMemberIdLatest("member-1", pageable);
    Page<Course> oldest = courses.findDraftsByMemberIdOldest("member-1", pageable);

    // then
    assertThat(latest.getTotalElements()).isEqualTo(2L);
    assertThat(latest.getContent())
        .extracting(Course::getCourseId)
        .containsExactly(oldestCreatedUpdatedLater.getCourseId(), middleDraft.getCourseId());
    assertThat(oldest.getTotalElements()).isEqualTo(2L);
    assertThat(oldest.getContent())
        .extracting(Course::getCourseId)
        .containsExactly(middleDraft.getCourseId(), oldestCreatedUpdatedLater.getCourseId());
  }

  @Test
  @DisplayName("임시저장 코스의 버전과 이동수단을 updateDraft로 갱신하고 영속화한다")
  void updatesDraftVersionAndFieldsViaUpdateDraft() {
    // given
    LocalDateTime createdAt = LocalDateTime.of(2026, 12, 1, 10, 0);
    Course draft = Course.createDraftForSave("member-1", null, createdAt);
    draft.getCoursePlaces().add(CoursePlace.create(draft, 12, 1, 30));
    draft.getCoursePlaces().add(CoursePlace.create(draft, 34, 2, 45));
    Course saved = courses.saveAndFlush(draft);
    int courseId = saved.getCourseId();
    int firstCoursePlaceId = saved.getCoursePlaces().get(0).getCoursePlaceId();
    int secondCoursePlaceId = saved.getCoursePlaces().get(1).getCoursePlaceId();
    entities.clear();

    LocalDateTime updatedAt = LocalDateTime.of(2026, 12, 1, 10, 5);

    // when
    Course locked = courses.findByIdAndMemberIdForUpdate(courseId, "member-1").orElseThrow();
    locked.getCoursePlaces().forEach(cp -> cp.setOrder(-cp.getOrder()));
    courses.saveAndFlush(locked);
    locked.getCoursePlaces().stream()
        .filter(cp -> cp.getCoursePlaceId() == secondCoursePlaceId)
        .findFirst()
        .orElseThrow()
        .setOrder(1);
    locked.getCoursePlaces().stream()
        .filter(cp -> cp.getCoursePlaceId() == firstCoursePlaceId)
        .findFirst()
        .orElseThrow()
        .setOrder(2);
    courses.saveAndFlush(locked);
    courses.updateDraft(
        courseId, CourseTransport.WALKING, 2L, null, null, null, null, null, updatedAt);
    entities.clear();

    // then
    Course reloaded = courses.findByIdWithPlaces(courseId).orElseThrow();
    assertThat(reloaded.getVersion()).isEqualTo(2L);
    assertThat(reloaded.getTransport()).isEqualTo(CourseTransport.WALKING);
    assertThat(reloaded.getStartAt()).isNull();
    assertThat(reloaded.getEndAt()).isNull();
    assertThat(reloaded.getUpdatedAt()).isEqualTo(updatedAt);
    assertThat(reloaded.getCoursePlaces())
        .extracting(CoursePlace::getCoursePlaceId, CoursePlace::getOrder)
        .containsExactlyInAnyOrder(tuple(secondCoursePlaceId, 1), tuple(firstCoursePlaceId, 2));
  }

  @Test
  @DisplayName("예상 이동시간 스냅샷을 updateTimeEstimate로 저장하면 편집 버전은 유지되고 시간 컬럼이 영속화된다")
  void persistsTimeEstimateSnapshotWithoutChangingVersion() {
    // given
    LocalDateTime createdAt = LocalDateTime.of(2026, 12, 1, 10, 0);
    Course draft = Course.createDraftForSave("member-1", CourseTransport.WALKING, createdAt);
    Course saved = courses.saveAndFlush(draft);
    int courseId = saved.getCourseId();
    entities.clear();

    LocalDateTime calculatedAt = LocalDateTime.of(2026, 12, 1, 10, 5);
    LocalDateTime expiresAt = calculatedAt.plusHours(24);
    LocalDateTime updatedAt = LocalDateTime.of(2026, 12, 1, 10, 6);

    // when
    courses.updateTimeEstimate(courseId, 25, 115, 1L, calculatedAt, expiresAt, updatedAt);
    entities.clear();

    // then
    Course reloaded = courses.findById(courseId).orElseThrow();
    assertThat(reloaded.getVersion()).isEqualTo(1L);
    assertThat(reloaded.getTotalTravelMinutes()).isEqualTo(25);
    assertThat(reloaded.getEstimatedTotalMinutes()).isEqualTo(115);
    assertThat(reloaded.getTimeEstimateVersion()).isEqualTo(1L);
    assertThat(reloaded.getTimeCalculatedAt()).isEqualTo(calculatedAt);
    assertThat(reloaded.getTimeExpiresAt()).isEqualTo(expiresAt);
    assertThat(reloaded.getUpdatedAt()).isEqualTo(updatedAt);
  }

  @Test
  @DisplayName("등록된 전체 콘셉트를 식별자 오름차순으로 조회한다")
  void findsAllThemesOrderedByThemeIdAsc() {
    // given
    jdbc.update("insert into theme (theme_id, name) values (3, '감성적'), (1, '로맨틱'), (2, '아늑함')");

    // when
    List<Theme> themes = courses.findAllThemes();

    // then
    assertThat(themes).extracting(Theme::getName).containsExactly("로맨틱", "아늑함", "감성적");
  }

  @Test
  @DisplayName("임시저장 코스를 confirmCourse로 확정하면 제목·소개글·유의사항·상태·공개범위가 영속화된다")
  void confirmsCourseAndPersistsGeneratedFields() {
    // given
    LocalDateTime createdAt = LocalDateTime.of(2026, 12, 1, 10, 0);
    Course draft = Course.createDraftForSave("member-1", CourseTransport.WALKING, createdAt);
    Course saved = courses.saveAndFlush(draft);
    int courseId = saved.getCourseId();
    entities.clear();
    LocalDateTime confirmedAt = LocalDateTime.of(2026, 12, 1, 11, 30);

    // when
    int updatedCount =
        courses.confirmCourse(
            courseId,
            "성수 카페 외 1곳 코스",
            "성수 카페 -> 서울숲 순서로 둘러보는 데이트 코스입니다.",
            List.of("주말 방문 전 예약을 확인하세요.", "편한 신발을 추천합니다."),
            CourseStatus.ACTIVE,
            CourseVisibility.PUBLIC,
            confirmedAt);
    entities.clear();

    // then
    assertThat(updatedCount).isEqualTo(1);
    Course reloaded = courses.findById(courseId).orElseThrow();
    assertThat(reloaded.getTitle()).isEqualTo("성수 카페 외 1곳 코스");
    assertThat(reloaded.getCourseSummary()).isEqualTo("성수 카페 -> 서울숲 순서로 둘러보는 데이트 코스입니다.");
    assertThat(reloaded.getBeforeVisit()).containsExactly("주말 방문 전 예약을 확인하세요.", "편한 신발을 추천합니다.");
    assertThat(reloaded.getStatus()).isEqualTo(CourseStatus.ACTIVE);
    assertThat(reloaded.getVisibility()).isEqualTo(CourseVisibility.PUBLIC);
    assertThat(reloaded.getUpdatedAt()).isEqualTo(confirmedAt);
  }

  @Test
  @DisplayName("레포지토리에서 예상시간 스냅샷을 무효화하면 DB의 스냅샷이 비워지고 버전이 증가한다")
  void persistsTimeEstimateInvalidationAndVersionIncrement() {
    // given
    LocalDateTime createdAt = LocalDateTime.of(2026, 12, 1, 10, 0);
    Course course = Course.createDraftForSave("member-1", CourseTransport.WALKING, createdAt);
    course = courses.saveAndFlush(course);
    int courseId = course.getCourseId();
    LocalDateTime calculatedAt = LocalDateTime.of(2026, 12, 1, 10, 5);
    courses.updateTimeEstimate(
        courseId, 30, 90, 1L, calculatedAt, calculatedAt.plusHours(24), calculatedAt);
    entities.clear();

    // when
    LocalDateTime updatedAt = LocalDateTime.of(2026, 12, 1, 11, 0);
    int updatedCount = courses.invalidateTimeEstimate(courseId, updatedAt);
    entities.clear();

    // then
    assertThat(updatedCount).isEqualTo(1);
    Course reloaded = courses.findById(courseId).orElseThrow();
    assertThat(reloaded.getVersion()).isEqualTo(2L);
    assertThat(reloaded.getTotalTravelMinutes()).isNull();
    assertThat(reloaded.getEstimatedTotalMinutes()).isNull();
    assertThat(reloaded.getTimeEstimateVersion()).isNull();
    assertThat(reloaded.getTimeCalculatedAt()).isNull();
    assertThat(reloaded.getTimeExpiresAt()).isNull();
    assertThat(reloaded.getUpdatedAt()).isEqualTo(updatedAt);
  }

  @Test
  @DisplayName("이전 확정 요청의 해제는 새 요청을 해제하지 않는다")
  void releasesOnlyMatchingConfirmationRequest() {
    // given
    Course course =
        Course.createDraftForSave("member-1", CourseTransport.WALKING, LocalDateTime.now());
    UUID previousRequestId = UUID.randomUUID();
    UUID currentRequestId = UUID.randomUUID();
    course.beginConfirmation(currentRequestId, Instant.now().plusSeconds(60));
    int courseId = courses.saveAndFlush(course).getCourseId();
    entities.clear();

    // when
    int oldReleaseCount = courses.releaseConfirmation(courseId, previousRequestId);
    Course reloaded = courses.findById(courseId).orElseThrow();

    // then
    assertThat(oldReleaseCount).isZero();
    assertThat(reloaded.ownsConfirmation(currentRequestId, Instant.now())).isTrue();
    assertThat(courses.releaseConfirmation(courseId, currentRequestId)).isEqualTo(1);
    assertThat(courses.findById(courseId).orElseThrow().isConfirmationInProgress(Instant.now()))
        .isFalse();
  }
}
