package com.todayit.course.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.groups.Tuple.tuple;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.todayit.common.pagination.PageResult;
import com.todayit.course.entity.Course;
import com.todayit.course.entity.CoursePlace;
import com.todayit.course.entity.CourseStatus;
import com.todayit.course.entity.CourseTransport;
import com.todayit.course.entity.CourseVisibility;
import com.todayit.course.entity.RegionCourse;
import com.todayit.course.entity.Theme;
import com.todayit.course.exception.CourseErrorCode;
import com.todayit.course.exception.CourseException;
import com.todayit.course.service.command.AddCoursePlaceCommand;
import com.todayit.course.service.command.ConfirmCourseCommand;
import com.todayit.course.service.command.CourseSearchCommand;
import com.todayit.course.service.command.CreateCourseCommand;
import com.todayit.course.service.command.SaveCourseDraftCommand;
import com.todayit.course.service.command.SaveCourseDraftPlaceCommand;
import com.todayit.course.service.command.UpdateCourseConditionsCommand;
import com.todayit.course.service.command.UpdateCoursePlaceOrdersCommand;
import com.todayit.course.service.model.AddCoursePlaceEntities;
import com.todayit.course.service.model.AddCoursePlaceResult;
import com.todayit.course.service.model.ConfirmCourseResult;
import com.todayit.course.service.model.CopyCourseResult;
import com.todayit.course.service.model.CourseAuthorProfile;
import com.todayit.course.service.model.CourseCardPlaceResult;
import com.todayit.course.service.model.CourseCardResult;
import com.todayit.course.service.model.CourseConfirmPreparation;
import com.todayit.course.service.model.CourseDetailResult;
import com.todayit.course.service.model.CourseDurationFilter;
import com.todayit.course.service.model.CourseEstimatedTimeResult;
import com.todayit.course.service.model.CourseLikeResult;
import com.todayit.course.service.model.CoursePlaceItem;
import com.todayit.course.service.model.CourseScrapResult;
import com.todayit.course.service.model.CourseScrapSort;
import com.todayit.course.service.model.CourseSort;
import com.todayit.course.service.model.CreateCourseResult;
import com.todayit.course.service.model.DraftCourseCardResult;
import com.todayit.course.service.model.MyCourseCardResult;
import com.todayit.course.service.model.MyCourseSort;
import com.todayit.course.service.model.RemoveCoursePlaceResult;
import com.todayit.course.service.model.SaveCourseDraftPlaceResult;
import com.todayit.course.service.model.SaveCourseDraftResult;
import com.todayit.course.service.model.UpdateCourseConditionsResult;
import com.todayit.course.service.model.UpdateCoursePlaceOrdersResult;
import com.todayit.course.service.model.UpdateCourseTransportResult;
import com.todayit.course.service.model.UpdateCourseVisibilityResult;
import com.todayit.recommendation.ai.CourseSummaryGenerationInput;
import com.todayit.recommendation.ai.CourseSummaryGenerationResult;
import com.todayit.recommendation.ai.CourseSummaryGenerationService;
import com.todayit.recommendation.ai.CourseSummaryVisitInput;
import com.todayit.region.service.RegionQueryService;
import com.todayit.region.service.model.RegionFilter;
import com.todayit.region.service.model.RegionSummaryResult;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class CourseFacadeTest {

  @Mock private RegionQueryService regions;
  @Mock private CourseCommandService courses;
  @Mock private CourseQueryService courseQueryService;
  @Mock private PlaceCourseQueryService placeCourseQueryService;
  @Mock private CourseReactionQueryService courseReactionQueryService;
  @Mock private MemberCourseAuthorQueryService memberCourseAuthorQueryService;
  @Mock private CourseSummaryGenerationService courseSummaryGenerationService;

  @InjectMocks private CourseFacade facade;

  @Test
  @DisplayName("공개 코스 목록을 필터와 정렬에 맞게 조회하고 카드 모델 페이지로 반환한다")
  void findsCoursesWithFiltersSuccessfully() {
    // given
    Theme theme = mock(Theme.class);
    when(theme.getName()).thenReturn("로맨틱");

    Course course =
        Course.createDraft(
            "member-1",
            "행궁동 데이트 코스",
            CourseTransport.WALKING,
            LocalDateTime.of(2026, 11, 24, 10, 0),
            LocalDateTime.of(2026, 11, 24, 18, 0),
            List.of(theme),
            LocalDateTime.of(2026, 11, 24, 9, 0));
    ReflectionTestUtils.setField(course, "courseId", 1);
    ReflectionTestUtils.setField(course, "courseSummary", "행궁동 감성 산책 코스");
    ReflectionTestUtils.setField(course, "status", CourseStatus.ACTIVE);
    ReflectionTestUtils.setField(course, "visibility", CourseVisibility.PUBLIC);
    ReflectionTestUtils.setField(course, "estimatedTotalMinutes", 180);
    ReflectionTestUtils.setField(course, "timeExpiresAt", LocalDateTime.now().plusHours(12));
    course.getRegions().add(RegionCourse.create(course, 7));
    addPlace(course, 20, 3, 45);
    addPlace(course, 15, 2, 30);
    addPlace(course, 10, 1, 60);

    List<RegionFilter> regionFilters = List.of(new RegionFilter("41", List.of("111")));
    CourseSearchCommand command =
        new CourseSearchCommand(
            regionFilters,
            List.of("로맨틱"),
            null,
            CourseTransport.WALKING,
            CourseSort.POPULAR,
            0,
            20);

    when(regions.findRegionIds(regionFilters)).thenReturn(List.of(7));
    when(courseQueryService.findPublicCourses(
            eq(List.of(7)),
            eq(List.of("로맨틱")),
            eq(CourseTransport.WALKING),
            any(PageRequest.class)))
        .thenReturn(new PageImpl<>(List.of(course), PageRequest.of(0, 20), 1));
    when(placeCourseQueryService.findPlacesByIds(List.of(20, 15, 10)))
        .thenReturn(
            Map.of(
                10,
                new CoursePlaceItem(
                    10,
                    "장소 1",
                    "CAFE",
                    "주소 1",
                    BigDecimal.valueOf(37.1),
                    BigDecimal.valueOf(127.1),
                    "https://example.com/place-1.jpg"),
                15,
                new CoursePlaceItem(
                    15,
                    "장소 2",
                    "RESTAURANT",
                    "주소 2",
                    BigDecimal.valueOf(37.2),
                    BigDecimal.valueOf(127.2),
                    null),
                20,
                new CoursePlaceItem(
                    20,
                    "장소 3",
                    "NATURE_WALK",
                    "주소 3",
                    BigDecimal.valueOf(37.3),
                    BigDecimal.valueOf(127.3),
                    "https://example.com/place-3.jpg")));
    when(courseReactionQueryService.countLikes(List.of(1)))
        .thenReturn(List.<Object[]>of(new Object[] {1, 15L}));
    when(regions.getRegionSummary(List.of(7)))
        .thenReturn(new RegionSummaryResult("41", "경기도", "111", "수원시 장안구"));

    // when
    PageResult<CourseCardResult> result = facade.findCourses(command, null);

    // then
    verify(courseQueryService).validateThemes(List.of("로맨틱"));
    assertThat(result.totalElements()).isEqualTo(1L);
    assertThat(result.content()).hasSize(1);
    CourseCardResult card = result.content().getFirst();
    assertThat(card.courseId()).isEqualTo(1);
    assertThat(card.title()).isEqualTo("행궁동 데이트 코스");
    assertThat(card.courseSummary()).isEqualTo("행궁동 감성 산책 코스");
    assertThat(card.places())
        .containsExactly(
            new CourseCardPlaceResult(1, 10, "장소 1", "CAFE", "https://example.com/place-1.jpg"),
            new CourseCardPlaceResult(2, 15, "장소 2", "RESTAURANT", null),
            new CourseCardPlaceResult(
                3, 20, "장소 3", "NATURE_WALK", "https://example.com/place-3.jpg"));
    assertThat(card.region().sidoName()).isEqualTo("경기도");
    assertThat(card.region().sigunguName()).isEqualTo("수원시 장안구");
    assertThat(card.themes()).containsExactly("로맨틱");
    assertThat(card.durationMinutes()).isEqualTo(180);
    assertThat(card.transport()).isEqualTo(CourseTransport.WALKING);
    assertThat(card.status()).isEqualTo(CourseStatus.ACTIVE);
    assertThat(card.visibility()).isEqualTo(CourseVisibility.PUBLIC);
    assertThat(card.placeCount()).isEqualTo(3);
    assertThat(card.likeCount()).isEqualTo(15L);
    assertThat(card.liked()).isFalse();
    verify(courseReactionQueryService, never()).findLikedCourseIds(any(), any());
  }

  @Test
  @DisplayName("로그인한 회원이 코스 목록을 조회하면 각 코스의 좋아요 여부를 일괄 조회해 설정한다")
  void setsLikedStatusForAuthenticatedMemberOnFindCourses() {
    // given
    LocalDateTime base = LocalDateTime.of(2026, 12, 1, 10, 0);
    Course likedCourse =
        Course.createDraft(
            "author-1", "좋아요 코스", CourseTransport.WALKING, base, null, List.of(), base);
    ReflectionTestUtils.setField(likedCourse, "courseId", 1);
    ReflectionTestUtils.setField(likedCourse, "status", CourseStatus.ACTIVE);
    ReflectionTestUtils.setField(likedCourse, "visibility", CourseVisibility.PUBLIC);
    Course unlikedCourse =
        Course.createDraft("author-2", "미좋아요 코스", CourseTransport.CAR, base, null, List.of(), base);
    ReflectionTestUtils.setField(unlikedCourse, "courseId", 2);
    ReflectionTestUtils.setField(unlikedCourse, "status", CourseStatus.ACTIVE);
    ReflectionTestUtils.setField(unlikedCourse, "visibility", CourseVisibility.PUBLIC);

    CourseSearchCommand command =
        new CourseSearchCommand(List.of(), List.of(), null, null, CourseSort.LATEST, 0, 20);
    when(courseQueryService.findPublicCourses(eq(List.of()), eq(List.of()), eq(null), any()))
        .thenReturn(new PageImpl<>(List.of(likedCourse, unlikedCourse), PageRequest.of(0, 20), 2));
    when(courseReactionQueryService.countLikes(List.of(1, 2)))
        .thenReturn(List.<Object[]>of(new Object[] {1, 5L}));
    when(courseReactionQueryService.findLikedCourseIds("member-1", List.of(1, 2)))
        .thenReturn(Set.of(1));
    when(regions.getRegionSummary(List.of())).thenReturn(null);

    // when
    PageResult<CourseCardResult> result = facade.findCourses(command, "member-1");

    // then
    assertThat(result.content())
        .extracting(CourseCardResult::courseId, CourseCardResult::liked)
        .containsExactly(tuple(1, true), tuple(2, false));
    verify(courseReactionQueryService).findLikedCourseIds("member-1", List.of(1, 2));
  }

  @Test
  @DisplayName("소요 시간 구간 필터를 조회 서비스에 전달한다")
  void returnsEmptyPageWhenDurationFilterIsPresent() {
    // given
    CourseSearchCommand command =
        new CourseSearchCommand(
            List.of(),
            List.of("로맨틱"),
            CourseDurationFilter.TWO_TO_FOUR_HOURS,
            null,
            CourseSort.LATEST,
            0,
            20);

    when(courseQueryService.findPublicCoursesInDuration(any(), any(), any(), any(), any()))
        .thenReturn(org.springframework.data.domain.Page.empty());
    // when
    PageResult<CourseCardResult> result = facade.findCourses(command, null);

    // then
    verify(courseQueryService).validateThemes(List.of("로맨틱"));
    assertThat(result.content()).isEmpty();
    assertThat(result.totalElements()).isZero();
    verifyNoInteractions(placeCourseQueryService);
  }

  @Test
  @DisplayName("예상시간이 만료된 코스는 목록 카드의 durationMinutes를 null로 반환한다")
  void returnsNullDurationMinutesOnCourseCardWhenTimeEstimateExpired() {
    // given
    LocalDateTime start = LocalDateTime.of(2026, 12, 1, 10, 0);
    Course course =
        Course.createDraft(
            "author-1", "만료 코스", CourseTransport.CAR, start, start.plusHours(3), List.of(), start);
    ReflectionTestUtils.setField(course, "courseId", 2);
    ReflectionTestUtils.setField(course, "status", CourseStatus.ACTIVE);
    ReflectionTestUtils.setField(course, "visibility", CourseVisibility.PUBLIC);
    ReflectionTestUtils.setField(course, "estimatedTotalMinutes", 150);
    ReflectionTestUtils.setField(course, "timeExpiresAt", LocalDateTime.now().minusMinutes(5));
    CourseSearchCommand command =
        new CourseSearchCommand(List.of(), List.of(), null, null, CourseSort.LATEST, 0, 20);
    when(courseQueryService.findPublicCourses(eq(List.of()), eq(List.of()), eq(null), any()))
        .thenReturn(new PageImpl<>(List.of(course), PageRequest.of(0, 20), 1));
    when(courseReactionQueryService.countLikes(List.of(2))).thenReturn(List.of());
    when(regions.getRegionSummary(List.of())).thenReturn(null);

    // when
    PageResult<CourseCardResult> result = facade.findCourses(command, null);

    // then
    assertThat(result.content()).hasSize(1);
    assertThat(result.content().getFirst().durationMinutes()).isNull();
    assertThat(result.content().getFirst().places()).isEmpty();
  }

  @Test
  @DisplayName("코스 생성 명령을 CourseCommandService에 정상적으로 위임한다")
  void createsCourseSuccessfully() {
    // given
    CreateCourseCommand command =
        new CreateCourseCommand(
            "코스",
            List.of("CAFE"),
            LocalDateTime.of(2026, 12, 1, 10, 0),
            null,
            CourseTransport.WALKING);
    CreateCourseResult expected = new CreateCourseResult(1);
    when(courses.createCourse("member-1", command)).thenReturn(expected);

    // when
    CreateCourseResult result = facade.createCourse("member-1", command);

    // then
    assertThat(result).isEqualTo(expected);
    verify(courses).createCourse("member-1", command);
  }

  @Test
  @DisplayName("장소가 유효하면 CourseCommandService에 장소 추가를 위임한다")
  void addsPlaceToCourseSuccessfully() {
    // given
    AddCoursePlaceCommand command = new AddCoursePlaceCommand(1, 10, 1, 60);
    CoursePlace addedPlace = mock(CoursePlace.class);
    when(addedPlace.getCoursePlaceId()).thenReturn(100);
    when(addedPlace.getPlaceId()).thenReturn(10);
    when(addedPlace.getOrder()).thenReturn(1);
    when(addedPlace.getStayMinute()).thenReturn(60);

    AddCoursePlaceEntities entities = new AddCoursePlaceEntities(addedPlace, List.of(addedPlace));
    when(placeCourseQueryService.existsActivePlace(10)).thenReturn(true);
    when(courses.addPlace("member-1", command)).thenReturn(entities);
    when(placeCourseQueryService.findPlacesByIds(List.of(10)))
        .thenReturn(
            Map.of(
                10,
                new CoursePlaceItem(
                    10,
                    "블루보틀 삼청",
                    "CAFE_DESSERT",
                    "서울특별시 종로구 북촌로 5길",
                    BigDecimal.valueOf(37.5),
                    BigDecimal.valueOf(127.0),
                    "image.jpg")));

    // when
    AddCoursePlaceResult result = facade.addPlaceToCourse("member-1", command);

    // then
    assertThat(result.addedPlace().coursePlaceId()).isEqualTo(100);
    assertThat(result.addedPlace().name()).isEqualTo("블루보틀 삼청");
    assertThat(result.places()).hasSize(1);
    verify(courses).addPlace("member-1", command);
  }

  @Test
  @DisplayName("장소가 존재하지 않거나 비활성 상태이면 PlaceNotFoundException을 던진다")
  void throwsExceptionWhenPlaceNotFound() {
    // given
    AddCoursePlaceCommand command = new AddCoursePlaceCommand(1, 999, 1, 60);
    when(placeCourseQueryService.existsActivePlace(999)).thenReturn(false);

    // when
    CourseException exception =
        assertThrows(CourseException.class, () -> facade.addPlaceToCourse("member-1", command));

    // then
    assertThat(exception.getErrorCode()).isEqualTo(CourseErrorCode.PLACE_NOT_FOUND);
    verifyNoInteractions(courses);
  }

  @Test
  @DisplayName("코스 상세 정보를 정상적으로 조합하여 반환한다")
  void getsCourseDetailSuccessfully() {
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

    RegionSummaryResult regionResult = new RegionSummaryResult("11", "서울특별시", "110", "종로구");
    CoursePlaceItem placeItem =
        new CoursePlaceItem(
            10,
            "블루보틀 삼청",
            "CAFE_DESSERT",
            "서울특별시 종로구 북촌로 5길",
            new BigDecimal("37.58123400"),
            new BigDecimal("126.98123400"),
            "https://example.com/place.jpg");

    when(courseQueryService.getCourse(1)).thenReturn(course);
    when(regions.getRegionSummary(List.of())).thenReturn(regionResult);
    when(placeCourseQueryService.findPlacesByIds(List.of(10))).thenReturn(Map.of(10, placeItem));
    when(courseReactionQueryService.isLiked("member-1", 1)).thenReturn(true);
    when(courseReactionQueryService.isScrapped("member-1", 1)).thenReturn(false);
    when(memberCourseAuthorQueryService.getAuthorProfile("member-1"))
        .thenReturn(new CourseAuthorProfile("오잇러버", "https://example.com/profile.jpg"));

    // when
    CourseDetailResult result = facade.getCourseDetail(1, "member-1");

    // then
    assertThat(result.title()).isEqualTo("코스");
    assertThat(result.authorDisplayName()).isEqualTo("오잇러버");
    assertThat(result.authorProfileImageUrl()).isEqualTo("https://example.com/profile.jpg");
    assertThat(result.region()).isNotNull();
    assertThat(result.region().sidoName()).isEqualTo("서울특별시");
    assertThat(result.region().sigunguName()).isEqualTo("종로구");
    assertThat(result.isWriter()).isTrue();
    assertThat(result.liked()).isTrue();
    assertThat(result.scrapped()).isFalse();
    assertThat(result.beforeVisit()).isEmpty();
    assertThat(result.places()).hasSize(1);
    assertThat(result.places().get(0).name()).isEqualTo("블루보틀 삼청");
    assertThat(result.places().get(0).stayMinutes()).isEqualTo(60);
  }

  @Test
  @DisplayName("지역 정보가 없는 코스도 NullPointerException 없이 조회된다")
  void getsCourseDetailWithoutRegionsSuccessfully() {
    // given
    Course course =
        Course.createDraft(
            "member-1",
            "지역 없는 코스",
            CourseTransport.WALKING,
            LocalDateTime.of(2026, 12, 1, 10, 0),
            null,
            List.of(),
            LocalDateTime.now());

    when(courseQueryService.getCourse(1)).thenReturn(course);
    when(regions.getRegionSummary(List.of())).thenReturn(null);
    when(memberCourseAuthorQueryService.getAuthorProfile("member-1"))
        .thenReturn(CourseAuthorProfile.inactive());

    // when
    CourseDetailResult result = facade.getCourseDetail(1, "member-1");

    // then
    assertThat(result.title()).isEqualTo("지역 없는 코스");
    assertThat(result.authorDisplayName()).isEqualTo("ToDayIt");
    assertThat(result.authorProfileImageUrl()).isNull();
    assertThat(result.region()).isNull();
    assertThat(result.places()).isEmpty();
    assertThat(result.liked()).isFalse();
    assertThat(result.scrapped()).isFalse();
    assertThat(result.beforeVisit()).isEmpty();
  }

  @Test
  @DisplayName("접근 권한이 없는 코스 상세 조회 시 CourseException을 던진다")
  void throwsExceptionWhenCannotAccessCourse() {
    // given
    Course course =
        Course.createDraft(
            "member-1",
            "비공개 코스",
            CourseTransport.WALKING,
            LocalDateTime.of(2026, 12, 1, 10, 0),
            null,
            List.of(),
            LocalDateTime.now());
    when(courseQueryService.getCourse(1)).thenReturn(course);

    // when
    CourseException exception =
        assertThrows(CourseException.class, () -> facade.getCourseDetail(1, "member-2"));

    // then
    assertThat(exception.getErrorCode()).isEqualTo(CourseErrorCode.NOT_FOUND);
    verifyNoInteractions(placeCourseQueryService);
  }

  @Test
  @DisplayName("코스 장소 순서 변경을 정상적으로 위임한다")
  void updatesCoursePlaceOrdersSuccessfully() {
    // given
    UpdateCoursePlaceOrdersCommand command =
        new UpdateCoursePlaceOrdersCommand(1, List.of(3, 1, 2));
    CoursePlace p = mock(CoursePlace.class);
    when(p.getCoursePlaceId()).thenReturn(101);
    when(p.getPlaceId()).thenReturn(10);
    when(p.getOrder()).thenReturn(1);
    when(p.getStayMinute()).thenReturn(60);

    when(courses.updatePlaceOrders("member-1", command)).thenReturn(List.of(p));
    when(placeCourseQueryService.findPlacesByIds(List.of(10)))
        .thenReturn(
            Map.of(
                10,
                new CoursePlaceItem(
                    10,
                    "장소",
                    "카페",
                    "주소",
                    BigDecimal.valueOf(37.5),
                    BigDecimal.valueOf(127.0),
                    "image.jpg")));

    // when
    UpdateCoursePlaceOrdersResult result = facade.updateCoursePlaceOrders("member-1", command);

    // then
    assertThat(result.places()).hasSize(1);
    verify(courses).updatePlaceOrders("member-1", command);
  }

  @Test
  @DisplayName("코스 장소 삭제를 정상적으로 위임하고 남은 장소 목록을 반환한다")
  void removesPlaceFromCourseSuccessfully() {
    // given
    CoursePlace remainingPlace = mock(CoursePlace.class);
    when(remainingPlace.getCoursePlaceId()).thenReturn(20);
    when(remainingPlace.getPlaceId()).thenReturn(200);
    when(remainingPlace.getOrder()).thenReturn(1);
    when(remainingPlace.getStayMinute()).thenReturn(30);

    when(courses.removePlace("member-1", 1, 10)).thenReturn(List.of(remainingPlace));
    when(placeCourseQueryService.findPlacesByIds(List.of(200)))
        .thenReturn(
            Map.of(
                200,
                new CoursePlaceItem(
                    200,
                    "장소",
                    "카페",
                    "주소",
                    BigDecimal.valueOf(37.5),
                    BigDecimal.valueOf(127.0),
                    "image.jpg")));

    // when
    RemoveCoursePlaceResult result = facade.removePlaceFromCourse("member-1", 1, 10);

    // then
    assertThat(result.deletedCoursePlaceId()).isEqualTo(10);
    assertThat(result.places()).hasSize(1);
    assertThat(result.places().get(0).coursePlaceId()).isEqualTo(20);
    verify(courses).removePlace("member-1", 1, 10);
  }

  @Test
  @DisplayName("코스 영구 삭제를 정상적으로 위임한다")
  void deletesCourseSuccessfully() {
    // given
    String memberId = "member-1";
    int courseId = 1;

    // when
    facade.deleteCourse(memberId, courseId);

    // then
    verify(courses).deleteCourse(memberId, courseId);
  }

  @Test
  @DisplayName("코스 복사를 정상적으로 위임한다")
  void copiesCourseSuccessfully() {
    // given
    Course copiedCourse = mock(Course.class);
    when(copiedCourse.getCourseId()).thenReturn(2);
    when(copiedCourse.getTitle()).thenReturn(null);
    when(copiedCourse.getStatus()).thenReturn(CourseStatus.DRAFT);
    when(copiedCourse.getVersion()).thenReturn(1L);
    when(copiedCourse.getCreatedAt()).thenReturn(LocalDateTime.of(2026, 11, 19, 12, 0));
    when(copiedCourse.getCoursePlaces()).thenReturn(List.of());

    when(courses.copyCourse("member-1", 1)).thenReturn(copiedCourse);

    // when
    CopyCourseResult result = facade.copyCourse("member-1", 1);

    // then
    assertThat(result.courseId()).isEqualTo(2);
    assertThat(result.originalCourseId()).isEqualTo(1);
    assertThat(result.title()).isNull();
    assertThat(result.status()).isEqualTo(CourseStatus.DRAFT);
    assertThat(result.version()).isEqualTo(1L);
    assertThat(result.places()).isEmpty();
    verify(courses).copyCourse("member-1", 1);
  }

  private CoursePlace addPlace(
      Course course, int placeId, Integer targetOrder, Integer stayMinute) {
    int maxOrder =
        course.getCoursePlaces().stream().mapToInt(CoursePlace::getOrder).max().orElse(0);
    int assignedOrder = targetOrder == null ? maxOrder + 1 : Math.max(1, targetOrder);
    CoursePlace cp = CoursePlace.create(course, placeId, assignedOrder, stayMinute);
    course.getCoursePlaces().add(cp);
    return cp;
  }

  @Test
  @DisplayName("코스 좋아요 등록을 CourseCommandService에 정상적으로 위임한다")
  void likesCourseSuccessfully() {
    // given
    CourseLikeResult expected = new CourseLikeResult(1, true, 3L);
    when(courses.likeCourse(1, "member-1")).thenReturn(expected);

    // when
    CourseLikeResult result = facade.likeCourse(1, "member-1");

    // then
    assertThat(result).isEqualTo(expected);
    verify(courses).likeCourse(1, "member-1");
  }

  @Test
  @DisplayName("코스 스크랩 등록을 CourseCommandService에 정상적으로 위임한다")
  void scrapsCourseSuccessfully() {
    // given
    CourseScrapResult expected = new CourseScrapResult(1, true, 5L);
    when(courses.scrapCourse(1, "member-1")).thenReturn(expected);

    // when
    CourseScrapResult result = facade.scrapCourse(1, "member-1");

    // then
    assertThat(result).isEqualTo(expected);
    verify(courses).scrapCourse(1, "member-1");
  }

  @Test
  @DisplayName("코스 스크랩 취소를 CourseCommandService에 정상적으로 위임한다")
  void cancelsCourseScrapSuccessfully() {
    // given
    CourseScrapResult expected = new CourseScrapResult(1, false, 4L);
    when(courses.cancelCourseScrap(1, "member-1")).thenReturn(expected);

    // when
    CourseScrapResult result = facade.cancelCourseScrap(1, "member-1");

    // then
    assertThat(result).isEqualTo(expected);
    verify(courses).cancelCourseScrap(1, "member-1");
  }

  @Test
  @DisplayName("회원의 스크랩 코스 목록을 정상적으로 조회하고 카드 모델 페이지로 조합한다")
  void findsScrappedCoursesSuccessfully() {
    // given
    Course course =
        Course.createDraft(
            "member-2",
            "스크랩한 코스",
            CourseTransport.CAR,
            LocalDateTime.of(2026, 11, 24, 10, 0),
            LocalDateTime.of(2026, 11, 24, 18, 0),
            List.of(),
            LocalDateTime.of(2026, 11, 24, 9, 0));
    ReflectionTestUtils.setField(course, "courseId", 1);
    ReflectionTestUtils.setField(course, "status", CourseStatus.ACTIVE);
    ReflectionTestUtils.setField(course, "visibility", CourseVisibility.PUBLIC);
    addPlace(course, 20, 2, 40);
    addPlace(course, 10, 1, 30);

    when(courseQueryService.findScrappedCourses("member-1", 0, 20, CourseScrapSort.LATEST))
        .thenReturn(new PageImpl<>(List.of(course), PageRequest.of(0, 20), 1));
    when(placeCourseQueryService.findPlacesByIds(List.of(20, 10)))
        .thenReturn(
            Map.of(
                10,
                new CoursePlaceItem(
                    10,
                    "장소 1",
                    "CAFE",
                    "주소 1",
                    BigDecimal.valueOf(37.1),
                    BigDecimal.valueOf(127.1),
                    "http://image-1.jpg"),
                20,
                new CoursePlaceItem(
                    20,
                    "장소 2",
                    "RESTAURANT",
                    "주소 2",
                    BigDecimal.valueOf(37.2),
                    BigDecimal.valueOf(127.2),
                    "http://image-2.jpg")));
    when(courseReactionQueryService.countLikes(List.of(1)))
        .thenReturn(List.<Object[]>of(new Object[] {1, 7L}));
    when(regions.getRegionSummary(List.of()))
        .thenReturn(new RegionSummaryResult("11", "서울특별시", "110", "종로구"));

    // when
    PageResult<MyCourseCardResult> result =
        facade.findScrappedCourses("member-1", 0, 20, CourseScrapSort.LATEST);

    // then
    assertThat(result.totalElements()).isEqualTo(1L);
    assertThat(result.content()).hasSize(1);
    MyCourseCardResult card = result.content().getFirst();
    assertThat(card.courseId()).isEqualTo(1);
    assertThat(card.title()).isEqualTo("스크랩한 코스");
    assertThat(card.status()).isEqualTo(CourseStatus.ACTIVE);
    assertThat(card.places())
        .containsExactly(
            new CourseCardPlaceResult(1, 10, "장소 1", "CAFE", "http://image-1.jpg"),
            new CourseCardPlaceResult(2, 20, "장소 2", "RESTAURANT", "http://image-2.jpg"));
    assertThat(card.placeCount()).isEqualTo(2);
    assertThat(card.likeCount()).isEqualTo(7L);
    assertThat(card.sidoName()).isEqualTo("서울특별시");
    assertThat(card.sigunguName()).isEqualTo("종로구");
  }

  @Test
  @DisplayName("회원의 코스 목록을 정상적으로 조회하고 카드 모델 페이지로 조합한다")
  void findsMyCoursesSuccessfully() {
    // given
    Course course =
        Course.createDraft(
            "member-1",
            "내 코스",
            CourseTransport.CAR,
            LocalDateTime.of(2026, 11, 24, 10, 0),
            LocalDateTime.of(2026, 11, 24, 18, 0),
            List.of(),
            LocalDateTime.of(2026, 11, 24, 9, 0));
    ReflectionTestUtils.setField(course, "courseId", 1);
    ReflectionTestUtils.setField(course, "status", CourseStatus.ACTIVE);
    ReflectionTestUtils.setField(course, "visibility", CourseVisibility.PUBLIC);
    addPlace(course, 20, 2, 40);
    addPlace(course, 10, 1, 30);

    when(courseQueryService.findMyCourses(eq("member-1"), any(PageRequest.class)))
        .thenReturn(new PageImpl<>(List.of(course), PageRequest.of(0, 20), 1));
    when(placeCourseQueryService.findPlacesByIds(List.of(20, 10)))
        .thenReturn(
            Map.of(
                10,
                new CoursePlaceItem(
                    10,
                    "장소 1",
                    "CAFE",
                    "주소 1",
                    BigDecimal.valueOf(37.1),
                    BigDecimal.valueOf(127.1),
                    "http://image-1.jpg"),
                20,
                new CoursePlaceItem(
                    20,
                    "장소 2",
                    "RESTAURANT",
                    "주소 2",
                    BigDecimal.valueOf(37.2),
                    BigDecimal.valueOf(127.2),
                    "   ")));
    when(courseReactionQueryService.countLikes(List.of(1)))
        .thenReturn(List.<Object[]>of(new Object[] {1, 7L}));
    when(regions.getRegionSummary(List.of()))
        .thenReturn(new RegionSummaryResult("11", "서울특별시", "110", "종로구"));

    // when
    PageResult<MyCourseCardResult> result =
        facade.findMyCourses("member-1", 0, 20, MyCourseSort.LATEST);

    // then
    assertThat(result.totalElements()).isEqualTo(1L);
    assertThat(result.content()).hasSize(1);
    MyCourseCardResult card = result.content().get(0);
    assertThat(card.courseId()).isEqualTo(1);
    assertThat(card.title()).isEqualTo("내 코스");
    assertThat(card.status()).isEqualTo(CourseStatus.ACTIVE);
    assertThat(card.places())
        .containsExactly(
            new CourseCardPlaceResult(1, 10, "장소 1", "CAFE", "http://image-1.jpg"),
            new CourseCardPlaceResult(2, 20, "장소 2", "RESTAURANT", null));
    assertThat(card.placeCount()).isEqualTo(2);
    assertThat(card.likeCount()).isEqualTo(7L);
    assertThat(card.sidoName()).isEqualTo("서울특별시");
    assertThat(card.sigunguName()).isEqualTo("종로구");
  }

  @Test
  @DisplayName("코스 공개 범위 수정을 CourseCommandService에 정상적으로 위임한다")
  void updatesCourseVisibilitySuccessfully() {
    // given
    LocalDateTime now = LocalDateTime.now();
    UpdateCourseVisibilityResult expected =
        new UpdateCourseVisibilityResult(1, CourseVisibility.PUBLIC, now);
    when(courses.updateCourseVisibility("member-1", 1, CourseVisibility.PUBLIC))
        .thenReturn(expected);

    // when
    UpdateCourseVisibilityResult result =
        facade.updateCourseVisibility("member-1", 1, CourseVisibility.PUBLIC);

    // then
    assertThat(result).isEqualTo(expected);
    verify(courses).updateCourseVisibility("member-1", 1, CourseVisibility.PUBLIC);
  }

  @Test
  @DisplayName("코스 생성 조건 수정을 수행하고 요약 지역 정보와 장소 목록을 조립하여 반환한다")
  void updatesCourseConditionsSuccessfully() {
    // given
    LocalDateTime startAt = LocalDateTime.of(2026, 12, 1, 10, 0);
    LocalDateTime endAt = LocalDateTime.of(2026, 12, 1, 14, 0);
    LocalDateTime updatedAt = LocalDateTime.of(2026, 11, 24, 18, 0);

    Course course =
        Course.createDraft(
            "member-1",
            "임시 코스",
            CourseTransport.CAR,
            startAt,
            endAt,
            List.of(),
            LocalDateTime.now());
    ReflectionTestUtils.setField(course, "courseId", 1);
    ReflectionTestUtils.setField(course, "updatedAt", updatedAt);

    UpdateCourseConditionsCommand command =
        new UpdateCourseConditionsCommand(1, "11", startAt, endAt, 240, CourseTransport.CAR);

    when(courses.updateCourseConditions("member-1", command)).thenReturn(course);
    when(regions.getRegionSummary(any()))
        .thenReturn(new RegionSummaryResult("11", "서울특별시", "110", "종로구"));
    when(courseReactionQueryService.countScraps(1)).thenReturn(2L);

    // when
    UpdateCourseConditionsResult result = facade.updateCourseConditions("member-1", command);

    // then
    assertThat(result.courseId()).isEqualTo(1);
    assertThat(result.conditions().region().sidoCode()).isEqualTo("11");
    assertThat(result.conditions().region().sidoName()).isEqualTo("서울특별시");
    assertThat(result.conditions().region().sigunguCode()).isEqualTo("110");
    assertThat(result.conditions().region().sigunguName()).isEqualTo("종로구");
    assertThat(result.conditions().startAt()).isEqualTo(startAt);
    assertThat(result.conditions().endAt()).isEqualTo(endAt);
    assertThat(result.conditions().durationMinutes()).isEqualTo(240);
    assertThat(result.conditions().transport()).isEqualTo(CourseTransport.CAR);
    assertThat(result.scrapCount()).isEqualTo(2L);
    assertThat(result.updatedAt()).isEqualTo(updatedAt);
  }

  @Test
  @DisplayName("코스 이동수단 변경을 CourseCommandService에 정상적으로 위임한다")
  void updatesCourseTransportSuccessfully() {
    // given
    UpdateCourseTransportResult expected =
        new UpdateCourseTransportResult(1, CourseTransport.WALKING);
    when(courses.updateCourseTransport("member-1", 1, CourseTransport.WALKING))
        .thenReturn(expected);

    // when
    UpdateCourseTransportResult result =
        facade.updateCourseTransport("member-1", 1, CourseTransport.WALKING);

    // then
    assertThat(result).isEqualTo(expected);
    verify(courses).updateCourseTransport("member-1", 1, CourseTransport.WALKING);
  }

  @Test
  @DisplayName("임시저장 코스 목록 조회 시 장소 순서, 썸네일, 지역 요약을 조합하여 반환한다")
  void findsDraftCoursesSuccessfully() {
    // given
    LocalDateTime createdAt = LocalDateTime.of(2026, 12, 1, 9, 0);
    LocalDateTime updatedAt = LocalDateTime.of(2026, 12, 1, 9, 30);
    Course draft = Course.createDraft("member-1", null, null, null, null, List.of(), createdAt);
    ReflectionTestUtils.setField(draft, "courseId", 10);
    ReflectionTestUtils.setField(draft, "updatedAt", updatedAt);
    CoursePlace secondPlace = CoursePlace.create(draft, 20, 2, null);
    ReflectionTestUtils.setField(secondPlace, "coursePlaceId", 202);
    CoursePlace firstPlace = CoursePlace.create(draft, 10, 1, 30);
    ReflectionTestUtils.setField(firstPlace, "coursePlaceId", 201);
    draft.getCoursePlaces().add(secondPlace);
    draft.getCoursePlaces().add(firstPlace);
    draft.getRegions().add(RegionCourse.create(draft, 100));

    PageRequest pageable = PageRequest.of(0, 20);
    when(courseQueryService.findDraftCourses("member-1", 0, 20, MyCourseSort.LATEST))
        .thenReturn(new PageImpl<>(List.of(draft), pageable, 1));
    when(placeCourseQueryService.findPlacesByIds(List.of(20, 10)))
        .thenReturn(
            Map.of(
                10,
                new CoursePlaceItem(
                    10,
                    "첫 번째 장소",
                    "CAFE_DESSERT",
                    "서울특별시 종로구 1",
                    new BigDecimal("37.58"),
                    new BigDecimal("126.98"),
                    "https://example.com/first.jpg"),
                20,
                new CoursePlaceItem(
                    20,
                    "두 번째 장소",
                    "RESTAURANT",
                    "서울특별시 종로구 2",
                    new BigDecimal("37.59"),
                    new BigDecimal("126.99"),
                    "https://example.com/second.jpg")));
    when(regions.getRegionSummary(List.of(100)))
        .thenReturn(new RegionSummaryResult("11", "서울특별시", "110", "종로구"));

    // when
    PageResult<DraftCourseCardResult> result =
        facade.findDraftCourses("member-1", 0, 20, MyCourseSort.LATEST);

    // then
    assertThat(result.totalElements()).isEqualTo(1L);
    assertThat(result.content()).hasSize(1);
    DraftCourseCardResult card = result.content().getFirst();
    assertThat(card.courseId()).isEqualTo(10);
    assertThat(card.status()).isEqualTo(CourseStatus.DRAFT);
    assertThat(card.version()).isEqualTo(1L);
    assertThat(card.transport()).isNull();
    assertThat(card.startAt()).isNull();
    assertThat(card.endAt()).isNull();
    assertThat(card.region()).isEqualTo(new RegionSummaryResult("11", "서울특별시", "110", "종로구"));
    assertThat(card.placeCount()).isEqualTo(2);
    assertThat(card.places())
        .extracting("coursePlaceId", "order", "stayMinutes")
        .containsExactly(tuple(201, 1, 30), tuple(202, 2, null));
    assertThat(card.createdAt()).isEqualTo(createdAt);
    assertThat(card.updatedAt()).isEqualTo(updatedAt);
  }

  @Test
  @DisplayName("임시저장 코스가 없으면 장소 및 지역 조회를 호출하지 않고 빈 페이지를 반환한다")
  void returnsEmptyDraftCoursesWithoutExtraQueries() {
    // given
    PageRequest pageable = PageRequest.of(0, 20);
    when(courseQueryService.findDraftCourses("member-1", 0, 20, MyCourseSort.LATEST))
        .thenReturn(new PageImpl<>(List.of(), pageable, 0));

    // when
    PageResult<DraftCourseCardResult> result =
        facade.findDraftCourses("member-1", 0, 20, MyCourseSort.LATEST);

    // then
    assertThat(result.content()).isEmpty();
    assertThat(result.totalElements()).isZero();
    verifyNoInteractions(placeCourseQueryService, regions, courseReactionQueryService);
  }

  @Test
  @DisplayName("임시저장 요청의 새 방문 장소가 모두 활성 장소이면 저장 서비스에 위임한다")
  void savesDraftAfterVerifyingNewActivePlaces() {
    // given
    SaveCourseDraftCommand command =
        new SaveCourseDraftCommand(
            101,
            true,
            List.of(
                new SaveCourseDraftPlaceCommand(12, 501, 1, true, 45),
                new SaveCourseDraftPlaceCommand(34, null, 2, false, null)),
            true,
            CourseTransport.WALKING,
            null);
    CoursePlaceItem placeItem =
        new CoursePlaceItem(
            34,
            "성수 카페",
            "CAFE_DESSERT",
            "서울 성동구",
            new BigDecimal("37.54"),
            new BigDecimal("127.05"),
            null);
    SaveCourseDraftResult expected =
        new SaveCourseDraftResult(
            101,
            false,
            CourseStatus.DRAFT,
            2L,
            CourseTransport.WALKING,
            List.of(
                new SaveCourseDraftPlaceResult(12, 501, 1, 45),
                new SaveCourseDraftPlaceResult(34, 502, 2, 30)),
            LocalDateTime.of(2026, 11, 15, 10, 5));
    when(placeCourseQueryService.findPlacesByIds(List.of(34))).thenReturn(Map.of(34, placeItem));
    when(courses.saveDraft("member-1", command)).thenReturn(expected);

    // when
    SaveCourseDraftResult result = facade.saveDraft("member-1", command);

    // then
    assertThat(result).isEqualTo(expected);
    verify(placeCourseQueryService).findPlacesByIds(List.of(34));
    verify(courses).saveDraft("member-1", command);
  }

  @Test
  @DisplayName("임시저장 요청에 존재하지 않거나 비활성화된 새 장소가 포함되면 PLACE_NOT_FOUND 예외를 던진다")
  void throwsPlaceNotFoundWhenNewDraftPlaceDoesNotExist() {
    // given
    SaveCourseDraftCommand command =
        new SaveCourseDraftCommand(
            null,
            true,
            List.of(new SaveCourseDraftPlaceCommand(999, null, 1, false, null)),
            false,
            null,
            null);
    when(placeCourseQueryService.findPlacesByIds(List.of(999))).thenReturn(Map.of());

    // when
    CourseException exception =
        assertThrows(CourseException.class, () -> facade.saveDraft("member-1", command));

    // then
    assertThat(exception.getErrorCode()).isEqualTo(CourseErrorCode.PLACE_NOT_FOUND);
    verifyNoInteractions(courses);
  }

  @Test
  @DisplayName("공개 확정 코스에 예상시간이 저장되어 있으면 비회원도 저장된 예상시간을 조회할 수 있다")
  void returnsStoredEstimatedTimeForPublicActiveCourse() {
    // given
    Course course = mock(Course.class);
    CoursePlace place1 = mock(CoursePlace.class);
    CoursePlace place2 = mock(CoursePlace.class);
    LocalDateTime calculatedAt = LocalDateTime.now().minusHours(1);
    LocalDateTime expiresAt = LocalDateTime.now().plusHours(23);

    when(course.getStatus()).thenReturn(CourseStatus.ACTIVE);
    when(course.getVisibility()).thenReturn(CourseVisibility.PUBLIC);
    when(place1.getStayMinute()).thenReturn(60);
    when(place2.getStayMinute()).thenReturn(45);
    when(course.getCoursePlaces()).thenReturn(List.of(place1, place2));
    when(course.getTotalTravelMinutes()).thenReturn(25);
    when(course.getEstimatedTotalMinutes()).thenReturn(130);
    when(course.getTimeEstimateVersion()).thenReturn(3L);
    when(course.getTimeCalculatedAt()).thenReturn(calculatedAt);
    when(course.getTimeExpiresAt()).thenReturn(expiresAt);
    when(courseQueryService.getCourse(1)).thenReturn(course);

    // when
    CourseEstimatedTimeResult result = facade.getCourseEstimatedTime(1, null);

    // then
    assertThat(result.totalStayMinutes()).isEqualTo(105);
    assertThat(result.totalTravelMinutes()).isEqualTo(25);
    assertThat(result.estimatedTotalMinutes()).isEqualTo(130);
    assertThat(result.basedOnVersion()).isEqualTo(3L);
    assertThat(result.calculatedAt()).isEqualTo(calculatedAt);
    assertThat(result.expiresAt()).isEqualTo(expiresAt);
  }

  @Test
  @DisplayName("예상시간 유효기간이 만료되어도 기존 저장 값과 만료 시각을 참고용으로 반환한다")
  void returnsStoredEstimatedTimeWithExpiresAtWhenExpired() {
    // given
    Course course = mock(Course.class);
    CoursePlace place = mock(CoursePlace.class);
    LocalDateTime calculatedAt = LocalDateTime.now().minusHours(30);
    LocalDateTime expiresAt = LocalDateTime.now().minusHours(6);

    when(course.getStatus()).thenReturn(CourseStatus.ACTIVE);
    when(course.getVisibility()).thenReturn(CourseVisibility.PUBLIC);
    when(place.getStayMinute()).thenReturn(60);
    when(course.getCoursePlaces()).thenReturn(List.of(place));
    when(course.getTotalTravelMinutes()).thenReturn(20);
    when(course.getEstimatedTotalMinutes()).thenReturn(80);
    when(course.getTimeEstimateVersion()).thenReturn(2L);
    when(course.getTimeCalculatedAt()).thenReturn(calculatedAt);
    when(course.getTimeExpiresAt()).thenReturn(expiresAt);
    when(courseQueryService.getCourse(2)).thenReturn(course);

    // when
    CourseEstimatedTimeResult result = facade.getCourseEstimatedTime(2, null);

    // then
    assertThat(result.totalStayMinutes()).isEqualTo(60);
    assertThat(result.totalTravelMinutes()).isEqualTo(20);
    assertThat(result.estimatedTotalMinutes()).isEqualTo(80);
    assertThat(result.basedOnVersion()).isEqualTo(2L);
    assertThat(result.calculatedAt()).isEqualTo(calculatedAt);
    assertThat(result.expiresAt()).isEqualTo(expiresAt);
  }

  @Test
  @DisplayName("이동시간이 저장되지 않았으면 totalTravelMinutes와 estimatedTotalMinutes는 null을 반환한다")
  void returnsNullTravelAndTotalWhenTravelMinutesMissing() {
    // given
    Course course = mock(Course.class);
    CoursePlace place1 = mock(CoursePlace.class);
    CoursePlace place2 = mock(CoursePlace.class);

    when(course.getMemberId()).thenReturn("author-1");
    when(place1.getStayMinute()).thenReturn(30);
    when(place2.getStayMinute()).thenReturn(60);
    when(course.getCoursePlaces()).thenReturn(List.of(place1, place2));
    when(course.getTotalTravelMinutes()).thenReturn(null);
    when(course.getTimeEstimateVersion()).thenReturn(null);
    when(course.getVersion()).thenReturn(4L);
    when(course.getTimeCalculatedAt()).thenReturn(null);
    when(course.getTimeExpiresAt()).thenReturn(null);
    when(courseQueryService.getCourse(3)).thenReturn(course);

    // when
    CourseEstimatedTimeResult result = facade.getCourseEstimatedTime(3, "author-1");

    // then
    assertThat(result.totalStayMinutes()).isEqualTo(90);
    assertThat(result.totalTravelMinutes()).isNull();
    assertThat(result.estimatedTotalMinutes()).isNull();
    assertThat(result.basedOnVersion()).isEqualTo(4L);
    assertThat(result.calculatedAt()).isNull();
    assertThat(result.expiresAt()).isNull();
  }

  @Test
  @DisplayName("방문 장소 중 체류시간이 미입력된 항목이 있으면 totalStayMinutes와 총시간은 null을 반환한다")
  void returnsNullStayAndTotalWhenAnyPlaceStayMinuteIsNull() {
    // given
    Course course = mock(Course.class);
    CoursePlace place1 = mock(CoursePlace.class);
    CoursePlace place2 = mock(CoursePlace.class);
    LocalDateTime calculatedAt = LocalDateTime.now().minusMinutes(10);
    LocalDateTime expiresAt = LocalDateTime.now().plusHours(23);

    when(course.getMemberId()).thenReturn("author-1");
    when(place1.getStayMinute()).thenReturn(30);
    when(place2.getStayMinute()).thenReturn(null);
    when(course.getCoursePlaces()).thenReturn(List.of(place1, place2));
    when(course.getTotalTravelMinutes()).thenReturn(15);
    when(course.getTimeEstimateVersion()).thenReturn(1L);
    when(course.getTimeCalculatedAt()).thenReturn(calculatedAt);
    when(course.getTimeExpiresAt()).thenReturn(expiresAt);
    when(courseQueryService.getCourse(4)).thenReturn(course);

    // when
    CourseEstimatedTimeResult result = facade.getCourseEstimatedTime(4, "author-1");

    // then
    assertThat(result.totalStayMinutes()).isNull();
    assertThat(result.totalTravelMinutes()).isEqualTo(15);
    assertThat(result.estimatedTotalMinutes()).isNull();
    assertThat(result.basedOnVersion()).isEqualTo(1L);
    assertThat(result.calculatedAt()).isEqualTo(calculatedAt);
    assertThat(result.expiresAt()).isEqualTo(expiresAt);
  }

  @Test
  @DisplayName("비공개 또는 임시저장 코스의 예상시간은 작성자가 아니면 COURSE_NOT_FOUND 예외를 던진다")
  void rejectsNonWriterAccessToPrivateOrDraftCourseEstimatedTime() {
    // given
    Course privateCourse = mock(Course.class);
    when(privateCourse.getStatus()).thenReturn(CourseStatus.ACTIVE);
    when(privateCourse.getVisibility()).thenReturn(CourseVisibility.PRIVATE);
    when(privateCourse.getMemberId()).thenReturn("author-1");
    when(courseQueryService.getCourse(5)).thenReturn(privateCourse);

    // when
    CourseException exception =
        assertThrows(CourseException.class, () -> facade.getCourseEstimatedTime(5, "other-member"));

    // then
    assertThat(exception.getErrorCode()).isEqualTo(CourseErrorCode.NOT_FOUND);
  }

  @Test
  @DisplayName("코스 최종 확정 시 사전 검증, 장소 조회, 소개 생성, 확정 저장을 순서대로 조정한다")
  void confirmsCourseOrchestratingPreparationGenerationAndCompletion() {
    // given
    ConfirmCourseCommand command =
        new ConfirmCourseCommand(
            101, List.of(501, 502), CourseTransport.WALKING, CourseVisibility.PUBLIC);
    CourseConfirmPreparation preparation =
        new CourseConfirmPreparation(
            101,
            CourseTransport.WALKING,
            List.of(
                new CourseConfirmPreparation.VisitSnapshot(501, 10, 1, 60),
                new CourseConfirmPreparation.VisitSnapshot(502, 20, 2, 90)),
            List.of("로맨틱", "감성적"),
            UUID.randomUUID(),
            1L);
    CoursePlaceItem firstPlace =
        new CoursePlaceItem(10, "성수 카페", "CAFE", "서울 성동구", BigDecimal.ONE, BigDecimal.TEN, null);
    CoursePlaceItem secondPlace =
        new CoursePlaceItem(20, "서울숲", "PARK", "서울 성동구", BigDecimal.ONE, BigDecimal.TEN, null);
    CourseSummaryGenerationResult generated =
        new CourseSummaryGenerationResult(
            "성수 카페 외 1곳 코스", List.of("감성적"), "성수 카페 -> 서울숲 코스입니다.", List.of("예약 확인"));
    LocalDateTime confirmedAt = LocalDateTime.of(2026, 11, 15, 10, 30);
    ConfirmCourseResult expected =
        new ConfirmCourseResult(
            101,
            "성수 카페 외 1곳 코스",
            List.of("감성적"),
            "성수 카페 -> 서울숲 코스입니다.",
            CourseStatus.ACTIVE,
            CourseVisibility.PUBLIC,
            confirmedAt,
            List.of("예약 확인"));

    when(courses.prepareConfirmation("member-1", command)).thenReturn(preparation);
    when(placeCourseQueryService.findPlacesByIds(List.of(10, 20)))
        .thenReturn(Map.of(10, firstPlace, 20, secondPlace));
    when(placeCourseQueryService.findRegionIdsByPlaceId(10)).thenReturn(List.of(100));
    CourseSummaryGenerationInput expectedInput =
        new CourseSummaryGenerationInput(
            101,
            CourseTransport.WALKING.name(),
            List.of(
                new CourseSummaryVisitInput(
                    501, 10, "성수 카페", "CAFE", "서울 성동구", 1, 60, List.of(), List.of()),
                new CourseSummaryVisitInput(
                    502, 20, "서울숲", "PARK", "서울 성동구", 2, 90, List.of(), List.of())),
            List.of("로맨틱", "감성적"));
    when(courseSummaryGenerationService.generate(expectedInput)).thenReturn(generated);
    when(courses.completeConfirmation("member-1", command, preparation, generated, List.of(100)))
        .thenReturn(expected);

    // when
    ConfirmCourseResult result = facade.confirmCourse("member-1", command);

    // then
    assertThat(result).isEqualTo(expected);
    verify(courses).prepareConfirmation("member-1", command);
    verify(placeCourseQueryService).findPlacesByIds(List.of(10, 20));
    verify(placeCourseQueryService).findRegionIdsByPlaceId(10);
    verify(courseSummaryGenerationService).generate(expectedInput);
    verify(courses).completeConfirmation("member-1", command, preparation, generated, List.of(100));
  }

  @Test
  @DisplayName("코스 소개 생성 중 런타임 오류가 발생하면 AI_GENERATION_FAILED를 던지고 확정 저장을 호출하지 않는다")
  void wrapsGeneratorFailureIntoAiGenerationFailedAndSkipsCompletion() {
    // given
    ConfirmCourseCommand command =
        new ConfirmCourseCommand(
            101, List.of(501, 502), CourseTransport.WALKING, CourseVisibility.PUBLIC);
    CourseConfirmPreparation preparation =
        new CourseConfirmPreparation(
            101,
            CourseTransport.WALKING,
            List.of(
                new CourseConfirmPreparation.VisitSnapshot(501, 10, 1, 60),
                new CourseConfirmPreparation.VisitSnapshot(502, 20, 2, null)),
            List.of("로맨틱"),
            UUID.randomUUID(),
            1L);
    CoursePlaceItem firstPlace =
        new CoursePlaceItem(10, "성수 카페", "CAFE", "서울 성동구", BigDecimal.ONE, BigDecimal.TEN, null);
    CoursePlaceItem secondPlace =
        new CoursePlaceItem(20, "서울숲", "PARK", "서울 성동구", BigDecimal.ONE, BigDecimal.TEN, null);
    when(courses.prepareConfirmation("member-1", command)).thenReturn(preparation);
    when(placeCourseQueryService.findPlacesByIds(List.of(10, 20)))
        .thenReturn(Map.of(10, firstPlace, 20, secondPlace));
    when(courseSummaryGenerationService.generate(any(CourseSummaryGenerationInput.class)))
        .thenThrow(new IllegalStateException("provider timeout"));

    // when
    CourseException exception =
        assertThrows(CourseException.class, () -> facade.confirmCourse("member-1", command));

    // then
    assertThat(exception.getErrorCode()).isEqualTo(CourseErrorCode.AI_GENERATION_FAILED);
    verify(courses, never()).completeConfirmation(any(), any(), any(), any(), any());
    verify(courses).releaseConfirmation(101, preparation.requestId());
  }

  @Test
  @DisplayName("코스 최종 확정 시 비활성화되거나 삭제된 장소가 포함되어 있으면 PLACE_NOT_FOUND를 던지고 생성기를 호출하지 않는다")
  void rejectsConfirmWhenAnyVisitedPlaceIsInactiveOrDeleted() {
    // given
    ConfirmCourseCommand command =
        new ConfirmCourseCommand(
            101, List.of(501, 502), CourseTransport.WALKING, CourseVisibility.PUBLIC);
    CourseConfirmPreparation preparation =
        new CourseConfirmPreparation(
            101,
            CourseTransport.WALKING,
            List.of(
                new CourseConfirmPreparation.VisitSnapshot(501, 10, 1, 60),
                new CourseConfirmPreparation.VisitSnapshot(502, 20, 2, 90)),
            List.of("로맨틱"),
            UUID.randomUUID(),
            1L);
    CoursePlaceItem activePlace =
        new CoursePlaceItem(10, "성수 카페", "CAFE", "서울 성동구", BigDecimal.ONE, BigDecimal.TEN, null);
    when(courses.prepareConfirmation("member-1", command)).thenReturn(preparation);
    when(placeCourseQueryService.findPlacesByIds(List.of(10, 20)))
        .thenReturn(Map.of(10, activePlace));

    // when
    CourseException exception =
        assertThrows(CourseException.class, () -> facade.confirmCourse("member-1", command));

    // then
    assertThat(exception.getErrorCode()).isEqualTo(CourseErrorCode.PLACE_NOT_FOUND);
    verifyNoInteractions(courseSummaryGenerationService);
    verify(courses, never()).completeConfirmation(any(), any(), any(), any(), any());
    verify(courses).releaseConfirmation(101, preparation.requestId());
  }
}
