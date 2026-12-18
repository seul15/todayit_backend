package com.todayit.course.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.todayit.course.entity.Course;
import com.todayit.course.entity.CoursePlace;
import com.todayit.course.entity.CourseStatus;
import com.todayit.course.entity.CourseTransport;
import com.todayit.course.entity.CourseVisibility;
import com.todayit.course.entity.RegionCourse;
import com.todayit.course.entity.Theme;
import com.todayit.course.exception.CourseErrorCode;
import com.todayit.course.exception.CourseException;
import com.todayit.course.repository.CourseMemberLikeRepository;
import com.todayit.course.repository.CourseRepository;
import com.todayit.course.repository.CourseScrapRepository;
import com.todayit.course.service.command.AddCoursePlaceCommand;
import com.todayit.course.service.command.ConfirmCourseCommand;
import com.todayit.course.service.command.CreateCourseCommand;
import com.todayit.course.service.command.SaveCourseDraftCommand;
import com.todayit.course.service.command.SaveCourseDraftPlaceCommand;
import com.todayit.course.service.command.SaveCourseDraftTimeEstimateCommand;
import com.todayit.course.service.command.UpdateCourseConditionsCommand;
import com.todayit.course.service.command.UpdateCoursePlaceOrdersCommand;
import com.todayit.course.service.model.AddCoursePlaceEntities;
import com.todayit.course.service.model.ConfirmCourseResult;
import com.todayit.course.service.model.CourseConfirmPreparation;
import com.todayit.course.service.model.CourseLikeResult;
import com.todayit.course.service.model.CourseScrapResult;
import com.todayit.course.service.model.CreateCourseResult;
import com.todayit.course.service.model.SaveCourseDraftResult;
import com.todayit.course.service.model.UpdateCourseTransportResult;
import com.todayit.course.service.model.UpdateCourseVisibilityResult;
import com.todayit.recommendation.ai.CourseSummaryGenerationResult;
import com.todayit.region.exception.RegionErrorCode;
import com.todayit.region.exception.RegionException;
import com.todayit.region.service.RegionQueryService;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class CourseCommandServiceTest {
  @Mock private CourseRepository courses;
  @Mock private CourseMemberLikeRepository courseMemberLikeRepository;
  @Mock private CourseScrapRepository courseScrapRepository;
  @Mock private RegionQueryService regionQueryService;
  @InjectMocks private CourseCommandService service;

  @Test
  @DisplayName("코스를 생성하면 저장된 DRAFT의 courseId를 반환한다")
  void createsDraftWithoutGeneratedContent() {
    // given
    when(courses.findThemesByNames(List.of("감성적"))).thenReturn(List.of(mock(Theme.class)));
    when(courses.save(any(Course.class))).thenAnswer(invocation -> invocation.getArgument(0));

    // when
    CreateCourseResult result = service.createCourse("member-1", command());

    // then
    assertThat(result.courseId()).isEqualTo(0);
  }

  @Test
  @DisplayName("지원하지 않는 콘셉트는 저장 전에 거부한다")
  void rejectsUnknownTheme() {
    // given
    when(courses.findThemesByNames(List.of("감성적"))).thenReturn(List.of());

    // when
    CourseException exception =
        assertThrows(CourseException.class, () -> service.createCourse("member-1", command()));

    // then
    assertThat(exception.getErrorCode()).isEqualTo(CourseErrorCode.UNSUPPORTED_THEME);
    verify(courses, never()).save(any());
  }

  @Test
  @DisplayName("코스에 장소를 추가하면 저장 후 생성된 장소 정보를 반환한다")
  void addsPlaceSuccessfully() {
    // given
    Course course =
        Course.createDraft(
            "member-1",
            "코스",
            CourseTransport.WALKING,
            LocalDateTime.of(2026, 12, 1, 10, 0),
            null,
            List.of(),
            LocalDateTime.now());
    when(courses.findByIdAndMemberIdForUpdate(1, "member-1")).thenReturn(Optional.of(course));
    when(courses.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));

    // when
    AddCoursePlaceCommand command = new AddCoursePlaceCommand(1, 10, null, 60);
    AddCoursePlaceEntities result = service.addPlace("member-1", command);

    // then
    assertThat(result.addedPlace().getPlaceId()).isEqualTo(10);
    assertThat(result.addedPlace().getOrder()).isEqualTo(1);
    assertThat(result.addedPlace().getStayMinute()).isEqualTo(60);
    assertThat(result.places()).hasSize(1);
    verify(courses).saveAndFlush(course);
  }

  @Test
  @DisplayName("동일한 장소를 2회까지 추가하는 것은 허용된다")
  void allowsAddingSamePlaceUpToTwice() {
    // given
    Course course =
        Course.createDraft(
            "member-1",
            "코스",
            CourseTransport.WALKING,
            LocalDateTime.of(2026, 12, 1, 10, 0),
            null,
            List.of(),
            LocalDateTime.now());
    addPlace(course, 10, null, 60);
    when(courses.findByIdAndMemberIdForUpdate(1, "member-1")).thenReturn(Optional.of(course));
    when(courses.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));

    // when
    AddCoursePlaceCommand command = new AddCoursePlaceCommand(1, 10, null, 45);
    AddCoursePlaceEntities result = service.addPlace("member-1", command);

    // then
    assertThat(result.addedPlace().getPlaceId()).isEqualTo(10);
    assertThat(result.addedPlace().getOrder()).isEqualTo(2);
    assertThat(result.addedPlace().getStayMinute()).isEqualTo(45);
    assertThat(result.places()).hasSize(2);
    verify(courses).saveAndFlush(course);
  }

  @Test
  @DisplayName("동일한 장소를 3회 추가하려고 하면 예외가 발생한다")
  void rejectsAddingSamePlaceMoreThanTwice() {
    // given
    Course course =
        Course.createDraft(
            "member-1",
            "코스",
            CourseTransport.WALKING,
            LocalDateTime.of(2026, 12, 1, 10, 0),
            null,
            List.of(),
            LocalDateTime.now());
    addPlace(course, 10, null, 60);
    addPlace(course, 10, null, 45);
    when(courses.findByIdAndMemberIdForUpdate(1, "member-1")).thenReturn(Optional.of(course));

    // when
    AddCoursePlaceCommand command = new AddCoursePlaceCommand(1, 10, null, 30);
    CourseException exception =
        assertThrows(CourseException.class, () -> service.addPlace("member-1", command));

    // then
    assertThat(exception.getErrorCode()).isEqualTo(CourseErrorCode.MAX_PLACE_DUPLICATION_EXCEEDED);
    verify(courses, never()).saveAndFlush(any());
  }

  @Test
  @DisplayName("코스가 존재하지 않으면 장소 추가 시 404 예외를 던진다")
  void rejectsAddingPlaceWhenCourseNotFound() {
    // given
    when(courses.findByIdAndMemberIdForUpdate(999, "member-1")).thenReturn(Optional.empty());

    // when
    AddCoursePlaceCommand command = new AddCoursePlaceCommand(999, 10, null, 60);
    CourseException exception =
        assertThrows(CourseException.class, () -> service.addPlace("member-1", command));

    // then
    assertThat(exception.getErrorCode()).isEqualTo(CourseErrorCode.NOT_FOUND);
    verify(courses, never()).saveAndFlush(any());
  }

  @Test
  @DisplayName("작성자가 아니면 장소 추가 시 404 예외를 던진다")
  void rejectsAddingPlaceWhenNotWriter() {
    // given
    when(courses.findByIdAndMemberIdForUpdate(1, "member-2")).thenReturn(Optional.empty());

    // when
    AddCoursePlaceCommand command = new AddCoursePlaceCommand(1, 10, null, 60);
    CourseException exception =
        assertThrows(CourseException.class, () -> service.addPlace("member-2", command));

    // then
    assertThat(exception.getErrorCode()).isEqualTo(CourseErrorCode.NOT_FOUND);
    verify(courses, never()).saveAndFlush(any());
  }

  @Test
  @DisplayName("코스 중간에 장소를 추가하면 이후 장소들의 순서가 1씩 밀린다")
  void addsPlaceAtSpecificOrderAndShiftsExistingPlaces() {
    // given
    Course course =
        Course.createDraft(
            "member-1",
            "코스",
            CourseTransport.WALKING,
            LocalDateTime.of(2026, 12, 1, 10, 0),
            null,
            List.of(),
            LocalDateTime.now());
    addPlace(course, 10, null, 60);
    addPlace(course, 20, null, 45);
    when(courses.findByIdAndMemberIdForUpdate(1, "member-1")).thenReturn(Optional.of(course));
    when(courses.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));

    // when
    AddCoursePlaceCommand command = new AddCoursePlaceCommand(1, 30, 2, 30);
    AddCoursePlaceEntities result = service.addPlace("member-1", command);

    // then
    assertThat(result.addedPlace().getPlaceId()).isEqualTo(30);
    assertThat(result.addedPlace().getOrder()).isEqualTo(2);
    assertThat(result.addedPlace().getStayMinute()).isEqualTo(30);
    assertThat(result.places()).hasSize(3);
    assertThat(course.getCoursePlaces().get(1).getOrder()).isEqualTo(3);
    verify(courses).flush();
    verify(courses).saveAndFlush(course);
  }

  @Test
  @DisplayName("모든 코스 장소 식별자가 유효하면 순서가 일괄 변경된다")
  void updatesPlaceOrdersSuccessfully() {
    // given
    Course course =
        Course.createDraft(
            "member-1",
            "코스",
            CourseTransport.WALKING,
            LocalDateTime.of(2026, 12, 1, 10, 0),
            null,
            List.of(),
            LocalDateTime.now());
    CoursePlace p1 = addPlace(course, 10, null, 60);
    CoursePlace p2 = addPlace(course, 20, null, 45);
    ReflectionTestUtils.setField(p1, "coursePlaceId", 101);
    ReflectionTestUtils.setField(p2, "coursePlaceId", 102);

    when(courses.findByIdAndMemberIdForUpdate(1, "member-1")).thenReturn(Optional.of(course));
    when(courses.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));

    // when
    UpdateCoursePlaceOrdersCommand command =
        new UpdateCoursePlaceOrdersCommand(1, List.of(102, 101));
    List<CoursePlace> result = service.updatePlaceOrders("member-1", command);

    // then
    assertThat(result).hasSize(2);
    assertThat(p2.getOrder()).isEqualTo(1);
    assertThat(p1.getOrder()).isEqualTo(2);
    verify(courses).flush();
    verify(courses).saveAndFlush(course);
  }

  @Test
  @DisplayName("순서 변경 요청에 코스 장소가 누락되거나 다른 장소가 포함되면 예외를 던진다")
  void rejectsUpdatePlaceOrdersWhenIdsMismatch() {
    // given
    Course course =
        Course.createDraft(
            "member-1",
            "코스",
            CourseTransport.WALKING,
            LocalDateTime.of(2026, 12, 1, 10, 0),
            null,
            List.of(),
            LocalDateTime.now());
    CoursePlace p1 = addPlace(course, 10, null, 60);
    ReflectionTestUtils.setField(p1, "coursePlaceId", 101);

    when(courses.findByIdAndMemberIdForUpdate(1, "member-1")).thenReturn(Optional.of(course));
    UpdateCoursePlaceOrdersCommand command =
        new UpdateCoursePlaceOrdersCommand(1, List.of(101, 999));

    // when
    CourseException exception =
        assertThrows(CourseException.class, () -> service.updatePlaceOrders("member-1", command));

    // then
    assertThat(exception.getErrorCode()).isEqualTo(CourseErrorCode.INVALID_ORDER);
    verify(courses, never()).saveAndFlush(any());
  }

  @Test
  @DisplayName("중간 순서의 장소를 삭제하면 뒤에 위치한 장소들의 순서가 1씩 앞당겨진다")
  void removesMiddlePlaceAndShiftsSubsequentOrders() {
    // given
    Course course =
        Course.createDraft(
            "member-1",
            "코스",
            CourseTransport.WALKING,
            LocalDateTime.of(2026, 12, 1, 10, 0),
            null,
            List.of(),
            LocalDateTime.now());
    CoursePlace p1 = addPlace(course, 10, null, 60);
    CoursePlace p2 = addPlace(course, 20, null, 45);
    CoursePlace p3 = addPlace(course, 30, null, 30);
    ReflectionTestUtils.setField(p1, "coursePlaceId", 101);
    ReflectionTestUtils.setField(p2, "coursePlaceId", 102);
    ReflectionTestUtils.setField(p3, "coursePlaceId", 103);

    when(courses.findByIdAndMemberIdForUpdate(1, "member-1")).thenReturn(Optional.of(course));
    when(courses.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));

    // when
    List<CoursePlace> remainingPlaces = service.removePlace("member-1", 1, 102);

    // then
    assertThat(remainingPlaces).hasSize(2);
    assertThat(p1.getOrder()).isEqualTo(1);
    assertThat(p3.getOrder()).isEqualTo(2);
    verify(courses).flush();
    verify(courses).saveAndFlush(course);
  }

  @Test
  @DisplayName("마지막 순서의 장소를 삭제하면 다른 장소의 순서 변경 없이 해당 장소만 삭제된다")
  void removesLastPlaceWithoutShiftingOrders() {
    // given
    Course course =
        Course.createDraft(
            "member-1",
            "코스",
            CourseTransport.WALKING,
            LocalDateTime.of(2026, 12, 1, 10, 0),
            null,
            List.of(),
            LocalDateTime.now());
    CoursePlace p1 = addPlace(course, 10, null, 60);
    CoursePlace p2 = addPlace(course, 20, null, 45);
    ReflectionTestUtils.setField(p1, "coursePlaceId", 101);
    ReflectionTestUtils.setField(p2, "coursePlaceId", 102);

    when(courses.findByIdAndMemberIdForUpdate(1, "member-1")).thenReturn(Optional.of(course));
    when(courses.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));

    // when
    List<CoursePlace> remainingPlaces = service.removePlace("member-1", 1, 102);

    // then
    assertThat(remainingPlaces).hasSize(1);
    assertThat(p1.getOrder()).isEqualTo(1);
    verify(courses, never()).flush();
    verify(courses).saveAndFlush(course);
  }

  @Test
  @DisplayName("코스의 유일한 장소를 삭제해도 코스는 삭제되지 않고 빈 DRAFT 상태로 유지된다")
  void keepsEmptyDraftCourseWhenRemovingOnlyPlace() {
    // given
    Course course =
        Course.createDraft(
            "member-1",
            "코스",
            CourseTransport.WALKING,
            LocalDateTime.of(2026, 12, 1, 10, 0),
            null,
            List.of(),
            LocalDateTime.now());
    CoursePlace p1 = addPlace(course, 10, null, 60);
    ReflectionTestUtils.setField(p1, "coursePlaceId", 101);

    when(courses.findByIdAndMemberIdForUpdate(1, "member-1")).thenReturn(Optional.of(course));
    when(courses.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));

    // when
    List<CoursePlace> remainingPlaces = service.removePlace("member-1", 1, 101);

    // then
    assertThat(remainingPlaces).isEmpty();
    assertThat(course.getCoursePlaces()).isEmpty();
    assertThat(course.getStatus()).isEqualTo(CourseStatus.DRAFT);
    verify(courses).saveAndFlush(course);
  }

  @Test
  @DisplayName("장소 삭제 시 코스가 존재하지 않으면 404 예외를 던진다")
  void rejectsRemovePlaceWhenCourseNotFound() {
    // given
    when(courses.findByIdAndMemberIdForUpdate(999, "member-1")).thenReturn(Optional.empty());

    // when
    CourseException exception =
        assertThrows(CourseException.class, () -> service.removePlace("member-1", 999, 101));

    // then
    assertThat(exception.getErrorCode()).isEqualTo(CourseErrorCode.NOT_FOUND);
    verify(courses, never()).saveAndFlush(any());
  }

  @Test
  @DisplayName("장소 삭제 시 작성자가 아니면 404 예외를 던진다")
  void rejectsRemovePlaceWhenNotWriter() {
    // given
    when(courses.findByIdAndMemberIdForUpdate(1, "member-2")).thenReturn(Optional.empty());

    // when
    CourseException exception =
        assertThrows(CourseException.class, () -> service.removePlace("member-2", 1, 101));

    // then
    assertThat(exception.getErrorCode()).isEqualTo(CourseErrorCode.NOT_FOUND);
    verify(courses, never()).saveAndFlush(any());
  }

  @Test
  @DisplayName("코스 내에 존재하지 않는 장소 식별자 삭제 요청 시 404 예외를 던진다")
  void rejectsRemovePlaceWhenPlaceNotFoundInCourse() {
    // given
    Course course =
        Course.createDraft(
            "member-1",
            "코스",
            CourseTransport.WALKING,
            LocalDateTime.of(2026, 12, 1, 10, 0),
            null,
            List.of(),
            LocalDateTime.now());
    CoursePlace p1 = addPlace(course, 10, null, 60);
    ReflectionTestUtils.setField(p1, "coursePlaceId", 101);

    when(courses.findByIdAndMemberIdForUpdate(1, "member-1")).thenReturn(Optional.of(course));

    // when
    CourseException exception =
        assertThrows(CourseException.class, () -> service.removePlace("member-1", 1, 999));

    // then
    assertThat(exception.getErrorCode()).isEqualTo(CourseErrorCode.COURSE_PLACE_NOT_FOUND);
    verify(courses, never()).saveAndFlush(any());
  }

  @Test
  @DisplayName("코스 삭제 시 작성자의 코스이면 DB에서 영구 물리 삭제한다")
  void deletesCoursePermanentlyWhenWriter() {
    // given
    Course course =
        Course.createDraft(
            "member-1",
            "삭제할 코스",
            CourseTransport.WALKING,
            LocalDateTime.of(2026, 12, 1, 10, 0),
            null,
            List.of(),
            LocalDateTime.now());
    when(courses.findByIdAndMemberIdForUpdate(1, "member-1")).thenReturn(Optional.of(course));

    // when
    service.deleteCourse("member-1", 1);

    // then
    verify(courses).delete(course);
    verify(courses).flush();
  }

  @Test
  @DisplayName("코스 삭제 시 코스가 존재하지 않으면 404 예외를 던진다")
  void rejectsDeleteCourseWhenNotFound() {
    // given
    when(courses.findByIdAndMemberIdForUpdate(999, "member-1")).thenReturn(Optional.empty());

    // when
    CourseException exception =
        assertThrows(CourseException.class, () -> service.deleteCourse("member-1", 999));

    // then
    assertThat(exception.getErrorCode()).isEqualTo(CourseErrorCode.NOT_FOUND);
    verify(courses, never()).delete(any());
  }

  @Test
  @DisplayName("코스 삭제 시 작성자가 아니면 404 예외를 던진다")
  void rejectsDeleteCourseWhenNotWriter() {
    // given
    when(courses.findByIdAndMemberIdForUpdate(1, "member-2")).thenReturn(Optional.empty());

    // when
    CourseException exception =
        assertThrows(CourseException.class, () -> service.deleteCourse("member-2", 1));

    // then
    assertThat(exception.getErrorCode()).isEqualTo(CourseErrorCode.NOT_FOUND);
    verify(courses, never()).delete(any());
  }

  @Test
  @DisplayName("코스 삭제 시 이미 탈퇴/제재로 삭제된 코스이면 404 예외를 던진다")
  void rejectsDeleteCourseWhenAlreadyDeleted() {
    // given
    Course course =
        Course.createDraft(
            "member-1",
            "삭제된 코스",
            CourseTransport.WALKING,
            LocalDateTime.of(2026, 12, 1, 10, 0),
            null,
            List.of(),
            LocalDateTime.now());
    ReflectionTestUtils.setField(course, "status", CourseStatus.DELETED);
    when(courses.findByIdAndMemberIdForUpdate(1, "member-1")).thenReturn(Optional.of(course));

    // when
    CourseException exception =
        assertThrows(CourseException.class, () -> service.deleteCourse("member-1", 1));

    // then
    assertThat(exception.getErrorCode()).isEqualTo(CourseErrorCode.NOT_FOUND);
    verify(courses, never()).delete(any());
  }

  @Test
  @DisplayName("공개 확정 코스를 복사하면 장소 순서는 유지되고 체류시간/이동수단 등은 초기화된 새 DRAFT를 생성한다")
  void copiesPublicActiveCourseSuccessfully() {
    // given
    Course sourceCourse =
        Course.createDraft(
            "member-1",
            "원본 코스",
            CourseTransport.WALKING,
            LocalDateTime.of(2026, 12, 1, 10, 0),
            LocalDateTime.of(2026, 12, 1, 14, 0),
            List.of(),
            LocalDateTime.now());
    ReflectionTestUtils.setField(sourceCourse, "courseId", 1);
    ReflectionTestUtils.setField(sourceCourse, "status", CourseStatus.ACTIVE);
    ReflectionTestUtils.setField(sourceCourse, "visibility", CourseVisibility.PUBLIC);

    CoursePlace p1 = addPlace(sourceCourse, 10, 1, 60);
    CoursePlace p2 = addPlace(sourceCourse, 20, 2, 45);
    ReflectionTestUtils.setField(p1, "coursePlaceId", 101);
    ReflectionTestUtils.setField(p2, "coursePlaceId", 102);

    when(courses.findByIdWithPlaces(1)).thenReturn(Optional.of(sourceCourse));
    when(courses.save(any(Course.class)))
        .thenAnswer(
            invocation -> {
              Course saved = invocation.getArgument(0);
              ReflectionTestUtils.setField(saved, "courseId", 2);
              return saved;
            });

    // when
    Course result = service.copyCourse("member-2", 1);

    // then
    assertThat(result.getCourseId()).isEqualTo(2);

    ArgumentCaptor<Course> captor = ArgumentCaptor.forClass(Course.class);
    verify(courses).save(captor.capture());
    Course copied = captor.getValue();

    assertThat(copied.getMemberId()).isEqualTo("member-2");
    assertThat(copied.getStatus()).isEqualTo(CourseStatus.DRAFT);
    assertThat(copied.getVisibility()).isEqualTo(CourseVisibility.PRIVATE);
    assertThat(copied.getTitle()).isNull();
    assertThat(copied.getTransport()).isNull();
    assertThat(copied.getStartAt()).isNull();
    assertThat(copied.getEndAt()).isNull();
    assertThat(copied.getCoursePlaces()).hasSize(2);
    assertThat(copied.getCoursePlaces().get(0).getPlaceId()).isEqualTo(10);
    assertThat(copied.getCoursePlaces().get(0).getOrder()).isEqualTo(1);
    assertThat(copied.getCoursePlaces().get(0).getStayMinute()).isNull();
    assertThat(copied.getCoursePlaces().get(1).getPlaceId()).isEqualTo(20);
    assertThat(copied.getCoursePlaces().get(1).getOrder()).isEqualTo(2);
    assertThat(copied.getCoursePlaces().get(1).getStayMinute()).isNull();
  }

  @Test
  @DisplayName("본인의 비공개 확정 코스는 복사할 수 있다")
  void copiesOwnPrivateActiveCourseSuccessfully() {
    // given
    Course sourceCourse =
        Course.createDraft(
            "member-1",
            "본인 비공개 코스",
            CourseTransport.CAR,
            LocalDateTime.of(2026, 12, 1, 10, 0),
            null,
            List.of(),
            LocalDateTime.now());
    ReflectionTestUtils.setField(sourceCourse, "courseId", 1);
    ReflectionTestUtils.setField(sourceCourse, "status", CourseStatus.ACTIVE);
    ReflectionTestUtils.setField(sourceCourse, "visibility", CourseVisibility.PRIVATE);

    when(courses.findByIdWithPlaces(1)).thenReturn(Optional.of(sourceCourse));
    when(courses.save(any(Course.class)))
        .thenAnswer(
            invocation -> {
              Course saved = invocation.getArgument(0);
              ReflectionTestUtils.setField(saved, "courseId", 3);
              return saved;
            });

    // when
    Course result = service.copyCourse("member-1", 1);

    // then
    assertThat(result.getCourseId()).isEqualTo(3);
    verify(courses).save(any(Course.class));
  }

  @Test
  @DisplayName("타인의 비공개 코스는 복사 시도 시 404 예외를 던진다")
  void rejectsCopyingAnotherUsersPrivateCourse() {
    // given
    Course sourceCourse =
        Course.createDraft(
            "member-1",
            "타인 비공개 코스",
            CourseTransport.CAR,
            LocalDateTime.of(2026, 12, 1, 10, 0),
            null,
            List.of(),
            LocalDateTime.now());
    ReflectionTestUtils.setField(sourceCourse, "courseId", 1);
    ReflectionTestUtils.setField(sourceCourse, "status", CourseStatus.ACTIVE);
    ReflectionTestUtils.setField(sourceCourse, "visibility", CourseVisibility.PRIVATE);

    when(courses.findByIdWithPlaces(1)).thenReturn(Optional.of(sourceCourse));

    // when
    CourseException exception =
        assertThrows(CourseException.class, () -> service.copyCourse("member-2", 1));

    // then
    assertThat(exception.getErrorCode()).isEqualTo(CourseErrorCode.NOT_FOUND);
    verify(courses, never()).save(any());
  }

  @Test
  @DisplayName("DRAFT 상태의 코스는 복사 시도 시 CANNOT_COPY_DRAFT 예외를 던진다")
  void rejectsCopyingDraftCourse() {
    // given
    Course sourceCourse =
        Course.createDraft(
            "member-1",
            "임시 코스",
            CourseTransport.WALKING,
            LocalDateTime.of(2026, 12, 1, 10, 0),
            null,
            List.of(),
            LocalDateTime.now());
    ReflectionTestUtils.setField(sourceCourse, "courseId", 1);
    ReflectionTestUtils.setField(sourceCourse, "status", CourseStatus.DRAFT);
    ReflectionTestUtils.setField(sourceCourse, "visibility", CourseVisibility.PUBLIC);

    when(courses.findByIdWithPlaces(1)).thenReturn(Optional.of(sourceCourse));

    // when
    CourseException exception =
        assertThrows(CourseException.class, () -> service.copyCourse("member-1", 1));

    // then
    assertThat(exception.getErrorCode()).isEqualTo(CourseErrorCode.CANNOT_COPY_DRAFT);
    verify(courses, never()).save(any());
  }

  @Test
  @DisplayName("존재하지 않거나 삭제된 코스를 복사 시도 시 404 예외를 던진다")
  void rejectsCopyingNonExistentOrDeletedCourse() {
    // given
    when(courses.findByIdWithPlaces(999)).thenReturn(Optional.empty());

    // when
    CourseException exception =
        assertThrows(CourseException.class, () -> service.copyCourse("member-1", 999));

    // then
    assertThat(exception.getErrorCode()).isEqualTo(CourseErrorCode.NOT_FOUND);
    verify(courses, never()).save(any());
  }

  private CreateCourseCommand command() {
    LocalDateTime startAt = LocalDateTime.of(2026, 12, 1, 10, 0);
    return new CreateCourseCommand(
        "종로 데이트", List.of("감성적"), startAt, startAt.plusHours(4), CourseTransport.WALKING);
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
  @DisplayName("공개 확정 코스에 좋아요를 정상적으로 등록하고 최신 좋아요 수를 반환한다")
  void likesCourseSuccessfully() {
    // given
    Course course =
        Course.createDraft(
            "owner-member",
            "공개 코스",
            CourseTransport.CAR,
            LocalDateTime.now(),
            null,
            List.of(),
            LocalDateTime.now());
    ReflectionTestUtils.setField(course, "courseId", 1);
    ReflectionTestUtils.setField(course, "status", CourseStatus.ACTIVE);
    ReflectionTestUtils.setField(course, "visibility", CourseVisibility.PUBLIC);

    when(courses.findById(1)).thenReturn(Optional.of(course));
    when(courseMemberLikeRepository.insertIfAbsent("liker-member", 1)).thenReturn(1);
    when(courseMemberLikeRepository.countByCourseId(1)).thenReturn(5L);

    // when
    CourseLikeResult result = service.likeCourse(1, "liker-member");

    // then
    assertThat(result.courseId()).isEqualTo(1);
    assertThat(result.liked()).isTrue();
    assertThat(result.likeCount()).isEqualTo(5L);
    verify(courseMemberLikeRepository).insertIfAbsent("liker-member", 1);
  }

  @Test
  @DisplayName("이미 좋아요를 누른 코스에 다시 좋아요를 요청하면 409 예외를 던진다")
  void rejectsDuplicateLike() {
    // given
    Course course =
        Course.createDraft(
            "owner-member",
            "공개 코스",
            CourseTransport.CAR,
            LocalDateTime.now(),
            null,
            List.of(),
            LocalDateTime.now());
    ReflectionTestUtils.setField(course, "courseId", 1);
    ReflectionTestUtils.setField(course, "status", CourseStatus.ACTIVE);
    ReflectionTestUtils.setField(course, "visibility", CourseVisibility.PUBLIC);

    when(courses.findById(1)).thenReturn(Optional.of(course));
    when(courseMemberLikeRepository.insertIfAbsent("liker-member", 1)).thenReturn(0);

    // when
    CourseException exception =
        assertThrows(CourseException.class, () -> service.likeCourse(1, "liker-member"));

    // then
    assertThat(exception.getErrorCode()).isEqualTo(CourseErrorCode.ALREADY_LIKED);
  }

  @Test
  @DisplayName("존재하지 않는 코스에 좋아요를 요청하면 404 예외를 던진다")
  void rejectsLikingNonExistentCourse() {
    // given
    when(courses.findById(999)).thenReturn(Optional.empty());

    // when
    CourseException exception =
        assertThrows(CourseException.class, () -> service.likeCourse(999, "liker-member"));

    // then
    assertThat(exception.getErrorCode()).isEqualTo(CourseErrorCode.NOT_FOUND);
  }

  @Test
  @DisplayName("삭제된 코스에 좋아요를 요청하면 404 예외를 던진다")
  void rejectsLikingDeletedCourse() {
    // given
    Course course =
        Course.createDraft(
            "owner-member",
            "삭제된 코스",
            CourseTransport.CAR,
            LocalDateTime.now(),
            null,
            List.of(),
            LocalDateTime.now());
    ReflectionTestUtils.setField(course, "courseId", 1);
    ReflectionTestUtils.setField(course, "status", CourseStatus.DELETED);
    ReflectionTestUtils.setField(course, "visibility", CourseVisibility.PUBLIC);

    when(courses.findById(1)).thenReturn(Optional.of(course));

    // when
    CourseException exception =
        assertThrows(CourseException.class, () -> service.likeCourse(1, "liker-member"));

    // then
    assertThat(exception.getErrorCode()).isEqualTo(CourseErrorCode.NOT_FOUND);
  }

  @Test
  @DisplayName("DRAFT 상태의 미확정 코스에 좋아요를 요청하면 404 예외를 던진다")
  void rejectsLikingDraftCourse() {
    // given
    Course course =
        Course.createDraft(
            "owner-member",
            "임시저장 코스",
            CourseTransport.CAR,
            LocalDateTime.now(),
            null,
            List.of(),
            LocalDateTime.now());
    ReflectionTestUtils.setField(course, "courseId", 1);
    ReflectionTestUtils.setField(course, "status", CourseStatus.DRAFT);
    ReflectionTestUtils.setField(course, "visibility", CourseVisibility.PUBLIC);

    when(courses.findById(1)).thenReturn(Optional.of(course));

    // when
    CourseException exception =
        assertThrows(CourseException.class, () -> service.likeCourse(1, "liker-member"));

    // then
    assertThat(exception.getErrorCode()).isEqualTo(CourseErrorCode.NOT_FOUND);
  }

  @Test
  @DisplayName("타인의 비공개 코스에 좋아요를 요청하면 존재 여부를 숨기기 위해 404 예외를 던진다")
  void rejectsLikingOthersPrivateCourse() {
    // given
    Course course =
        Course.createDraft(
            "owner-member",
            "비공개 코스",
            CourseTransport.CAR,
            LocalDateTime.now(),
            null,
            List.of(),
            LocalDateTime.now());
    ReflectionTestUtils.setField(course, "courseId", 1);
    ReflectionTestUtils.setField(course, "status", CourseStatus.ACTIVE);
    ReflectionTestUtils.setField(course, "visibility", CourseVisibility.PRIVATE);

    when(courses.findById(1)).thenReturn(Optional.of(course));

    // when
    CourseException exception =
        assertThrows(CourseException.class, () -> service.likeCourse(1, "other-member"));

    // then
    assertThat(exception.getErrorCode()).isEqualTo(CourseErrorCode.NOT_FOUND);
  }

  @Test
  @DisplayName("본인의 비공개 활성 코스에는 좋아요를 등록할 수 있다")
  void likesOwnPrivateActiveCourseSuccessfully() {
    // given
    Course course =
        Course.createDraft(
            "owner-member",
            "내 비공개 코스",
            CourseTransport.CAR,
            LocalDateTime.now(),
            null,
            List.of(),
            LocalDateTime.now());
    ReflectionTestUtils.setField(course, "courseId", 1);
    ReflectionTestUtils.setField(course, "status", CourseStatus.ACTIVE);
    ReflectionTestUtils.setField(course, "visibility", CourseVisibility.PRIVATE);

    when(courses.findById(1)).thenReturn(Optional.of(course));
    when(courseMemberLikeRepository.insertIfAbsent("owner-member", 1)).thenReturn(1);
    when(courseMemberLikeRepository.countByCourseId(1)).thenReturn(1L);

    // when
    CourseLikeResult result = service.likeCourse(1, "owner-member");

    // then
    assertThat(result.courseId()).isEqualTo(1);
    assertThat(result.liked()).isTrue();
    assertThat(result.likeCount()).isEqualTo(1L);
  }

  @Test
  @DisplayName("좋아요 등록 시 코스가 동시 삭제되어 외래키 위반이 발생하면 404 예외를 던진다")
  void throwsCourseNotFoundWhenCourseDeletedConcurrentlyDuringLike() {
    // given
    Course course =
        Course.createDraft(
            "owner-member",
            "내 코스",
            CourseTransport.CAR,
            LocalDateTime.of(2026, 12, 1, 10, 0),
            LocalDateTime.of(2026, 12, 1, 14, 0),
            List.of(),
            LocalDateTime.of(2026, 11, 24, 9, 0));
    ReflectionTestUtils.setField(course, "courseId", 1);
    ReflectionTestUtils.setField(course, "status", CourseStatus.ACTIVE);
    ReflectionTestUtils.setField(course, "visibility", CourseVisibility.PUBLIC);

    when(courses.findById(1)).thenReturn(Optional.of(course));
    when(courseMemberLikeRepository.insertIfAbsent("liker-member", 1))
        .thenThrow(
            new DataIntegrityViolationException(
                "violates foreign key constraint fk_course_member_like_course"));

    // when
    CourseException exception =
        assertThrows(CourseException.class, () -> service.likeCourse(1, "liker-member"));

    // then
    assertThat(exception.getErrorCode()).isEqualTo(CourseErrorCode.NOT_FOUND);
  }

  @ParameterizedTest
  @ValueSource(strings = {"some other data integrity violation", "fk_course_member_like_member"})
  @DisplayName("좋아요 등록 시 코스 외래키 외의 다른 무결성 위반은 예외를 그대로 전파한다")
  void propagatesOtherDataIntegrityViolationsDuringLike(String causeMessage) {
    // given
    Course course =
        Course.createDraft(
            "owner-member",
            "내 코스",
            CourseTransport.CAR,
            LocalDateTime.of(2026, 12, 1, 10, 0),
            LocalDateTime.of(2026, 12, 1, 14, 0),
            List.of(),
            LocalDateTime.of(2026, 11, 24, 9, 0));
    ReflectionTestUtils.setField(course, "courseId", 1);
    ReflectionTestUtils.setField(course, "status", CourseStatus.ACTIVE);
    ReflectionTestUtils.setField(course, "visibility", CourseVisibility.PUBLIC);

    when(courses.findById(1)).thenReturn(Optional.of(course));
    DataIntegrityViolationException failure =
        new DataIntegrityViolationException(
            "could not execute statement [insert into course_member_like (member_id, course_id)"
                + " values (?, ?)]",
            new RuntimeException(causeMessage));
    when(courseMemberLikeRepository.insertIfAbsent("liker-member", 1)).thenThrow(failure);

    // when
    DataIntegrityViolationException exception =
        assertThrows(
            DataIntegrityViolationException.class, () -> service.likeCourse(1, "liker-member"));

    // then
    assertThat(exception).isSameAs(failure);
  }

  @Test
  @DisplayName("공개 확정 코스를 정상적으로 스크랩하고 최신 활성 스크랩 수를 반환한다")
  void scrapsCourseSuccessfully() {
    // given
    Course course =
        Course.createDraft(
            "owner-member",
            "공개 코스",
            CourseTransport.CAR,
            LocalDateTime.now(),
            null,
            List.of(),
            LocalDateTime.now());
    ReflectionTestUtils.setField(course, "courseId", 1);
    ReflectionTestUtils.setField(course, "status", CourseStatus.ACTIVE);
    ReflectionTestUtils.setField(course, "visibility", CourseVisibility.PUBLIC);

    when(courses.findById(1)).thenReturn(Optional.of(course));
    when(courseScrapRepository.existsByMemberIdAndCourseCourseIdAndActiveTrueAndDeletedFalse(
            "scrapper-member", 1))
        .thenReturn(false);
    when(courseScrapRepository.upsertByMemberIdAndCourseId("scrapper-member", 1)).thenReturn(1);
    when(courseScrapRepository.countActiveByCourseId(1)).thenReturn(18L);

    // when
    CourseScrapResult result = service.scrapCourse(1, "scrapper-member");

    // then
    assertThat(result.courseId()).isEqualTo(1);
    assertThat(result.scrapped()).isTrue();
    assertThat(result.scrapCount()).isEqualTo(18L);
    verify(courseScrapRepository).upsertByMemberIdAndCourseId("scrapper-member", 1);
  }

  @Test
  @DisplayName("이미 스크랩한 코스에 다시 스크랩을 요청하면 409 예외를 던진다")
  void rejectsDuplicateScrapWhenAlreadyActive() {
    // given
    Course course =
        Course.createDraft(
            "owner-member",
            "공개 코스",
            CourseTransport.CAR,
            LocalDateTime.now(),
            null,
            List.of(),
            LocalDateTime.now());
    ReflectionTestUtils.setField(course, "courseId", 1);
    ReflectionTestUtils.setField(course, "status", CourseStatus.ACTIVE);
    ReflectionTestUtils.setField(course, "visibility", CourseVisibility.PUBLIC);

    when(courses.findById(1)).thenReturn(Optional.of(course));
    when(courseScrapRepository.existsByMemberIdAndCourseCourseIdAndActiveTrueAndDeletedFalse(
            "scrapper-member", 1))
        .thenReturn(true);

    // when
    CourseException exception =
        assertThrows(CourseException.class, () -> service.scrapCourse(1, "scrapper-member"));

    // then
    assertThat(exception.getErrorCode()).isEqualTo(CourseErrorCode.ALREADY_SCRAPPED);
    verify(courseScrapRepository, never()).upsertByMemberIdAndCourseId(any(), anyInt());
  }

  @Test
  @DisplayName("스크랩 등록 시 동시 요청으로 upsert 결과가 0이면 409 예외를 던진다")
  void rejectsDuplicateScrapWhenUpsertReturnsZero() {
    // given
    Course course =
        Course.createDraft(
            "owner-member",
            "공개 코스",
            CourseTransport.CAR,
            LocalDateTime.now(),
            null,
            List.of(),
            LocalDateTime.now());
    ReflectionTestUtils.setField(course, "courseId", 1);
    ReflectionTestUtils.setField(course, "status", CourseStatus.ACTIVE);
    ReflectionTestUtils.setField(course, "visibility", CourseVisibility.PUBLIC);

    when(courses.findById(1)).thenReturn(Optional.of(course));
    when(courseScrapRepository.existsByMemberIdAndCourseCourseIdAndActiveTrueAndDeletedFalse(
            "scrapper-member", 1))
        .thenReturn(false);
    when(courseScrapRepository.upsertByMemberIdAndCourseId("scrapper-member", 1)).thenReturn(0);

    // when
    CourseException exception =
        assertThrows(CourseException.class, () -> service.scrapCourse(1, "scrapper-member"));

    // then
    assertThat(exception.getErrorCode()).isEqualTo(CourseErrorCode.ALREADY_SCRAPPED);
  }

  @Test
  @DisplayName("존재하지 않거나 비활성 코스 스크랩 요청 시 404 예외를 던진다")
  void rejectsScrappingNonExistentCourse() {
    // given
    when(courses.findById(999)).thenReturn(Optional.empty());

    // when
    CourseException exception =
        assertThrows(CourseException.class, () -> service.scrapCourse(999, "scrapper-member"));

    // then
    assertThat(exception.getErrorCode()).isEqualTo(CourseErrorCode.NOT_FOUND);
  }

  @Test
  @DisplayName("스크랩 등록 시 코스가 동시 삭제되어 외래키 위반이 발생하면 404 예외를 던진다")
  void throwsCourseNotFoundWhenCourseDeletedConcurrentlyDuringScrap() {
    // given
    Course course =
        Course.createDraft(
            "owner-member",
            "내 코스",
            CourseTransport.CAR,
            LocalDateTime.of(2026, 12, 1, 10, 0),
            LocalDateTime.of(2026, 12, 1, 14, 0),
            List.of(),
            LocalDateTime.of(2026, 11, 24, 9, 0));
    ReflectionTestUtils.setField(course, "courseId", 1);
    ReflectionTestUtils.setField(course, "status", CourseStatus.ACTIVE);
    ReflectionTestUtils.setField(course, "visibility", CourseVisibility.PUBLIC);

    when(courses.findById(1)).thenReturn(Optional.of(course));
    when(courseScrapRepository.existsByMemberIdAndCourseCourseIdAndActiveTrueAndDeletedFalse(
            "scrapper-member", 1))
        .thenReturn(false);
    when(courseScrapRepository.upsertByMemberIdAndCourseId("scrapper-member", 1))
        .thenThrow(
            new DataIntegrityViolationException(
                "violates foreign key constraint fk_course_scrap_course"));

    // when
    CourseException exception =
        assertThrows(CourseException.class, () -> service.scrapCourse(1, "scrapper-member"));

    // then
    assertThat(exception.getErrorCode()).isEqualTo(CourseErrorCode.NOT_FOUND);
  }

  @Test
  @DisplayName("공개 확정 코스의 스크랩을 취소하고 최신 활성 스크랩 수를 반환한다")
  void cancelsCourseScrapSuccessfully() {
    // given
    Course course =
        Course.createDraft(
            "owner-member",
            "공개 코스",
            CourseTransport.CAR,
            LocalDateTime.now(),
            null,
            List.of(),
            LocalDateTime.now());
    ReflectionTestUtils.setField(course, "courseId", 1);
    ReflectionTestUtils.setField(course, "status", CourseStatus.ACTIVE);
    ReflectionTestUtils.setField(course, "visibility", CourseVisibility.PUBLIC);

    when(courses.findById(1)).thenReturn(Optional.of(course));
    when(courseScrapRepository.cancelByMemberIdAndCourseId("scrapper-member", 1)).thenReturn(1);
    when(courseScrapRepository.countActiveByCourseId(1)).thenReturn(17L);

    // when
    CourseScrapResult result = service.cancelCourseScrap(1, "scrapper-member");

    // then
    assertThat(result.courseId()).isEqualTo(1);
    assertThat(result.scrapped()).isFalse();
    assertThat(result.scrapCount()).isEqualTo(17L);
    verify(courseScrapRepository).cancelByMemberIdAndCourseId("scrapper-member", 1);
  }

  @Test
  @DisplayName("존재하지 않거나 타인의 비공개 코스에 스크랩 취소를 요청하면 404 예외를 던진다")
  void rejectsCancellingScrapOnOthersPrivateCourse() {
    // given
    Course course =
        Course.createDraft(
            "owner-member",
            "비공개 코스",
            CourseTransport.CAR,
            LocalDateTime.now(),
            null,
            List.of(),
            LocalDateTime.now());
    ReflectionTestUtils.setField(course, "courseId", 1);
    ReflectionTestUtils.setField(course, "status", CourseStatus.ACTIVE);
    ReflectionTestUtils.setField(course, "visibility", CourseVisibility.PRIVATE);

    when(courses.findById(1)).thenReturn(Optional.of(course));

    // when
    CourseException exception =
        assertThrows(CourseException.class, () -> service.cancelCourseScrap(1, "other-member"));

    // then
    assertThat(exception.getErrorCode()).isEqualTo(CourseErrorCode.NOT_FOUND);
    verify(courseScrapRepository, never()).cancelByMemberIdAndCourseId(any(), anyInt());
  }

  @Test
  @DisplayName("확정된 코스의 공개 범위를 성공적으로 변경한다")
  void updatesCourseVisibilitySuccessfully() {
    // given
    Course course =
        Course.createDraft(
            "owner-member",
            "내 코스",
            CourseTransport.CAR,
            LocalDateTime.now(),
            null,
            List.of(),
            LocalDateTime.now());
    ReflectionTestUtils.setField(course, "courseId", 1);
    ReflectionTestUtils.setField(course, "status", CourseStatus.ACTIVE);
    ReflectionTestUtils.setField(course, "visibility", CourseVisibility.PUBLIC);

    when(courses.findByIdAndMemberIdForUpdate(1, "owner-member")).thenReturn(Optional.of(course));

    // when
    UpdateCourseVisibilityResult result =
        service.updateCourseVisibility("owner-member", 1, CourseVisibility.PRIVATE);

    // then
    assertThat(result.courseId()).isEqualTo(1);
    assertThat(result.visibility()).isEqualTo(CourseVisibility.PRIVATE);
    assertThat(result.updatedAt()).isNotNull();
    verify(courses).updateVisibility(eq(1), eq(CourseVisibility.PRIVATE), any(LocalDateTime.class));
  }

  @Test
  @DisplayName("코스가 존재하지 않거나 타인의 코스 또는 삭제된 코스이면 404 예외를 던진다")
  void rejectsUpdatingVisibilityWhenCourseNotFoundOrDeleted() {
    // given
    when(courses.findByIdAndMemberIdForUpdate(999, "owner-member")).thenReturn(Optional.empty());

    // when
    CourseException exception =
        assertThrows(
            CourseException.class,
            () -> service.updateCourseVisibility("owner-member", 999, CourseVisibility.PUBLIC));

    // then
    assertThat(exception.getErrorCode()).isEqualTo(CourseErrorCode.NOT_FOUND);
  }

  @Test
  @DisplayName("임시저장(DRAFT) 상태의 코스는 공개 범위를 변경할 수 없다")
  void rejectsUpdatingVisibilityForDraftCourse() {
    // given
    Course course =
        Course.createDraft(
            "owner-member",
            "임시저장 코스",
            CourseTransport.CAR,
            LocalDateTime.now(),
            null,
            List.of(),
            LocalDateTime.now());
    ReflectionTestUtils.setField(course, "courseId", 1);
    ReflectionTestUtils.setField(course, "status", CourseStatus.DRAFT);
    ReflectionTestUtils.setField(course, "visibility", CourseVisibility.PUBLIC);

    when(courses.findByIdAndMemberIdForUpdate(1, "owner-member")).thenReturn(Optional.of(course));

    // when
    CourseException exception =
        assertThrows(
            CourseException.class,
            () -> service.updateCourseVisibility("owner-member", 1, CourseVisibility.PRIVATE));

    // then
    assertThat(exception.getErrorCode()).isEqualTo(CourseErrorCode.CANNOT_CHANGE_DRAFT_VISIBILITY);
  }

  @Test
  @DisplayName("코스가 존재하지 않거나 타인의 코스 또는 삭제된 코스이면 조건 수정 시 404 예외를 던진다")
  void rejectsUpdatingConditionsWhenCourseNotFoundOrDeleted() {
    // given
    UpdateCourseConditionsCommand command =
        new UpdateCourseConditionsCommand(999, null, null, null, null, null);
    when(courses.findByIdAndMemberIdForUpdate(999, "owner-member")).thenReturn(Optional.empty());

    // when
    CourseException exception =
        assertThrows(
            CourseException.class, () -> service.updateCourseConditions("owner-member", command));

    // then
    assertThat(exception.getErrorCode()).isEqualTo(CourseErrorCode.NOT_FOUND);
  }

  @Test
  @DisplayName("확정(ACTIVE) 상태의 코스는 생성 조건을 수정할 수 없다")
  void rejectsUpdatingConditionsForActiveCourse() {
    // given
    Course course =
        Course.createDraft(
            "owner-member",
            "확정 코스",
            CourseTransport.CAR,
            LocalDateTime.now(),
            null,
            List.of(),
            LocalDateTime.now());
    ReflectionTestUtils.setField(course, "courseId", 1);
    ReflectionTestUtils.setField(course, "status", CourseStatus.ACTIVE);

    when(courses.findByIdAndMemberIdForUpdate(1, "owner-member")).thenReturn(Optional.of(course));

    UpdateCourseConditionsCommand command =
        new UpdateCourseConditionsCommand(1, null, null, null, null, CourseTransport.WALKING);

    // when
    CourseException exception =
        assertThrows(
            CourseException.class, () -> service.updateCourseConditions("owner-member", command));

    // then
    assertThat(exception.getErrorCode()).isEqualTo(CourseErrorCode.CANNOT_EDIT_ACTIVE_COURSE);
  }

  @Test
  @DisplayName("유효하지 않은 지역 코드이거나 존재하지 않는 지역인 경우 예외를 던진다")
  void rejectsUpdatingConditionsWhenInvalidRegionCode() {
    // given
    Course course =
        Course.createDraft(
            "owner-member",
            "임시 코스",
            CourseTransport.CAR,
            LocalDateTime.now(),
            null,
            List.of(),
            LocalDateTime.now());
    ReflectionTestUtils.setField(course, "courseId", 1);

    when(courses.findByIdAndMemberIdForUpdate(1, "owner-member")).thenReturn(Optional.of(course));
    when(regionQueryService.findRegionIds("99", null))
        .thenThrow(new RegionException(RegionErrorCode.INVALID_PATH));

    UpdateCourseConditionsCommand command =
        new UpdateCourseConditionsCommand(1, "99", null, null, null, null);

    // when
    CourseException exception =
        assertThrows(
            CourseException.class, () -> service.updateCourseConditions("owner-member", command));

    // then
    assertThat(exception.getErrorCode()).isEqualTo(CourseErrorCode.INVALID_REGION);
  }

  @Test
  @DisplayName("durationMinutes가 제공되고 endAt이 없는 경우 endAt이 자동 계산되어 리포지토리를 통해 갱신된다")
  void updatesConditionsSuccessfullyWithDurationMinutes() {
    // given
    LocalDateTime initialStart = LocalDateTime.of(2026, 12, 1, 10, 0);
    Course course =
        Course.createDraft(
            "owner-member",
            "임시 코스",
            CourseTransport.CAR,
            initialStart,
            null,
            List.of(),
            LocalDateTime.now());
    ReflectionTestUtils.setField(course, "courseId", 1);

    Course updatedCourse =
        Course.createDraft(
            "owner-member",
            "임시 코스",
            CourseTransport.WALKING,
            initialStart,
            initialStart.plusMinutes(120),
            List.of(),
            LocalDateTime.now());
    ReflectionTestUtils.setField(updatedCourse, "courseId", 1);

    when(courses.findByIdAndMemberIdForUpdate(1, "owner-member"))
        .thenReturn(Optional.of(course), Optional.of(updatedCourse));

    UpdateCourseConditionsCommand command =
        new UpdateCourseConditionsCommand(1, null, null, null, 120, CourseTransport.WALKING);

    // when
    Course updated = service.updateCourseConditions("owner-member", command);

    // then
    assertThat(updated.getStartAt()).isEqualTo(initialStart);
    assertThat(updated.getEndAt()).isEqualTo(initialStart.plusMinutes(120));
    assertThat(updated.getTransport()).isEqualTo(CourseTransport.WALKING);
    verify(courses)
        .updateConditions(
            eq(1),
            eq(initialStart),
            eq(initialStart.plusMinutes(120)),
            eq(CourseTransport.WALKING),
            any(LocalDateTime.class));
  }

  @ParameterizedTest
  @ValueSource(booleans = {true, false})
  @DisplayName("시작 시각 없이 소요 시간을 요청하면 지역과 일정을 저장하기 전에 거부한다")
  void rejectsDurationWithoutStartAtBeforeSaving(boolean providesRegion) {
    // given
    LocalDateTime now = LocalDateTime.of(2026, 12, 1, 9, 0);
    Course source =
        Course.createDraft(
            "owner-member", "원본 코스", CourseTransport.CAR, now, now.plusHours(4), List.of(), now);
    Course course = Course.createCopyDraft("owner-member", source, now);
    when(courses.findByIdAndMemberIdForUpdate(1, "owner-member")).thenReturn(Optional.of(course));
    UpdateCourseConditionsCommand command =
        new UpdateCourseConditionsCommand(1, providesRegion ? "11" : null, null, null, 120, null);

    // when
    CourseException exception =
        assertThrows(
            CourseException.class, () -> service.updateCourseConditions("owner-member", command));

    // then
    assertThat(exception.getErrorCode()).isEqualTo(CourseErrorCode.START_AT_REQUIRED);
    verifyNoInteractions(regionQueryService);
    verify(courses, never()).saveAndFlush(any());
    verify(courses, never()).updateConditions(eq(1), any(), any(), any(), any());
    assertThat(course.getStartAt()).isNull();
    assertThat(course.getEndAt()).isNull();
  }

  @ParameterizedTest
  @ValueSource(booleans = {true, false})
  @DisplayName("종료 시각과 소요 시간을 함께 보내면 유효한 시작 시각에 소요 시간을 더해 저장한다")
  void prioritizesDurationOverExplicitEndAt(boolean providesStartAt) {
    // given
    LocalDateTime initialStart = LocalDateTime.of(2026, 12, 1, 9, 0);
    LocalDateTime requestedStart = LocalDateTime.of(2026, 12, 1, 10, 0);
    LocalDateTime explicitEnd = LocalDateTime.of(2026, 12, 1, 14, 0);
    Course course =
        Course.createDraft(
            "owner-member",
            "임시 코스",
            CourseTransport.CAR,
            initialStart,
            explicitEnd,
            List.of(),
            initialStart);
    when(courses.findByIdAndMemberIdForUpdate(1, "owner-member")).thenReturn(Optional.of(course));
    UpdateCourseConditionsCommand command =
        new UpdateCourseConditionsCommand(
            1, null, providesStartAt ? requestedStart : null, explicitEnd, 60, null);

    // when
    service.updateCourseConditions("owner-member", command);

    // then
    LocalDateTime effectiveStart = providesStartAt ? requestedStart : initialStart;
    verify(courses)
        .updateConditions(
            eq(1),
            eq(effectiveStart),
            eq(effectiveStart.plusMinutes(60)),
            eq(CourseTransport.CAR),
            any(LocalDateTime.class));
  }

  @Test
  @DisplayName("지역 코드(시도)와 일시, 이동수단을 지정하여 정상적으로 조건을 수정한다")
  void updatesConditionsSuccessfullyWithExplicitEndAtAndRegion() {
    // given
    Course course =
        Course.createDraft(
            "owner-member",
            "임시 코스",
            CourseTransport.CAR,
            LocalDateTime.of(2026, 12, 1, 10, 0),
            null,
            List.of(),
            LocalDateTime.now());
    ReflectionTestUtils.setField(course, "courseId", 1);

    LocalDateTime newStartAt = LocalDateTime.of(2026, 12, 2, 9, 0);
    LocalDateTime newEndAt = LocalDateTime.of(2026, 12, 2, 18, 0);

    Course updatedCourse =
        Course.createDraft(
            "owner-member",
            "임시 코스",
            CourseTransport.PUBLIC_TRANSPORT,
            newStartAt,
            newEndAt,
            List.of(),
            LocalDateTime.now());
    ReflectionTestUtils.setField(updatedCourse, "courseId", 1);

    when(courses.findByIdAndMemberIdForUpdate(1, "owner-member"))
        .thenReturn(Optional.of(course), Optional.of(updatedCourse));
    when(regionQueryService.findRegionIds("11", null)).thenReturn(List.of(10, 11));

    UpdateCourseConditionsCommand command =
        new UpdateCourseConditionsCommand(
            1, "11", newStartAt, newEndAt, null, CourseTransport.PUBLIC_TRANSPORT);

    // when
    Course updated = service.updateCourseConditions("owner-member", command);

    // then
    assertThat(updated.getStartAt()).isEqualTo(newStartAt);
    assertThat(updated.getEndAt()).isEqualTo(newEndAt);
    assertThat(updated.getTransport()).isEqualTo(CourseTransport.PUBLIC_TRANSPORT);
    verify(courses)
        .updateConditions(
            eq(1),
            eq(newStartAt),
            eq(newEndAt),
            eq(CourseTransport.PUBLIC_TRANSPORT),
            any(LocalDateTime.class));
  }

  @Test
  @DisplayName("임시저장(DRAFT) 코스의 이동수단을 정상 변경한다")
  void updatesTransportSuccessfully() {
    // given
    Course course =
        Course.createDraft(
            "owner-member",
            "임시 코스",
            CourseTransport.CAR,
            LocalDateTime.now(),
            null,
            List.of(),
            LocalDateTime.now());
    ReflectionTestUtils.setField(course, "courseId", 1);
    when(courses.findByIdAndMemberIdForUpdate(1, "owner-member")).thenReturn(Optional.of(course));

    // when
    UpdateCourseTransportResult result =
        service.updateCourseTransport("owner-member", 1, CourseTransport.WALKING);

    // then
    assertThat(result.courseId()).isEqualTo(1);
    assertThat(result.transport()).isEqualTo(CourseTransport.WALKING);
    verify(courses).updateTransport(eq(1), eq(CourseTransport.WALKING), any(LocalDateTime.class));
  }

  @Test
  @DisplayName("확정(ACTIVE) 상태의 코스는 이동수단을 변경할 수 없다")
  void rejectsUpdatingTransportForActiveCourse() {
    // given
    Course course =
        Course.createDraft(
            "owner-member",
            "확정 코스",
            CourseTransport.CAR,
            LocalDateTime.now(),
            null,
            List.of(),
            LocalDateTime.now());
    ReflectionTestUtils.setField(course, "courseId", 1);
    ReflectionTestUtils.setField(course, "status", CourseStatus.ACTIVE);
    when(courses.findByIdAndMemberIdForUpdate(1, "owner-member")).thenReturn(Optional.of(course));

    // when
    CourseException exception =
        assertThrows(
            CourseException.class,
            () -> service.updateCourseTransport("owner-member", 1, CourseTransport.WALKING));

    // then
    assertThat(exception.getErrorCode()).isEqualTo(CourseErrorCode.CANNOT_EDIT_ACTIVE_COURSE);
    verify(courses, never())
        .updateTransport(any(Integer.class), any(CourseTransport.class), any(LocalDateTime.class));
  }

  @Test
  @DisplayName("코스가 존재하지 않거나 타인의 코스 또는 삭제된 코스이면 이동수단 변경 시 404 예외를 던진다")
  void rejectsUpdatingTransportWhenCourseNotFoundOrDeleted() {
    // given
    when(courses.findByIdAndMemberIdForUpdate(999, "owner-member")).thenReturn(Optional.empty());

    // when
    CourseException exception =
        assertThrows(
            CourseException.class,
            () -> service.updateCourseTransport("owner-member", 999, CourseTransport.WALKING));

    // then
    assertThat(exception.getErrorCode()).isEqualTo(CourseErrorCode.NOT_FOUND);
    verify(courses, never())
        .updateTransport(any(Integer.class), any(CourseTransport.class), any(LocalDateTime.class));
  }

  @Test
  @DisplayName("3자리 시군구 코드가 둘 이상의 시·도에 걸쳐 중복되면 유일하지 않으므로 예외를 던진다")
  void throwsInvalidRegionWhenSigunguCodeSpansMultipleSidos() {
    // given
    Course course =
        Course.createDraft(
            "owner-member",
            "임시 코스",
            CourseTransport.CAR,
            LocalDateTime.of(2026, 12, 1, 10, 0),
            null,
            List.of(),
            LocalDateTime.now());
    ReflectionTestUtils.setField(course, "courseId", 1);

    when(courses.findByIdAndMemberIdForUpdate(1, "owner-member")).thenReturn(Optional.of(course));
    when(regionQueryService.findRegionIds(null, "110")).thenReturn(List.of(1, 2));
    when(regionQueryService.hasMultipleSidos(List.of(1, 2))).thenReturn(true);

    UpdateCourseConditionsCommand command =
        new UpdateCourseConditionsCommand(1, "110", null, null, null, null);

    // when
    CourseException exception =
        assertThrows(
            CourseException.class, () -> service.updateCourseConditions("owner-member", command));

    // then
    assertThat(exception.getErrorCode()).isEqualTo(CourseErrorCode.INVALID_REGION);
  }

  @Test
  @DisplayName("5자리 시도+시군구 코드로 명확하게 단일 시군구를 지정하여 조건을 수정한다")
  void updatesConditionsSuccessfullyWithFiveDigitRegionCode() {
    // given
    Course course =
        Course.createDraft(
            "owner-member",
            "임시 코스",
            CourseTransport.CAR,
            LocalDateTime.of(2026, 12, 1, 10, 0),
            null,
            List.of(),
            LocalDateTime.now());
    ReflectionTestUtils.setField(course, "courseId", 1);

    Course updatedCourse =
        Course.createDraft(
            "owner-member",
            "임시 코스",
            CourseTransport.CAR,
            LocalDateTime.of(2026, 12, 1, 10, 0),
            null,
            List.of(),
            LocalDateTime.now());
    ReflectionTestUtils.setField(updatedCourse, "courseId", 1);

    when(courses.findByIdAndMemberIdForUpdate(1, "owner-member"))
        .thenReturn(Optional.of(course), Optional.of(updatedCourse));
    when(regionQueryService.findRegionIds("11", "110")).thenReturn(List.of(1));

    UpdateCourseConditionsCommand command =
        new UpdateCourseConditionsCommand(1, "11110", null, null, null, null);

    // when
    Course updated = service.updateCourseConditions("owner-member", command);

    // then
    assertThat(updated).isNotNull();
    verify(regionQueryService).findRegionIds("11", "110");
  }

  @Test
  @DisplayName("최초 임시저장 시 버전 1의 DRAFT 코스를 생성하고 새 방문 체류시간 미입력은 기본 30분으로 저장한다")
  void createsInitialDraftWithVersionOneAndDefaultStayMinutes() {
    // given
    SaveCourseDraftCommand command =
        new SaveCourseDraftCommand(
            null,
            true,
            List.of(new SaveCourseDraftPlaceCommand(12, null, 1, false, null)),
            false,
            null,
            null);
    when(courses.saveAndFlush(any(Course.class)))
        .thenAnswer(
            invocation -> {
              Course saved = invocation.getArgument(0);
              ReflectionTestUtils.setField(saved, "courseId", 101);
              ReflectionTestUtils.setField(saved.getCoursePlaces().get(0), "coursePlaceId", 501);
              return saved;
            });

    // when
    SaveCourseDraftResult result = service.saveDraft("owner-member", command);

    // then
    assertThat(result.created()).isTrue();
    assertThat(result.courseId()).isEqualTo(101);
    assertThat(result.status()).isEqualTo(CourseStatus.DRAFT);
    assertThat(result.version()).isEqualTo(1L);
    assertThat(result.transport()).isNull();
    assertThat(result.places()).hasSize(1);
    assertThat(result.places().get(0).coursePlaceId()).isEqualTo(501);
    assertThat(result.places().get(0).placeId()).isEqualTo(12);
    assertThat(result.places().get(0).order()).isEqualTo(1);
    assertThat(result.places().get(0).stayMinutes()).isEqualTo(30);
  }

  @Test
  @DisplayName("기존 DRAFT 갱신 시 이동수단만 전달하고 places를 생략하면 기존 방문 목록을 유지하고 버전을 1 증가시킨다")
  void updatesExistingDraftTransportOnlyWhilePreservingPlaces() {
    // given
    LocalDateTime baseTime = LocalDateTime.of(2026, 12, 1, 10, 0);
    Course existingCourse =
        Course.createDraftForSave("owner-member", CourseTransport.CAR, baseTime);
    ReflectionTestUtils.setField(existingCourse, "courseId", 101);
    CoursePlace existingPlace = CoursePlace.create(existingCourse, 12, 1, null);
    ReflectionTestUtils.setField(existingPlace, "coursePlaceId", 501);
    existingCourse.getCoursePlaces().add(existingPlace);
    when(courses.findByIdAndMemberIdForUpdate(101, "owner-member"))
        .thenReturn(Optional.of(existingCourse));

    SaveCourseDraftCommand command =
        new SaveCourseDraftCommand(101, false, null, true, CourseTransport.WALKING, null);

    // when
    SaveCourseDraftResult result = service.saveDraft("owner-member", command);

    // then
    assertThat(result.created()).isFalse();
    assertThat(result.version()).isEqualTo(2L);
    assertThat(result.transport()).isEqualTo(CourseTransport.WALKING);
    assertThat(result.places()).hasSize(1);
    assertThat(result.places().get(0).coursePlaceId()).isEqualTo(501);
    assertThat(result.places().get(0).stayMinutes()).isNull();
    verify(courses)
        .updateDraft(
            eq(101),
            eq(CourseTransport.WALKING),
            eq(2L),
            eq(null),
            eq(null),
            eq(null),
            eq(null),
            eq(null),
            any(LocalDateTime.class));
  }

  @Test
  @DisplayName("기존 DRAFT 갱신 시 다른 코스에 속한 coursePlaceId를 전달하면 INVALID_COURSE_PLACE_ID 예외를 던진다")
  void rejectsForeignCoursePlaceIdOnDraftUpdate() {
    // given
    LocalDateTime baseTime = LocalDateTime.of(2026, 12, 1, 10, 0);
    Course existingCourse = Course.createDraftForSave("owner-member", null, baseTime);
    ReflectionTestUtils.setField(existingCourse, "courseId", 101);
    CoursePlace existingPlace = CoursePlace.create(existingCourse, 12, 1, 30);
    ReflectionTestUtils.setField(existingPlace, "coursePlaceId", 501);
    existingCourse.getCoursePlaces().add(existingPlace);
    when(courses.findByIdAndMemberIdForUpdate(101, "owner-member"))
        .thenReturn(Optional.of(existingCourse));

    SaveCourseDraftCommand command =
        new SaveCourseDraftCommand(
            101,
            true,
            List.of(new SaveCourseDraftPlaceCommand(12, 999, 1, true, 30)),
            false,
            null,
            null);

    // when
    CourseException exception =
        assertThrows(CourseException.class, () -> service.saveDraft("owner-member", command));

    // then
    assertThat(exception.getErrorCode()).isEqualTo(CourseErrorCode.INVALID_COURSE_PLACE_ID);
    verify(courses, never())
        .updateDraft(eq(101), any(), any(Long.class), any(), any(), any(), any(), any(), any());
  }

  @Test
  @DisplayName("기존 DRAFT 갱신 시 기존 coursePlaceId에 다른 placeId를 전달하면 직접 교체를 거절한다")
  void rejectsPlaceReplacementOnExistingCoursePlaceId() {
    // given
    LocalDateTime baseTime = LocalDateTime.of(2026, 12, 1, 10, 0);
    Course existingCourse = Course.createDraftForSave("owner-member", null, baseTime);
    ReflectionTestUtils.setField(existingCourse, "courseId", 101);
    CoursePlace existingPlace = CoursePlace.create(existingCourse, 12, 1, 30);
    ReflectionTestUtils.setField(existingPlace, "coursePlaceId", 501);
    existingCourse.getCoursePlaces().add(existingPlace);
    when(courses.findByIdAndMemberIdForUpdate(101, "owner-member"))
        .thenReturn(Optional.of(existingCourse));

    SaveCourseDraftCommand command =
        new SaveCourseDraftCommand(
            101,
            true,
            List.of(new SaveCourseDraftPlaceCommand(99, 501, 1, true, 30)),
            false,
            null,
            null);

    // when
    CourseException exception =
        assertThrows(CourseException.class, () -> service.saveDraft("owner-member", command));

    // then
    assertThat(exception.getErrorCode()).isEqualTo(CourseErrorCode.INVALID_COURSE_PLACE_ID);
  }

  @Test
  @DisplayName("확정(ACTIVE) 상태의 코스는 임시저장 갱신을 거부한다")
  void rejectsDraftUpdateForActiveCourse() {
    // given
    LocalDateTime baseTime = LocalDateTime.of(2026, 12, 1, 10, 0);
    Course activeCourse = Course.createDraftForSave("owner-member", null, baseTime);
    ReflectionTestUtils.setField(activeCourse, "courseId", 101);
    ReflectionTestUtils.setField(activeCourse, "status", CourseStatus.ACTIVE);
    when(courses.findByIdAndMemberIdForUpdate(101, "owner-member"))
        .thenReturn(Optional.of(activeCourse));

    SaveCourseDraftCommand command =
        new SaveCourseDraftCommand(101, false, null, true, CourseTransport.CAR, null);

    // when
    CourseException exception =
        assertThrows(CourseException.class, () -> service.saveDraft("owner-member", command));

    // then
    assertThat(exception.getErrorCode()).isEqualTo(CourseErrorCode.CANNOT_EDIT_ACTIVE_COURSE);
  }

  @Test
  @DisplayName("기존 DRAFT 갱신 시 transport에 null을 보내면 이동수단을 초기화한다")
  void clearsTransportWhenExplicitlyNullOnDraftUpdate() {
    // given
    LocalDateTime baseTime = LocalDateTime.of(2026, 12, 1, 10, 0);
    Course existingCourse =
        Course.createDraftForSave("owner-member", CourseTransport.CAR, baseTime);
    ReflectionTestUtils.setField(existingCourse, "courseId", 101);
    when(courses.findByIdAndMemberIdForUpdate(101, "owner-member"))
        .thenReturn(Optional.of(existingCourse));

    SaveCourseDraftCommand command = new SaveCourseDraftCommand(101, false, null, true, null, null);

    // when
    SaveCourseDraftResult result = service.saveDraft("owner-member", command);

    // then
    assertThat(result.version()).isEqualTo(2L);
    assertThat(result.transport()).isNull();
    verify(courses)
        .updateDraft(
            eq(101),
            eq(null),
            eq(2L),
            eq(null),
            eq(null),
            eq(null),
            eq(null),
            eq(null),
            any(LocalDateTime.class));
  }

  @Test
  @DisplayName("예상 이동시간의 basedOnVersion이 현재 버전과 일치하면 버전을 올리지 않고 합계와 만료시각을 저장한다")
  void savesTimeEstimateWhenBasedOnVersionMatches() {
    // given
    LocalDateTime baseTime = LocalDateTime.of(2026, 12, 1, 10, 0);
    LocalDateTime calculatedAt = LocalDateTime.of(2026, 12, 1, 10, 5);
    Course existingCourse =
        Course.createDraftForSave("owner-member", CourseTransport.WALKING, baseTime);
    ReflectionTestUtils.setField(existingCourse, "courseId", 101);
    ReflectionTestUtils.setField(existingCourse, "version", 2L);
    CoursePlace firstPlace = CoursePlace.create(existingCourse, 12, 1, 30);
    ReflectionTestUtils.setField(firstPlace, "coursePlaceId", 501);
    CoursePlace secondPlace = CoursePlace.create(existingCourse, 34, 2, 60);
    ReflectionTestUtils.setField(secondPlace, "coursePlaceId", 502);
    existingCourse.getCoursePlaces().add(firstPlace);
    existingCourse.getCoursePlaces().add(secondPlace);
    when(courses.findByIdAndMemberIdForUpdate(101, "owner-member"))
        .thenReturn(Optional.of(existingCourse));

    SaveCourseDraftCommand command =
        new SaveCourseDraftCommand(
            101,
            false,
            null,
            false,
            null,
            new SaveCourseDraftTimeEstimateCommand(2L, 25, calculatedAt));

    // when
    SaveCourseDraftResult result = service.saveDraft("owner-member", command);

    // then
    assertThat(result.created()).isFalse();
    assertThat(result.version()).isEqualTo(2L);
    verify(courses)
        .updateTimeEstimate(
            eq(101),
            eq(25),
            eq(115),
            eq(2L),
            eq(calculatedAt),
            eq(calculatedAt.plusHours(24)),
            any(LocalDateTime.class));
  }

  @Test
  @DisplayName("예상 이동시간의 basedOnVersion이 현재 버전과 다르면 저장하지 않고 폐기한다")
  void discardsTimeEstimateWhenBasedOnVersionDoesNotMatch() {
    // given
    LocalDateTime baseTime = LocalDateTime.of(2026, 12, 1, 10, 0);
    LocalDateTime calculatedAt = LocalDateTime.of(2026, 12, 1, 10, 5);
    Course existingCourse =
        Course.createDraftForSave("owner-member", CourseTransport.WALKING, baseTime);
    ReflectionTestUtils.setField(existingCourse, "courseId", 101);
    ReflectionTestUtils.setField(existingCourse, "version", 3L);
    when(courses.findByIdAndMemberIdForUpdate(101, "owner-member"))
        .thenReturn(Optional.of(existingCourse));

    SaveCourseDraftCommand command =
        new SaveCourseDraftCommand(
            101,
            false,
            null,
            false,
            null,
            new SaveCourseDraftTimeEstimateCommand(2L, 25, calculatedAt));

    // when
    SaveCourseDraftResult result = service.saveDraft("owner-member", command);

    // then
    assertThat(result.version()).isEqualTo(3L);
    verify(courses, never())
        .updateTimeEstimate(eq(101), anyInt(), any(), any(Long.class), any(), any(), any());
  }

  @Test
  @DisplayName("체류시간이 미입력(null)인 방문이 있으면 이동시간은 저장하되 총 예상시간은 null로 저장한다")
  void storesNullEstimatedTotalWhenAnyStayMinuteIsNull() {
    // given
    LocalDateTime baseTime = LocalDateTime.of(2026, 12, 1, 10, 0);
    LocalDateTime calculatedAt = LocalDateTime.of(2026, 12, 1, 10, 5);
    Course existingCourse =
        Course.createDraftForSave("owner-member", CourseTransport.WALKING, baseTime);
    ReflectionTestUtils.setField(existingCourse, "courseId", 101);
    CoursePlace firstPlace = CoursePlace.create(existingCourse, 12, 1, 30);
    ReflectionTestUtils.setField(firstPlace, "coursePlaceId", 501);
    CoursePlace secondPlace = CoursePlace.create(existingCourse, 34, 2, null);
    ReflectionTestUtils.setField(secondPlace, "coursePlaceId", 502);
    existingCourse.getCoursePlaces().add(firstPlace);
    existingCourse.getCoursePlaces().add(secondPlace);
    when(courses.findByIdAndMemberIdForUpdate(101, "owner-member"))
        .thenReturn(Optional.of(existingCourse));

    SaveCourseDraftCommand command =
        new SaveCourseDraftCommand(
            101,
            false,
            null,
            false,
            null,
            new SaveCourseDraftTimeEstimateCommand(1L, 20, calculatedAt));

    // when
    service.saveDraft("owner-member", command);

    // then
    verify(courses)
        .updateTimeEstimate(
            eq(101),
            eq(20),
            eq(null),
            eq(1L),
            eq(calculatedAt),
            eq(calculatedAt.plusHours(24)),
            any(LocalDateTime.class));
  }

  @Test
  @DisplayName("체류시간 합계와 이동시간 합계가 int 범위를 초과하면 INVALID_TIME_ESTIMATE 예외를 던지고 저장하지 않는다")
  void rejectsTimeEstimateWhenEstimatedTotalMinutesOverflowsInt() {
    // given
    LocalDateTime baseTime = LocalDateTime.of(2026, 12, 1, 10, 0);
    LocalDateTime calculatedAt = LocalDateTime.of(2026, 12, 1, 10, 5);
    Course existingCourse =
        Course.createDraftForSave("owner-member", CourseTransport.WALKING, baseTime);
    ReflectionTestUtils.setField(existingCourse, "courseId", 101);
    CoursePlace firstPlace = CoursePlace.create(existingCourse, 12, 1, 30);
    ReflectionTestUtils.setField(firstPlace, "coursePlaceId", 501);
    existingCourse.getCoursePlaces().add(firstPlace);
    when(courses.findByIdAndMemberIdForUpdate(101, "owner-member"))
        .thenReturn(Optional.of(existingCourse));

    SaveCourseDraftCommand command =
        new SaveCourseDraftCommand(
            101,
            false,
            null,
            false,
            null,
            new SaveCourseDraftTimeEstimateCommand(1L, Integer.MAX_VALUE, calculatedAt));

    // when
    CourseException exception =
        assertThrows(CourseException.class, () -> service.saveDraft("owner-member", command));

    // then
    assertThat(exception.getErrorCode()).isEqualTo(CourseErrorCode.INVALID_TIME_ESTIMATE);
    verify(courses, never())
        .updateTimeEstimate(eq(101), anyInt(), any(), any(Long.class), any(), any(), any());
  }

  @Test
  @DisplayName("장소 구성과 순서·이동수단 변경 없이 체류시간만 수정하면 기존 이동시간을 유지하고 총 예상시간을 재계산한다")
  void recalculatesEstimatedTotalWhenOnlyStayMinutesChange() {
    // given
    LocalDateTime baseTime = LocalDateTime.of(2026, 12, 1, 10, 0);
    LocalDateTime calculatedAt = LocalDateTime.of(2026, 12, 1, 10, 5);
    LocalDateTime expiresAt = calculatedAt.plusHours(24);
    Course existingCourse =
        Course.createDraftForSave("owner-member", CourseTransport.WALKING, baseTime);
    ReflectionTestUtils.setField(existingCourse, "courseId", 101);
    ReflectionTestUtils.setField(existingCourse, "version", 2L);
    ReflectionTestUtils.setField(existingCourse, "totalTravelMinutes", 20);
    ReflectionTestUtils.setField(existingCourse, "estimatedTotalMinutes", 110);
    ReflectionTestUtils.setField(existingCourse, "timeEstimateVersion", 2L);
    ReflectionTestUtils.setField(existingCourse, "timeCalculatedAt", calculatedAt);
    ReflectionTestUtils.setField(existingCourse, "timeExpiresAt", expiresAt);
    CoursePlace firstPlace = CoursePlace.create(existingCourse, 12, 1, 30);
    ReflectionTestUtils.setField(firstPlace, "coursePlaceId", 501);
    CoursePlace secondPlace = CoursePlace.create(existingCourse, 34, 2, 60);
    ReflectionTestUtils.setField(secondPlace, "coursePlaceId", 502);
    existingCourse.getCoursePlaces().add(firstPlace);
    existingCourse.getCoursePlaces().add(secondPlace);
    when(courses.findByIdAndMemberIdForUpdate(101, "owner-member"))
        .thenReturn(Optional.of(existingCourse));

    SaveCourseDraftCommand command =
        new SaveCourseDraftCommand(
            101,
            true,
            List.of(
                new SaveCourseDraftPlaceCommand(12, 501, 1, true, 45),
                new SaveCourseDraftPlaceCommand(34, 502, 2, true, 60)),
            false,
            null,
            null);

    // when
    SaveCourseDraftResult result = service.saveDraft("owner-member", command);

    // then
    assertThat(result.version()).isEqualTo(3L);
    verify(courses)
        .updateDraft(
            eq(101),
            eq(CourseTransport.WALKING),
            eq(3L),
            eq(20),
            eq(125),
            eq(2L),
            eq(calculatedAt),
            eq(expiresAt),
            any(LocalDateTime.class));
  }

  @Test
  @DisplayName("최종 확정 사전 검증 시 체류시간이나 일정이 미입력이더라도 DRAFT 순서와 이동수단이 일치하면 준비 정보를 반환한다")
  void preparesConfirmationWhenDraftOrderAndTransportMatch() {
    // given
    LocalDateTime baseTime = LocalDateTime.of(2026, 12, 1, 10, 0);
    Course draft = Course.createDraftForSave("owner-member", CourseTransport.WALKING, baseTime);
    ReflectionTestUtils.setField(draft, "courseId", 101);
    CoursePlace secondPlace = CoursePlace.create(draft, 20, 2, null);
    ReflectionTestUtils.setField(secondPlace, "coursePlaceId", 502);
    CoursePlace firstPlace = CoursePlace.create(draft, 10, 1, 60);
    ReflectionTestUtils.setField(firstPlace, "coursePlaceId", 501);
    draft.getCoursePlaces().add(secondPlace);
    draft.getCoursePlaces().add(firstPlace);
    Theme romantic = mock(Theme.class);
    when(romantic.getName()).thenReturn("로맨틱");
    when(courses.findByIdAndMemberIdForUpdate(101, "owner-member")).thenReturn(Optional.of(draft));
    when(courses.findAllThemes()).thenReturn(List.of(romantic));

    ConfirmCourseCommand command =
        new ConfirmCourseCommand(
            101, List.of(501, 502), CourseTransport.WALKING, CourseVisibility.PUBLIC);

    // when
    CourseConfirmPreparation preparation = service.prepareConfirmation("owner-member", command);

    // then
    assertThat(preparation.courseId()).isEqualTo(101);
    assertThat(preparation.transport()).isEqualTo(CourseTransport.WALKING);
    assertThat(preparation.allowedThemes()).containsExactly("로맨틱");
    assertThat(preparation.visits()).hasSize(2);
    assertThat(preparation.visits().get(0).coursePlaceId()).isEqualTo(501);
    assertThat(preparation.visits().get(0).placeId()).isEqualTo(10);
    assertThat(preparation.visits().get(0).order()).isEqualTo(1);
    assertThat(preparation.visits().get(0).stayMinutes()).isEqualTo(60);
    assertThat(preparation.visits().get(1).coursePlaceId()).isEqualTo(502);
    assertThat(preparation.visits().get(1).stayMinutes()).isNull();
    assertThat(draft.ownsConfirmation(preparation.requestId(), Instant.now())).isTrue();
    CourseException duplicate =
        assertThrows(
            CourseException.class, () -> service.prepareConfirmation("owner-member", command));
    assertThat(duplicate.getErrorCode()).isEqualTo(CourseErrorCode.CONFIRMATION_IN_PROGRESS);
  }

  @Test
  @DisplayName("이미 확정(ACTIVE)된 코스를 확정하려 하면 ALREADY_CONFIRMED 예외를 던진다")
  void rejectsConfirmingAlreadyActiveCourse() {
    // given
    LocalDateTime baseTime = LocalDateTime.of(2026, 12, 1, 10, 0);
    Course activeCourse =
        Course.createDraftForSave("owner-member", CourseTransport.WALKING, baseTime);
    ReflectionTestUtils.setField(activeCourse, "courseId", 101);
    ReflectionTestUtils.setField(activeCourse, "status", CourseStatus.ACTIVE);
    when(courses.findByIdAndMemberIdForUpdate(101, "owner-member"))
        .thenReturn(Optional.of(activeCourse));

    ConfirmCourseCommand command =
        new ConfirmCourseCommand(
            101, List.of(501, 502), CourseTransport.WALKING, CourseVisibility.PUBLIC);

    // when
    CourseException exception =
        assertThrows(
            CourseException.class, () -> service.prepareConfirmation("owner-member", command));

    // then
    assertThat(exception.getErrorCode()).isEqualTo(CourseErrorCode.ALREADY_CONFIRMED);
  }

  @Test
  @DisplayName("저장된 DRAFT 이동수단이 없거나 요청과 다르면 INVALID_CONFIRM_TRANSPORT 예외를 던진다")
  void rejectsConfirmWhenTransportMismatchesDraft() {
    // given
    LocalDateTime baseTime = LocalDateTime.of(2026, 12, 1, 10, 0);
    Course draft = Course.createDraftForSave("owner-member", CourseTransport.CAR, baseTime);
    ReflectionTestUtils.setField(draft, "courseId", 101);
    when(courses.findByIdAndMemberIdForUpdate(101, "owner-member")).thenReturn(Optional.of(draft));

    ConfirmCourseCommand command =
        new ConfirmCourseCommand(
            101, List.of(501, 502), CourseTransport.WALKING, CourseVisibility.PUBLIC);

    // when
    CourseException exception =
        assertThrows(
            CourseException.class, () -> service.prepareConfirmation("owner-member", command));

    // then
    assertThat(exception.getErrorCode()).isEqualTo(CourseErrorCode.INVALID_CONFIRM_TRANSPORT);
  }

  @Test
  @DisplayName("확정 요청의 coursePlaceIds 순서가 저장된 DRAFT와 다르면 INVALID_CONFIRM_PLACES 예외를 던진다")
  void rejectsConfirmWhenCoursePlaceIdsOrderMismatchesDraft() {
    // given
    LocalDateTime baseTime = LocalDateTime.of(2026, 12, 1, 10, 0);
    Course draft = Course.createDraftForSave("owner-member", CourseTransport.WALKING, baseTime);
    ReflectionTestUtils.setField(draft, "courseId", 101);
    CoursePlace firstPlace = CoursePlace.create(draft, 10, 1, 30);
    ReflectionTestUtils.setField(firstPlace, "coursePlaceId", 501);
    CoursePlace secondPlace = CoursePlace.create(draft, 20, 2, 30);
    ReflectionTestUtils.setField(secondPlace, "coursePlaceId", 502);
    draft.getCoursePlaces().add(firstPlace);
    draft.getCoursePlaces().add(secondPlace);
    when(courses.findByIdAndMemberIdForUpdate(101, "owner-member")).thenReturn(Optional.of(draft));

    ConfirmCourseCommand command =
        new ConfirmCourseCommand(
            101, List.of(502, 501), CourseTransport.WALKING, CourseVisibility.PUBLIC);

    // when
    CourseException exception =
        assertThrows(
            CourseException.class, () -> service.prepareConfirmation("owner-member", command));

    // then
    assertThat(exception.getErrorCode()).isEqualTo(CourseErrorCode.INVALID_CONFIRM_PLACES);
  }

  @Test
  @DisplayName("저장된 DRAFT에 동일 장소가 3회 이상 포함되어 있으면 MAX_PLACE_DUPLICATION_EXCEEDED 예외를 던진다")
  void rejectsConfirmWhenDraftContainsMoreThanTwoDuplicatePlaces() {
    // given
    LocalDateTime baseTime = LocalDateTime.of(2026, 12, 1, 10, 0);
    Course draft = Course.createDraftForSave("owner-member", CourseTransport.WALKING, baseTime);
    ReflectionTestUtils.setField(draft, "courseId", 101);
    for (int index = 1; index <= 3; index++) {
      CoursePlace place = CoursePlace.create(draft, 10, index, 30);
      ReflectionTestUtils.setField(place, "coursePlaceId", 500 + index);
      draft.getCoursePlaces().add(place);
    }
    when(courses.findByIdAndMemberIdForUpdate(101, "owner-member")).thenReturn(Optional.of(draft));

    ConfirmCourseCommand command =
        new ConfirmCourseCommand(
            101, List.of(501, 502, 503), CourseTransport.WALKING, CourseVisibility.PUBLIC);

    // when
    CourseException exception =
        assertThrows(
            CourseException.class, () -> service.prepareConfirmation("owner-member", command));

    // then
    assertThat(exception.getErrorCode()).isEqualTo(CourseErrorCode.MAX_PLACE_DUPLICATION_EXCEEDED);
  }

  @Test
  @DisplayName("생성 결과를 검증한 뒤 콘셉트와 첫 번째 장소 지역을 교체하고 ACTIVE 상태와 공개 범위를 확정 저장한다")
  void completesConfirmationAndPersistsActiveCourse() {
    // given
    LocalDateTime baseTime = LocalDateTime.of(2026, 12, 1, 10, 0);
    Course draft = Course.createDraftForSave("owner-member", CourseTransport.WALKING, baseTime);
    ReflectionTestUtils.setField(draft, "courseId", 101);
    Theme romantic = mock(Theme.class);
    when(romantic.getName()).thenReturn("로맨틱");
    when(courses.findByIdAndMemberIdForUpdate(101, "owner-member")).thenReturn(Optional.of(draft));
    when(courses.findThemesByNames(List.of("로맨틱"))).thenReturn(List.of(romantic));
    when(courses.saveAndFlush(draft)).thenReturn(draft);
    when(courses.confirmCourse(anyInt(), any(), any(), any(), any(), any(), any())).thenReturn(1);

    ConfirmCourseCommand command =
        new ConfirmCourseCommand(
            101, List.of(501, 502), CourseTransport.WALKING, CourseVisibility.PUBLIC);
    CourseSummaryGenerationResult generated =
        new CourseSummaryGenerationResult(
            "  성수 카페 외 1곳 코스  ", List.of("로맨틱"), "  성수 카페 -> 서울숲 코스입니다.  ", List.of("  예약 확인  "));

    UUID requestId = UUID.randomUUID();
    draft.beginConfirmation(requestId, Instant.now().plusSeconds(60));
    CourseConfirmPreparation preparation =
        new CourseConfirmPreparation(
            101, CourseTransport.WALKING, List.of(), List.of(), requestId, draft.getVersion());

    // when
    ConfirmCourseResult result =
        service.completeConfirmation("owner-member", command, preparation, generated, List.of(10));

    // then
    assertThat(result.courseId()).isEqualTo(101);
    assertThat(result.title()).isEqualTo("성수 카페 외 1곳 코스");
    assertThat(result.themes()).containsExactly("로맨틱");
    assertThat(result.courseSummary()).isEqualTo("성수 카페 -> 서울숲 코스입니다.");
    assertThat(result.status()).isEqualTo(CourseStatus.ACTIVE);
    assertThat(result.visibility()).isEqualTo(CourseVisibility.PUBLIC);
    assertThat(result.beforeVisit()).containsExactly("예약 확인");
    assertThat(result.confirmedAt()).isNotNull();
    assertThat(draft.getThemes()).hasSize(1);
    assertThat(draft.getRegions()).extracting(RegionCourse::getRegionId).containsExactly(10);
    verify(courses)
        .confirmCourse(
            eq(101),
            eq("성수 카페 외 1곳 코스"),
            eq("성수 카페 -> 서울숲 코스입니다."),
            eq(List.of("예약 확인")),
            eq(CourseStatus.ACTIVE),
            eq(CourseVisibility.PUBLIC),
            any(LocalDateTime.class));
  }

  @Test
  @DisplayName("생성된 제목이 40자를 초과하거나 허용되지 않은 콘셉트가 포함되면 AI_GENERATION_FAILED를 던진다")
  void rejectsInvalidGeneratedSummaryWithoutConfirmingCourse() {
    // given
    ConfirmCourseCommand command =
        new ConfirmCourseCommand(
            101, List.of(501, 502), CourseTransport.WALKING, CourseVisibility.PUBLIC);
    CourseSummaryGenerationResult tooLongTitle =
        new CourseSummaryGenerationResult("가".repeat(41), List.of(), "소개글", List.of());

    // when
    CourseException exception =
        assertThrows(
            CourseException.class,
            () ->
                service.completeConfirmation(
                    "owner-member", command, null, tooLongTitle, List.of(10)));

    // then
    assertThat(exception.getErrorCode()).isEqualTo(CourseErrorCode.AI_GENERATION_FAILED);
    verifyNoInteractions(courses);
  }

  @Test
  @DisplayName("생성된 콘셉트에 DB 미등록 항목이 있으면 AI_GENERATION_FAILED를 던지고 확정 저장하지 않는다")
  void rejectsUnregisteredGeneratedThemeOnCompleteConfirmation() {
    // given
    LocalDateTime baseTime = LocalDateTime.of(2026, 12, 1, 10, 0);
    Course draft = Course.createDraftForSave("owner-member", CourseTransport.WALKING, baseTime);
    ReflectionTestUtils.setField(draft, "courseId", 101);
    when(courses.findByIdAndMemberIdForUpdate(101, "owner-member")).thenReturn(Optional.of(draft));
    when(courses.findThemesByNames(List.of("없는테마"))).thenReturn(List.of());

    ConfirmCourseCommand command =
        new ConfirmCourseCommand(
            101, List.of(501, 502), CourseTransport.WALKING, CourseVisibility.PUBLIC);
    CourseSummaryGenerationResult generated =
        new CourseSummaryGenerationResult("제목", List.of("없는테마"), "소개글", List.of());

    UUID requestId = UUID.randomUUID();
    draft.beginConfirmation(requestId, Instant.now().plusSeconds(60));
    CourseConfirmPreparation preparation =
        new CourseConfirmPreparation(
            101, CourseTransport.WALKING, List.of(), List.of(), requestId, draft.getVersion());

    // when
    CourseException exception =
        assertThrows(
            CourseException.class,
            () ->
                service.completeConfirmation(
                    "owner-member", command, preparation, generated, List.of(10)));

    // then
    assertThat(exception.getErrorCode()).isEqualTo(CourseErrorCode.AI_GENERATION_FAILED);
    verify(courses, never()).confirmCourse(anyInt(), any(), any(), any(), any(), any(), any());
  }

  @Test
  @DisplayName("장소를 추가하면 예상시간 스냅샷 무효화 및 버전 증가 쿼리를 호출한다")
  void invalidatesTimeEstimateAndIncrementsVersionOnAddPlace() {
    // given
    LocalDateTime baseTime = LocalDateTime.of(2026, 12, 1, 10, 0);
    Course course =
        Course.createDraft(
            "member-1", "공개 코스", CourseTransport.WALKING, baseTime, null, List.of(), baseTime);
    ReflectionTestUtils.setField(course, "courseId", 1);
    populateTimeEstimate(course, 1L, 30, 90, baseTime);
    addPlace(course, 10, null, 30);
    addPlace(course, 20, null, 30);
    when(courses.findByIdAndMemberIdForUpdate(1, "member-1")).thenReturn(Optional.of(course));
    when(courses.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));

    // when
    service.addPlace("member-1", new AddCoursePlaceCommand(1, 30, null, 180));

    // then
    verify(courses).invalidateTimeEstimate(eq(1), any(LocalDateTime.class));
  }

  @Test
  @DisplayName("장소 순서를 변경하면 예상시간 스냅샷 무효화 및 버전 증가 쿼리를 호출한다")
  void invalidatesTimeEstimateAndIncrementsVersionOnUpdatePlaceOrders() {
    // given
    LocalDateTime baseTime = LocalDateTime.of(2026, 12, 1, 10, 0);
    Course course =
        Course.createDraft(
            "member-1", "코스", CourseTransport.WALKING, baseTime, null, List.of(), baseTime);
    ReflectionTestUtils.setField(course, "courseId", 1);
    populateTimeEstimate(course, 2L, 25, 130, baseTime);
    CoursePlace p1 = addPlace(course, 10, null, 60);
    CoursePlace p2 = addPlace(course, 20, null, 45);
    ReflectionTestUtils.setField(p1, "coursePlaceId", 101);
    ReflectionTestUtils.setField(p2, "coursePlaceId", 102);
    when(courses.findByIdAndMemberIdForUpdate(1, "member-1")).thenReturn(Optional.of(course));
    when(courses.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));

    // when
    service.updatePlaceOrders("member-1", new UpdateCoursePlaceOrdersCommand(1, List.of(102, 101)));

    // then
    verify(courses).invalidateTimeEstimate(eq(1), any(LocalDateTime.class));
  }

  @Test
  @DisplayName("장소를 삭제하면 예상시간 스냅샷 무효화 및 버전 증가 쿼리를 호출한다")
  void invalidatesTimeEstimateAndIncrementsVersionOnRemovePlace() {
    // given
    LocalDateTime baseTime = LocalDateTime.of(2026, 12, 1, 10, 0);
    Course course =
        Course.createDraft(
            "member-1", "코스", CourseTransport.WALKING, baseTime, null, List.of(), baseTime);
    ReflectionTestUtils.setField(course, "courseId", 1);
    populateTimeEstimate(course, 3L, 20, 125, baseTime);
    CoursePlace p1 = addPlace(course, 10, null, 60);
    CoursePlace p2 = addPlace(course, 20, null, 45);
    ReflectionTestUtils.setField(p1, "coursePlaceId", 101);
    ReflectionTestUtils.setField(p2, "coursePlaceId", 102);
    when(courses.findByIdAndMemberIdForUpdate(1, "member-1")).thenReturn(Optional.of(course));
    when(courses.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));

    // when
    service.removePlace("member-1", 1, 102);

    // then
    verify(courses).invalidateTimeEstimate(eq(1), any(LocalDateTime.class));
  }

  private void populateTimeEstimate(
      Course course,
      long version,
      int totalTravelMinutes,
      int estimatedTotalMinutes,
      LocalDateTime calculatedAt) {
    ReflectionTestUtils.setField(course, "version", version);
    ReflectionTestUtils.setField(course, "totalTravelMinutes", totalTravelMinutes);
    ReflectionTestUtils.setField(course, "estimatedTotalMinutes", estimatedTotalMinutes);
    ReflectionTestUtils.setField(course, "timeEstimateVersion", version);
    ReflectionTestUtils.setField(course, "timeCalculatedAt", calculatedAt);
    ReflectionTestUtils.setField(course, "timeExpiresAt", calculatedAt.plusHours(24));
  }
}
