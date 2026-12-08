package com.todayit.course.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.todayit.common.exception.GlobalExceptionHandler;
import com.todayit.common.pagination.PageResult;
import com.todayit.course.entity.CourseStatus;
import com.todayit.course.entity.CourseTransport;
import com.todayit.course.entity.CourseVisibility;
import com.todayit.course.exception.CourseErrorCode;
import com.todayit.course.exception.CourseException;
import com.todayit.course.service.CourseFacade;
import com.todayit.course.service.command.AddCoursePlaceCommand;
import com.todayit.course.service.command.ConfirmCourseCommand;
import com.todayit.course.service.command.CourseSearchCommand;
import com.todayit.course.service.command.CreateCourseCommand;
import com.todayit.course.service.command.SaveCourseDraftCommand;
import com.todayit.course.service.command.SaveCourseDraftPlaceCommand;
import com.todayit.course.service.command.SaveCourseDraftTimeEstimateCommand;
import com.todayit.course.service.command.UpdateCourseConditionsCommand;
import com.todayit.course.service.command.UpdateCoursePlaceOrdersCommand;
import com.todayit.course.service.model.AddCoursePlaceResult;
import com.todayit.course.service.model.ConfirmCourseResult;
import com.todayit.course.service.model.CopyCourseResult;
import com.todayit.course.service.model.CourseCardPlaceResult;
import com.todayit.course.service.model.CourseCardResult;
import com.todayit.course.service.model.CourseConditionsResult;
import com.todayit.course.service.model.CourseDetailResult;
import com.todayit.course.service.model.CourseDurationFilter;
import com.todayit.course.service.model.CourseEstimatedTimeResult;
import com.todayit.course.service.model.CourseLikeResult;
import com.todayit.course.service.model.CoursePlaceDetailResult;
import com.todayit.course.service.model.CourseScrapResult;
import com.todayit.course.service.model.CourseSort;
import com.todayit.course.service.model.CreateCourseResult;
import com.todayit.course.service.model.DraftCourseCardResult;
import com.todayit.course.service.model.MyCourseSort;
import com.todayit.course.service.model.RemoveCoursePlaceResult;
import com.todayit.course.service.model.SaveCourseDraftPlaceResult;
import com.todayit.course.service.model.SaveCourseDraftResult;
import com.todayit.course.service.model.UpdateCourseConditionsResult;
import com.todayit.course.service.model.UpdateCoursePlaceOrdersResult;
import com.todayit.course.service.model.UpdateCourseTransportResult;
import com.todayit.course.service.model.UpdateCourseVisibilityResult;
import com.todayit.region.service.model.RegionFilter;
import com.todayit.region.service.model.RegionSummaryResult;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

@ExtendWith(MockitoExtension.class)
class CourseControllerTest {
  @Mock private CourseFacade courseFacade;
  @Mock private com.todayit.course.service.CourseRecommendationFacade recommendations;
  private MockMvc mvc;

  @BeforeEach
  void setUp() {
    mvc =
        MockMvcBuilders.standaloneSetup(new CourseController(courseFacade, recommendations))
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();
  }

  @Test
  @DisplayName("인증된 회원으로 코스를 생성하고 DRAFT의 courseId를 반환한다")
  void createsDraftUsingAuthenticatedMember() throws Exception {
    // given
    LocalDateTime createdAt = LocalDateTime.of(2026, 11, 17, 12, 0);
    when(courseFacade.createCourse(eq("member-1"), any())).thenReturn(new CreateCourseResult(12));
    String request =
        """
        {
          "title": "  종로 데이트  ",
          "themes": [
            "감성적",
            "여유로움"
          ],
          "startAt": "2026-12-01T10:00:00",
          "endAt": "2026-12-01T18:00:00",
          "transport": "WALKING"
        }
        """;

    // when
    ResultActions result =
        mvc.perform(
            post("/api/v1/courses")
                .principal(new UsernamePasswordAuthenticationToken("member-1", null, List.of()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(request));

    // then
    result
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.success").value(true))
        .andExpect(jsonPath("$.data.courseId").value(12));

    CreateCourseCommand expected =
        new CreateCourseCommand(
            "종로 데이트",
            List.of("감성적", "여유로움"),
            LocalDateTime.of(2026, 12, 1, 10, 0),
            LocalDateTime.of(2026, 12, 1, 18, 0),
            CourseTransport.WALKING);
    verify(courseFacade).createCourse("member-1", expected);
  }

  @Test
  @DisplayName("코스명이 비어 있으면 400과 INVALID_COURSE_TITLE을 반환한다")
  void rejectsEmptyTitle() throws Exception {
    // given
    String request =
        """
        {
          "title": "   ",
          "themes": ["감성적"],
          "startAt": "2026-12-01T10:00:00",
          "endAt": "2026-12-01T18:00:00",
          "transport": "WALKING"
        }
        """;

    // when
    ResultActions result =
        mvc.perform(
            post("/api/v1/courses")
                .principal(new UsernamePasswordAuthenticationToken("member-1", null, List.of()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(request));

    // then
    result
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.success").value(false))
        .andExpect(jsonPath("$.code").value("INVALID_COURSE_TITLE"));
    verifyNoInteractions(courseFacade);
  }

  @Test
  @DisplayName("코스명이 100자를 초과하면 400과 INVALID_COURSE_TITLE을 반환한다")
  void rejectsTooLongTitle() throws Exception {
    // given
    String request =
        """
        {
          "title": "%s",
          "themes": ["감성적"],
          "startAt": "2026-12-01T10:00:00",
          "endAt": "2026-12-01T18:00:00",
          "transport": "WALKING"
        }
        """
            .formatted("a".repeat(101));

    // when
    ResultActions result =
        mvc.perform(
            post("/api/v1/courses")
                .principal(new UsernamePasswordAuthenticationToken("member-1", null, List.of()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(request));

    // then
    result
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.success").value(false))
        .andExpect(jsonPath("$.code").value("INVALID_COURSE_TITLE"));
    verifyNoInteractions(courseFacade);
  }

  @Test
  @DisplayName("콘셉트가 비어 있으면 400과 INVALID_COURSE_THEMES를 반환한다")
  void rejectsEmptyThemes() throws Exception {
    // given
    String request =
        """
        {
          "title": "코스명",
          "themes": [],
          "startAt": "2026-12-01T10:00:00",
          "endAt": "2026-12-01T18:00:00",
          "transport": "WALKING"
        }
        """;

    // when
    ResultActions result =
        mvc.perform(
            post("/api/v1/courses")
                .principal(new UsernamePasswordAuthenticationToken("member-1", null, List.of()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(request));

    // then
    result
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.success").value(false))
        .andExpect(jsonPath("$.code").value("INVALID_COURSE_THEMES"));
    verifyNoInteractions(courseFacade);
  }

  @Test
  @DisplayName("콘셉트가 2개를 초과하면 400과 INVALID_COURSE_THEMES를 반환한다")
  void rejectsTooManyThemes() throws Exception {
    // given
    String request =
        """
        {
          "title": "코스명",
          "themes": ["감성적", "여유로움", "자연친화적"],
          "startAt": "2026-12-01T10:00:00",
          "endAt": "2026-12-01T18:00:00",
          "transport": "WALKING"
        }
        """;

    // when
    ResultActions result =
        mvc.perform(
            post("/api/v1/courses")
                .principal(new UsernamePasswordAuthenticationToken("member-1", null, List.of()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(request));

    // then
    result
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.success").value(false))
        .andExpect(jsonPath("$.code").value("INVALID_COURSE_THEMES"));
    verifyNoInteractions(courseFacade);
  }

  @Test
  @DisplayName("콘셉트에 중복된 값이 있으면 400과 INVALID_COURSE_THEMES를 반환한다")
  void rejectsDuplicateThemes() throws Exception {
    // given
    String request =
        """
        {
          "title": "코스명",
          "themes": ["감성적", "감성적"],
          "startAt": "2026-12-01T10:00:00",
          "endAt": "2026-12-01T18:00:00",
          "transport": "WALKING"
        }
        """;

    // when
    ResultActions result =
        mvc.perform(
            post("/api/v1/courses")
                .principal(new UsernamePasswordAuthenticationToken("member-1", null, List.of()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(request));

    // then
    result
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.success").value(false))
        .andExpect(jsonPath("$.code").value("INVALID_COURSE_THEMES"));
    verifyNoInteractions(courseFacade);
  }

  @Test
  @DisplayName("시작 시각이 누락되면 400과 COURSE_START_AT_REQUIRED를 반환한다")
  void rejectsMissingStartAt() throws Exception {
    // given
    String request =
        """
        {
          "title": "코스명",
          "themes": ["감성적"],
          "endAt": "2026-12-01T18:00:00",
          "transport": "WALKING"
        }
        """;

    // when
    ResultActions result =
        mvc.perform(
            post("/api/v1/courses")
                .principal(new UsernamePasswordAuthenticationToken("member-1", null, List.of()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(request));

    // then
    result
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.success").value(false))
        .andExpect(jsonPath("$.code").value("COURSE_START_AT_REQUIRED"));
    verifyNoInteractions(courseFacade);
  }

  @Test
  @DisplayName("종료 시각이 시작 시각 이전이거나 같으면 400과 INVALID_COURSE_END_AT을 반환한다")
  void rejectsEndAtNotAfterStartAt() throws Exception {
    // given
    String request =
        """
        {
          "title": "코스명",
          "themes": ["감성적"],
          "startAt": "2026-12-01T10:00:00",
          "endAt": "2026-12-01T10:00:00",
          "transport": "WALKING"
        }
        """;

    // when
    ResultActions result =
        mvc.perform(
            post("/api/v1/courses")
                .principal(new UsernamePasswordAuthenticationToken("member-1", null, List.of()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(request));

    // then
    result
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.success").value(false))
        .andExpect(jsonPath("$.code").value("INVALID_COURSE_END_AT"));
    verifyNoInteractions(courseFacade);
  }

  @Test
  @DisplayName("종료 시각은 null이어도 허용된다")
  void allowsNullEndAt() throws Exception {
    // given
    when(courseFacade.createCourse(eq("member-1"), any())).thenReturn(new CreateCourseResult(1));
    String request =
        """
        {
          "title": "코스명",
          "themes": ["감성적"],
          "startAt": "2026-12-01T10:00:00",
          "transport": "WALKING"
        }
        """;

    // when
    ResultActions result =
        mvc.perform(
            post("/api/v1/courses")
                .principal(new UsernamePasswordAuthenticationToken("member-1", null, List.of()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(request));

    // then
    result.andExpect(status().isCreated()).andExpect(jsonPath("$.success").value(true));
  }

  @Test
  @DisplayName("이동수단이 누락되면 400과 COURSE_TRANSPORT_REQUIRED를 반환한다")
  void rejectsMissingTransport() throws Exception {
    // given
    String request =
        """
        {
          "title": "코스명",
          "themes": ["감성적"],
          "startAt": "2026-12-01T10:00:00"
        }
        """;

    // when
    ResultActions result =
        mvc.perform(
            post("/api/v1/courses")
                .principal(new UsernamePasswordAuthenticationToken("member-1", null, List.of()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(request));

    // then
    result
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.success").value(false))
        .andExpect(jsonPath("$.code").value("COURSE_TRANSPORT_REQUIRED"));
    verifyNoInteractions(courseFacade);
  }

  @Test
  @DisplayName("지원하지 않는 콘셉트는 400과 UNSUPPORTED_COURSE_THEME을 반환한다")
  void returnsBadRequestWhenUnsupportedTheme() throws Exception {
    // given
    when(courseFacade.createCourse(eq("member-1"), any()))
        .thenThrow(new CourseException(CourseErrorCode.UNSUPPORTED_THEME));
    String request =
        """
        {
          "title": "코스명",
          "themes": ["우주여행"],
          "startAt": "2026-12-01T10:00:00",
          "transport": "WALKING"
        }
        """;

    // when
    ResultActions result =
        mvc.perform(
            post("/api/v1/courses")
                .principal(new UsernamePasswordAuthenticationToken("member-1", null, List.of()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(request));

    // then
    result
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.success").value(false))
        .andExpect(jsonPath("$.code").value("UNSUPPORTED_COURSE_THEME"));
  }

  @Test
  @DisplayName("코스 상세 조회 시 작성자 본인이면 isWriter가 true이고 전체 정보가 반환된다")
  void getsCourseDetailAsWriter() throws Exception {
    // given
    LocalDateTime now = LocalDateTime.of(2026, 11, 17, 12, 0);
    CoursePlaceDetailResult place =
        new CoursePlaceDetailResult(
            1,
            10,
            "블루보틀 삼청",
            "CAFE_DESSERT",
            "서울특별시 종로구 북촌로 5길",
            new BigDecimal("37.58123400"),
            new BigDecimal("126.98123400"),
            "https://example.com/place.jpg",
            1,
            60);
    CourseDetailResult detail =
        new CourseDetailResult(
            1,
            "종로 데이트 코스",
            "종로 감성 카페 투어",
            "오잇러버",
            "https://example.com/profile.jpg",
            CourseTransport.WALKING,
            LocalDateTime.of(2026, 12, 1, 10, 0),
            LocalDateTime.of(2026, 12, 1, 18, 0),
            CourseStatus.DRAFT,
            CourseVisibility.PRIVATE,
            0,
            new RegionSummaryResult("11", "서울특별시", "110", "종로구"),
            List.of("감성적", "여유로움"),
            true,
            List.of(place),
            now,
            now,
            false,
            false,
            List.of("웨이팅이 있을 수 있습니다."));
    when(courseFacade.getCourseDetail(1, "member-1")).thenReturn(detail);

    // when
    ResultActions result =
        mvc.perform(
            get("/api/v1/courses/1")
                .principal(new UsernamePasswordAuthenticationToken("member-1", null, List.of())));

    // then
    result
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.success").value(true))
        .andExpect(jsonPath("$.data.courseId").value(1))
        .andExpect(jsonPath("$.data.title").value("종로 데이트 코스"))
        .andExpect(jsonPath("$.data.courseSummary").value("종로 감성 카페 투어"))
        .andExpect(jsonPath("$.data.authorDisplayName").value("오잇러버"))
        .andExpect(
            jsonPath("$.data.authorProfileImageUrl").value("https://example.com/profile.jpg"))
        .andExpect(jsonPath("$.data.transport").value("WALKING"))
        .andExpect(jsonPath("$.data.status").value("DRAFT"))
        .andExpect(jsonPath("$.data.visibility").value("PRIVATE"))
        .andExpect(jsonPath("$.data.isWriter").value(true))
        .andExpect(jsonPath("$.data.liked").value(false))
        .andExpect(jsonPath("$.data.scrapped").value(false))
        .andExpect(jsonPath("$.data.beforeVisit[0]").value("웨이팅이 있을 수 있습니다."))
        .andExpect(jsonPath("$.data.region.sidoCode").value("11"))
        .andExpect(jsonPath("$.data.region.sidoName").value("서울특별시"))
        .andExpect(jsonPath("$.data.region.sigunguCode").value("110"))
        .andExpect(jsonPath("$.data.region.sigunguName").value("종로구"))
        .andExpect(jsonPath("$.data.themes[0]").value("감성적"))
        .andExpect(jsonPath("$.data.themes[1]").value("여유로움"))
        .andExpect(jsonPath("$.data.places[0].coursePlaceId").value(1))
        .andExpect(jsonPath("$.data.places[0].placeId").value(10))
        .andExpect(jsonPath("$.data.places[0].name").value("블루보틀 삼청"))
        .andExpect(jsonPath("$.data.places[0].category").value("CAFE_DESSERT"))
        .andExpect(jsonPath("$.data.places[0].order").value(1))
        .andExpect(jsonPath("$.data.places[0].stayMinutes").value(60));
  }

  @Test
  @DisplayName("비회원 코스 상세 조회 시 authentication이 null이어도 정상 조회된다")
  void getsCourseDetailAsAnonymous() throws Exception {
    // given
    LocalDateTime now = LocalDateTime.of(2026, 11, 17, 12, 0);
    CourseDetailResult detail =
        new CourseDetailResult(
            1,
            "종로 공개 코스",
            null,
            "ToDayIt",
            null,
            CourseTransport.WALKING,
            LocalDateTime.of(2026, 12, 1, 10, 0),
            null,
            CourseStatus.ACTIVE,
            CourseVisibility.PUBLIC,
            5,
            null,
            List.of(),
            false,
            List.of(),
            now,
            now,
            false,
            false,
            List.of());
    when(courseFacade.getCourseDetail(1, null)).thenReturn(detail);

    // when
    ResultActions result = mvc.perform(get("/api/v1/courses/1"));

    // then
    result
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.success").value(true))
        .andExpect(jsonPath("$.data.courseId").value(1))
        .andExpect(jsonPath("$.data.authorDisplayName").value("ToDayIt"))
        .andExpect(jsonPath("$.data.authorProfileImageUrl").doesNotExist())
        .andExpect(jsonPath("$.data.region").doesNotExist())
        .andExpect(jsonPath("$.data.isWriter").value(false))
        .andExpect(jsonPath("$.data.liked").value(false))
        .andExpect(jsonPath("$.data.scrapped").value(false))
        .andExpect(jsonPath("$.data.beforeVisit").isEmpty())
        .andExpect(jsonPath("$.data.places").isEmpty());
  }

  @Test
  @DisplayName("존재하지 않거나 접근 권한이 없는 코스는 404와 COURSE_NOT_FOUND를 반환한다")
  void returnsNotFoundWhenCourseCannotBeAccessed() throws Exception {
    // given
    when(courseFacade.getCourseDetail(99, "member-1"))
        .thenThrow(new CourseException(CourseErrorCode.NOT_FOUND));

    // when
    ResultActions result =
        mvc.perform(
            get("/api/v1/courses/99")
                .principal(new UsernamePasswordAuthenticationToken("member-1", null, List.of())));

    // then
    result
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.success").value(false))
        .andExpect(jsonPath("$.code").value("COURSE_NOT_FOUND"))
        .andExpect(jsonPath("$.message").value("코스를 찾을 수 없습니다."));
  }

  @Test
  @DisplayName("코스에 장소를 정상 추가하고 201과 코스 장소 정보를 반환한다")
  void addsPlaceToCourseSuccessfully() throws Exception {
    // given
    CoursePlaceDetailResult placeDetail =
        new CoursePlaceDetailResult(
            1,
            10,
            "블루보틀 삼청",
            "CAFE_DESSERT",
            "서울특별시 종로구 북촌로 5길",
            new BigDecimal("37.58123400"),
            new BigDecimal("126.98123400"),
            "https://example.com/place.jpg",
            1,
            60);
    when(courseFacade.addPlaceToCourse(eq("member-1"), any(AddCoursePlaceCommand.class)))
        .thenReturn(new AddCoursePlaceResult(placeDetail, List.of(placeDetail)));
    String request =
        """
        {
          "placeId": 10,
          "order": 1,
          "stayMinutes": 60
        }
        """;

    // when
    ResultActions result =
        mvc.perform(
            post("/api/v1/courses/1/places")
                .principal(new UsernamePasswordAuthenticationToken("member-1", null, List.of()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(request));

    // then
    result
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.success").value(true))
        .andExpect(jsonPath("$.data.addedPlace.coursePlaceId").value(1))
        .andExpect(jsonPath("$.data.addedPlace.placeId").value(10))
        .andExpect(jsonPath("$.data.addedPlace.order").value(1))
        .andExpect(jsonPath("$.data.addedPlace.stayMinutes").value(60))
        .andExpect(jsonPath("$.data.places").isArray());
    verify(courseFacade).addPlaceToCourse("member-1", new AddCoursePlaceCommand(1, 10, 1, 60));
  }

  @Test
  @DisplayName("장소 식별자가 없으면 400과 INVALID_PLACE_ID를 반환한다")
  void rejectsMissingPlaceId() throws Exception {
    // given
    String request =
        """
        {
          "placeId": null,
          "order": 1,
          "stayMinutes": 60
        }
        """;

    // when
    ResultActions result =
        mvc.perform(
            post("/api/v1/courses/1/places")
                .principal(new UsernamePasswordAuthenticationToken("member-1", null, List.of()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(request));

    // then
    result
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.success").value(false))
        .andExpect(jsonPath("$.code").value("INVALID_PLACE_ID"));
    verifyNoInteractions(courseFacade);
  }

  @Test
  @DisplayName("방문 순서가 1 미만이면 400과 INVALID_COURSE_PLACE_ORDER를 반환한다")
  void rejectsInvalidOrder() throws Exception {
    // given
    String request =
        """
        {
          "placeId": 10,
          "order": 0,
          "stayMinutes": 60
        }
        """;

    // when
    ResultActions result =
        mvc.perform(
            post("/api/v1/courses/1/places")
                .principal(new UsernamePasswordAuthenticationToken("member-1", null, List.of()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(request));

    // then
    result
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.success").value(false))
        .andExpect(jsonPath("$.code").value("INVALID_COURSE_PLACE_ORDER"));
    verifyNoInteractions(courseFacade);
  }

  @Test
  @DisplayName("체류 시간이 0 미만이면 400과 INVALID_STAY_MINUTE을 반환한다")
  void rejectsNegativeStayMinute() throws Exception {
    // given
    String request =
        """
        {
          "placeId": 10,
          "order": 1,
          "stayMinutes": -10
        }
        """;

    // when
    ResultActions result =
        mvc.perform(
            post("/api/v1/courses/1/places")
                .principal(new UsernamePasswordAuthenticationToken("member-1", null, List.of()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(request));

    // then
    result
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.success").value(false))
        .andExpect(jsonPath("$.code").value("INVALID_STAY_MINUTE"));
    verifyNoInteractions(courseFacade);
  }

  @Test
  @DisplayName("체류 시간이 1440분을 초과하면 400과 INVALID_STAY_MINUTE을 반환한다")
  void rejectsExcessiveStayMinute() throws Exception {
    // given
    String request =
        """
        {
          "placeId": 10,
          "order": 1,
          "stayMinutes": 1441
        }
        """;

    // when
    ResultActions result =
        mvc.perform(
            post("/api/v1/courses/1/places")
                .principal(new UsernamePasswordAuthenticationToken("member-1", null, List.of()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(request));

    // then
    result
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.success").value(false))
        .andExpect(jsonPath("$.code").value("INVALID_STAY_MINUTE"));
    verifyNoInteractions(courseFacade);
  }

  @Test
  @DisplayName("방문 순서와 체류 시간을 생략하면 기본값으로 추가된다")
  void allowsOmittingOrderAndStayMinute() throws Exception {
    // given
    CoursePlaceDetailResult placeDetail =
        new CoursePlaceDetailResult(
            1,
            10,
            "블루보틀 삼청",
            "CAFE_DESSERT",
            "서울특별시 종로구 북촌로 5길",
            new BigDecimal("37.58123400"),
            new BigDecimal("126.98123400"),
            "https://example.com/place.jpg",
            1,
            0);
    when(courseFacade.addPlaceToCourse(eq("member-1"), any(AddCoursePlaceCommand.class)))
        .thenReturn(new AddCoursePlaceResult(placeDetail, List.of(placeDetail)));
    String request =
        """
        {
          "placeId": 10
        }
        """;

    // when
    ResultActions result =
        mvc.perform(
            post("/api/v1/courses/1/places")
                .principal(new UsernamePasswordAuthenticationToken("member-1", null, List.of()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(request));

    // then
    result
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.success").value(true))
        .andExpect(jsonPath("$.data.addedPlace.order").value(1))
        .andExpect(jsonPath("$.data.addedPlace.stayMinutes").value(0))
        .andExpect(jsonPath("$.data.places").isArray());
    verify(courseFacade).addPlaceToCourse("member-1", new AddCoursePlaceCommand(1, 10, null, 0));
  }

  @Test
  @DisplayName("코스를 찾을 수 없으면 404와 COURSE_NOT_FOUND를 반환한다")
  void returnsNotFoundWhenCourseNotFoundOnAddPlace() throws Exception {
    // given
    doThrow(new CourseException(CourseErrorCode.NOT_FOUND))
        .when(courseFacade)
        .addPlaceToCourse(eq("member-1"), any(AddCoursePlaceCommand.class));
    String request =
        """
        {
          "placeId": 10
        }
        """;

    // when
    ResultActions result =
        mvc.perform(
            post("/api/v1/courses/999/places")
                .principal(new UsernamePasswordAuthenticationToken("member-1", null, List.of()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(request));

    // then
    result
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.success").value(false))
        .andExpect(jsonPath("$.code").value("COURSE_NOT_FOUND"));
  }

  @Test
  @DisplayName("장소를 찾을 수 없거나 삭제된 장소이면 404와 PLACE_NOT_FOUND를 반환한다")
  void returnsNotFoundWhenPlaceNotFoundOnAddPlace() throws Exception {
    // given
    doThrow(new CourseException(CourseErrorCode.PLACE_NOT_FOUND))
        .when(courseFacade)
        .addPlaceToCourse(eq("member-1"), any(AddCoursePlaceCommand.class));
    String request =
        """
        {
          "placeId": 999
        }
        """;

    // when
    ResultActions result =
        mvc.perform(
            post("/api/v1/courses/1/places")
                .principal(new UsernamePasswordAuthenticationToken("member-1", null, List.of()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(request));

    // then
    result
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.success").value(false))
        .andExpect(jsonPath("$.code").value("PLACE_NOT_FOUND"));
  }

  @Test
  @DisplayName("동일 장소 중복 추가 횟수(2회)를 초과하면 400과 MAX_PLACE_DUPLICATION_EXCEEDED를 반환한다")
  void returnsBadRequestWhenMaxDuplicationExceeded() throws Exception {
    // given
    doThrow(new CourseException(CourseErrorCode.MAX_PLACE_DUPLICATION_EXCEEDED))
        .when(courseFacade)
        .addPlaceToCourse(eq("member-1"), any(AddCoursePlaceCommand.class));
    String request =
        """
        {
          "placeId": 10
        }
        """;

    // when
    ResultActions result =
        mvc.perform(
            post("/api/v1/courses/1/places")
                .principal(new UsernamePasswordAuthenticationToken("member-1", null, List.of()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(request));

    // then
    result
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.success").value(false))
        .andExpect(jsonPath("$.code").value("MAX_PLACE_DUPLICATION_EXCEEDED"));
  }

  @Test
  @DisplayName("코스 장소의 방문 순서를 일괄 변경하고 200과 성공 결과를 반환한다")
  void updatesCoursePlaceOrdersSuccessfully() throws Exception {
    // given
    when(courseFacade.updateCoursePlaceOrders(
            eq("member-1"), any(UpdateCoursePlaceOrdersCommand.class)))
        .thenReturn(new UpdateCoursePlaceOrdersResult(List.of()));
    String request =
        """
        {
          "coursePlaceIds": [3, 1, 2]
        }
        """;

    // when
    ResultActions result =
        mvc.perform(
            patch("/api/v1/courses/1/places/order")
                .principal(new UsernamePasswordAuthenticationToken("member-1", null, List.of()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(request));

    // then
    result
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.success").value(true))
        .andExpect(jsonPath("$.data.places").isArray());
    verify(courseFacade)
        .updateCoursePlaceOrders(
            "member-1", new UpdateCoursePlaceOrdersCommand(1, List.of(3, 1, 2)));
  }

  @Test
  @DisplayName("순서 변경 요청 시 식별자 목록이 비어 있으면 400을 반환한다")
  void rejectsEmptyCoursePlaceIdsOnReorder() throws Exception {
    // given
    String request =
        """
        {
          "coursePlaceIds": []
        }
        """;

    // when
    ResultActions result =
        mvc.perform(
            patch("/api/v1/courses/1/places/order")
                .principal(new UsernamePasswordAuthenticationToken("member-1", null, List.of()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(request));

    // then
    result
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.success").value(false))
        .andExpect(jsonPath("$.code").value("INVALID_COURSE_PLACE_ORDER"));
    verifyNoInteractions(courseFacade);
  }

  @Test
  @DisplayName("순서 변경 요청 시 중복된 식별자가 포함되면 400을 반환한다")
  void rejectsDuplicateCoursePlaceIdsOnReorder() throws Exception {
    // given
    String request =
        """
        {
          "coursePlaceIds": [1, 1, 2]
        }
        """;

    // when
    ResultActions result =
        mvc.perform(
            patch("/api/v1/courses/1/places/order")
                .principal(new UsernamePasswordAuthenticationToken("member-1", null, List.of()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(request));

    // then
    result
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.success").value(false))
        .andExpect(jsonPath("$.code").value("INVALID_COURSE_PLACE_ORDER"));
    verifyNoInteractions(courseFacade);
  }

  @Test
  @DisplayName("순서 변경 시 코스를 찾을 수 없거나 작성자가 아니면 404를 반환한다")
  void returnsNotFoundWhenCourseNotFoundOnReorder() throws Exception {
    // given
    doThrow(new CourseException(CourseErrorCode.NOT_FOUND))
        .when(courseFacade)
        .updateCoursePlaceOrders(eq("member-1"), any(UpdateCoursePlaceOrdersCommand.class));
    String request =
        """
        {
          "coursePlaceIds": [3, 1, 2]
        }
        """;

    // when
    ResultActions result =
        mvc.perform(
            patch("/api/v1/courses/999/places/order")
                .principal(new UsernamePasswordAuthenticationToken("member-1", null, List.of()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(request));

    // then
    result
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.success").value(false))
        .andExpect(jsonPath("$.code").value("COURSE_NOT_FOUND"));
  }

  @Test
  @DisplayName("순서 변경 시 전달된 장소 목록이 코스 장소와 일치하지 않으면 400을 반환한다")
  void returnsBadRequestWhenFacadeRejectsCoursePlaceOrder() throws Exception {
    // given
    doThrow(new CourseException(CourseErrorCode.INVALID_ORDER))
        .when(courseFacade)
        .updateCoursePlaceOrders(eq("member-1"), any(UpdateCoursePlaceOrdersCommand.class));
    String request =
        """
        {
          "coursePlaceIds": [3, 1, 2]
        }
        """;

    // when
    ResultActions result =
        mvc.perform(
            patch("/api/v1/courses/1/places/order")
                .principal(new UsernamePasswordAuthenticationToken("member-1", null, List.of()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(request));

    // then
    result
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.success").value(false))
        .andExpect(jsonPath("$.code").value("INVALID_COURSE_PLACE_ORDER"));
  }

  @Test
  @DisplayName("코스 장소를 정상적으로 삭제하고 200과 삭제 결과를 반환한다")
  void deletesCoursePlaceSuccessfully() throws Exception {
    // given
    when(courseFacade.removePlaceFromCourse("member-1", 1, 10))
        .thenReturn(new RemoveCoursePlaceResult(10, List.of()));

    // when
    ResultActions result =
        mvc.perform(
            delete("/api/v1/courses/1/places/10")
                .principal(new UsernamePasswordAuthenticationToken("member-1", null, List.of())));

    // then
    result
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.success").value(true))
        .andExpect(jsonPath("$.data.deletedCoursePlaceId").value(10))
        .andExpect(jsonPath("$.data.places").isArray());
    verify(courseFacade).removePlaceFromCourse("member-1", 1, 10);
  }

  @Test
  @DisplayName("장소 삭제 시 코스를 찾을 수 없거나 작성자가 아니면 404를 반환한다")
  void returnsNotFoundWhenCourseNotFoundOnDeletePlace() throws Exception {
    // given
    doThrow(new CourseException(CourseErrorCode.NOT_FOUND))
        .when(courseFacade)
        .removePlaceFromCourse("member-1", 999, 10);

    // when
    ResultActions result =
        mvc.perform(
            delete("/api/v1/courses/999/places/10")
                .principal(new UsernamePasswordAuthenticationToken("member-1", null, List.of())));

    // then
    result
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.success").value(false))
        .andExpect(jsonPath("$.code").value("COURSE_NOT_FOUND"));
  }

  @Test
  @DisplayName("장소 삭제 시 코스 내 장소를 찾을 수 없으면 404를 반환한다")
  void returnsNotFoundWhenCoursePlaceNotFoundOnDeletePlace() throws Exception {
    // given
    doThrow(new CourseException(CourseErrorCode.COURSE_PLACE_NOT_FOUND))
        .when(courseFacade)
        .removePlaceFromCourse("member-1", 1, 999);

    // when
    ResultActions result =
        mvc.perform(
            delete("/api/v1/courses/1/places/999")
                .principal(new UsernamePasswordAuthenticationToken("member-1", null, List.of())));

    // then
    result
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.success").value(false))
        .andExpect(jsonPath("$.code").value("COURSE_PLACE_NOT_FOUND"));
  }

  @Test
  @DisplayName("코스를 정상적으로 영구 삭제하고 204를 반환한다")
  void deletesCourseSuccessfully() throws Exception {
    // given
    UsernamePasswordAuthenticationToken principal =
        new UsernamePasswordAuthenticationToken("member-1", null, List.of());

    // when
    ResultActions result = mvc.perform(delete("/api/v1/courses/1").principal(principal));

    // then
    result.andExpect(status().isNoContent());
    verify(courseFacade).deleteCourse("member-1", 1);
  }

  @Test
  @DisplayName("코스 삭제 시 코스를 찾을 수 없거나 작성자가 아니면 404를 반환한다")
  void returnsNotFoundWhenCourseNotFoundOnDeleteCourse() throws Exception {
    // given
    doThrow(new CourseException(CourseErrorCode.NOT_FOUND))
        .when(courseFacade)
        .deleteCourse("member-1", 999);

    // when
    ResultActions result =
        mvc.perform(
            delete("/api/v1/courses/999")
                .principal(new UsernamePasswordAuthenticationToken("member-1", null, List.of())));

    // then
    result
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.success").value(false))
        .andExpect(jsonPath("$.code").value("COURSE_NOT_FOUND"));
  }

  @Test
  @DisplayName("확정된 코스를 정상적으로 복사하고 201과 복사된 코스 정보를 반환한다")
  void copiesCourseSuccessfully() throws Exception {
    // given
    LocalDateTime now = LocalDateTime.of(2026, 11, 19, 12, 0);
    when(courseFacade.copyCourse("member-1", 1))
        .thenReturn(new CopyCourseResult(2, 1, null, CourseStatus.DRAFT, 1L, List.of(), now));

    // when
    ResultActions result =
        mvc.perform(
            post("/api/v1/courses/1/copy")
                .principal(new UsernamePasswordAuthenticationToken("member-1", null, List.of())));

    // then
    result
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.success").value(true))
        .andExpect(jsonPath("$.data.courseId").value(2))
        .andExpect(jsonPath("$.data.originalCourseId").value(1))
        .andExpect(jsonPath("$.data.title").doesNotExist())
        .andExpect(jsonPath("$.data.status").value("DRAFT"))
        .andExpect(jsonPath("$.data.version").value(1))
        .andExpect(jsonPath("$.data.places").isArray())
        .andExpect(jsonPath("$.data.createdAt").exists());
    verify(courseFacade).copyCourse("member-1", 1);
  }

  @Test
  @DisplayName("코스 복사 시 코스를 찾을 수 없거나 타인의 비공개 코스이면 404를 반환한다")
  void returnsNotFoundWhenCourseNotFoundOnCopyCourse() throws Exception {
    // given
    doThrow(new CourseException(CourseErrorCode.NOT_FOUND))
        .when(courseFacade)
        .copyCourse("member-1", 999);

    // when
    ResultActions result =
        mvc.perform(
            post("/api/v1/courses/999/copy")
                .principal(new UsernamePasswordAuthenticationToken("member-1", null, List.of())));

    // then
    result
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.success").value(false))
        .andExpect(jsonPath("$.code").value("COURSE_NOT_FOUND"));
  }

  @Test
  @DisplayName("코스 복사 시 DRAFT 상태의 코스이면 400과 CANNOT_COPY_DRAFT를 반환한다")
  void returnsBadRequestWhenCopyCourseIsDraft() throws Exception {
    // given
    doThrow(new CourseException(CourseErrorCode.CANNOT_COPY_DRAFT))
        .when(courseFacade)
        .copyCourse("member-1", 1);

    // when
    ResultActions result =
        mvc.perform(
            post("/api/v1/courses/1/copy")
                .principal(new UsernamePasswordAuthenticationToken("member-1", null, List.of())));

    // then
    result
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.success").value(false))
        .andExpect(jsonPath("$.code").value("CANNOT_COPY_DRAFT"));
  }

  @Test
  @DisplayName("코스 좋아요 등록 요청이 유효하면 201과 좋아요 결과를 반환한다")
  void likesCourseSuccessfully() throws Exception {
    // given
    CourseLikeResult likeResult = new CourseLikeResult(1, true, 5L);
    when(courseFacade.likeCourse(1, "member-1")).thenReturn(likeResult);

    // when
    ResultActions result =
        mvc.perform(
            post("/api/v1/courses/1/like")
                .principal(new UsernamePasswordAuthenticationToken("member-1", null, List.of())));

    // then
    result
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.success").value(true))
        .andExpect(jsonPath("$.data.courseId").value(1))
        .andExpect(jsonPath("$.data.liked").value(true))
        .andExpect(jsonPath("$.data.likeCount").value(5));
    verify(courseFacade).likeCourse(1, "member-1");
  }

  @Test
  @DisplayName("이미 좋아요를 누른 코스에 좋아요 요청 시 409 Conflict를 반환한다")
  void returnsConflictWhenCourseAlreadyLiked() throws Exception {
    // given
    doThrow(new CourseException(CourseErrorCode.ALREADY_LIKED))
        .when(courseFacade)
        .likeCourse(1, "member-1");

    // when
    ResultActions result =
        mvc.perform(
            post("/api/v1/courses/1/like")
                .principal(new UsernamePasswordAuthenticationToken("member-1", null, List.of())));

    // then
    result
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.success").value(false))
        .andExpect(jsonPath("$.code").value("COURSE_ALREADY_LIKED"));
    verify(courseFacade).likeCourse(1, "member-1");
  }

  @Test
  @DisplayName("존재하지 않거나 비활성·삭제된 코스에 좋아요 요청 시 404를 반환한다")
  void returnsNotFoundWhenCourseNotFoundOnLikeCourse() throws Exception {
    // given
    doThrow(new CourseException(CourseErrorCode.NOT_FOUND))
        .when(courseFacade)
        .likeCourse(999, "member-1");

    // when
    ResultActions result =
        mvc.perform(
            post("/api/v1/courses/999/like")
                .principal(new UsernamePasswordAuthenticationToken("member-1", null, List.of())));

    // then
    result
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.success").value(false))
        .andExpect(jsonPath("$.code").value("COURSE_NOT_FOUND"));
    verify(courseFacade).likeCourse(999, "member-1");
  }

  @Test
  @DisplayName("코스 스크랩 등록 요청이 유효하면 201과 스크랩 결과를 반환한다")
  void scrapsCourseSuccessfully() throws Exception {
    // given
    CourseScrapResult scrapResult = new CourseScrapResult(1, true, 18L);
    when(courseFacade.scrapCourse(1, "member-1")).thenReturn(scrapResult);

    // when
    ResultActions result =
        mvc.perform(
            post("/api/v1/courses/1/scrap")
                .principal(new UsernamePasswordAuthenticationToken("member-1", null, List.of())));

    // then
    result
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.success").value(true))
        .andExpect(jsonPath("$.data.courseId").value(1))
        .andExpect(jsonPath("$.data.scrapped").value(true))
        .andExpect(jsonPath("$.data.scrapCount").value(18));
    verify(courseFacade).scrapCourse(1, "member-1");
  }

  @Test
  @DisplayName("이미 스크랩한 코스에 스크랩 요청 시 409 Conflict를 반환한다")
  void returnsConflictWhenCourseAlreadyScrapped() throws Exception {
    // given
    doThrow(new CourseException(CourseErrorCode.ALREADY_SCRAPPED))
        .when(courseFacade)
        .scrapCourse(1, "member-1");

    // when
    ResultActions result =
        mvc.perform(
            post("/api/v1/courses/1/scrap")
                .principal(new UsernamePasswordAuthenticationToken("member-1", null, List.of())));

    // then
    result
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.success").value(false))
        .andExpect(jsonPath("$.code").value("COURSE_ALREADY_SCRAPPED"))
        .andExpect(jsonPath("$.message").value("이미 스크랩한 코스입니다."));
    verify(courseFacade).scrapCourse(1, "member-1");
  }

  @Test
  @DisplayName("존재하지 않거나 비활성·삭제된 코스에 스크랩 요청 시 404를 반환한다")
  void returnsNotFoundWhenCourseNotFoundOnScrapCourse() throws Exception {
    // given
    doThrow(new CourseException(CourseErrorCode.NOT_FOUND))
        .when(courseFacade)
        .scrapCourse(999, "member-1");

    // when
    ResultActions result =
        mvc.perform(
            post("/api/v1/courses/999/scrap")
                .principal(new UsernamePasswordAuthenticationToken("member-1", null, List.of())));

    // then
    result
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.success").value(false))
        .andExpect(jsonPath("$.code").value("COURSE_NOT_FOUND"));
    verify(courseFacade).scrapCourse(999, "member-1");
  }

  @Test
  @DisplayName("코스 스크랩 취소 요청이 유효하면 200과 스크랩 취소 결과를 반환한다")
  void cancelsCourseScrapSuccessfully() throws Exception {
    // given
    CourseScrapResult scrapResult = new CourseScrapResult(1, false, 17L);
    when(courseFacade.cancelCourseScrap(1, "member-1")).thenReturn(scrapResult);

    // when
    ResultActions result =
        mvc.perform(
            delete("/api/v1/courses/1/scrap")
                .principal(new UsernamePasswordAuthenticationToken("member-1", null, List.of())));

    // then
    result
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.success").value(true))
        .andExpect(jsonPath("$.data.courseId").value(1))
        .andExpect(jsonPath("$.data.scrapped").value(false))
        .andExpect(jsonPath("$.data.scrapCount").doesNotExist());
    verify(courseFacade).cancelCourseScrap(1, "member-1");
  }

  @Test
  @DisplayName("존재하지 않거나 비활성·삭제된 코스에 스크랩 취소 요청 시 404를 반환한다")
  void returnsNotFoundWhenCourseNotFoundOnCancelCourseScrap() throws Exception {
    // given
    doThrow(new CourseException(CourseErrorCode.NOT_FOUND))
        .when(courseFacade)
        .cancelCourseScrap(999, "member-1");

    // when
    ResultActions result =
        mvc.perform(
            delete("/api/v1/courses/999/scrap")
                .principal(new UsernamePasswordAuthenticationToken("member-1", null, List.of())));

    // then
    result
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.success").value(false))
        .andExpect(jsonPath("$.code").value("COURSE_NOT_FOUND"));
    verify(courseFacade).cancelCourseScrap(999, "member-1");
  }

  @Test
  @DisplayName("코스 공개 범위 변경 요청이 유효하면 200과 변경 결과를 반환한다")
  void updatesCourseVisibilitySuccessfully() throws Exception {
    // given
    LocalDateTime now = LocalDateTime.of(2026, 11, 24, 18, 0);
    UpdateCourseVisibilityResult resultDto =
        new UpdateCourseVisibilityResult(1, CourseVisibility.PUBLIC, now);
    when(courseFacade.updateCourseVisibility("member-1", 1, CourseVisibility.PUBLIC))
        .thenReturn(resultDto);

    String request =
        """
        {
          "visibility": "PUBLIC"
        }
        """;

    // when
    ResultActions result =
        mvc.perform(
            patch("/api/v1/courses/1/visibility")
                .principal(new UsernamePasswordAuthenticationToken("member-1", null, List.of()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(request));

    // then
    result
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.success").value(true))
        .andExpect(jsonPath("$.data.courseId").value(1))
        .andExpect(jsonPath("$.data.visibility").value("PUBLIC"))
        .andExpect(jsonPath("$.data.updatedAt").value("2026-11-24T18:00:00"));
    verify(courseFacade).updateCourseVisibility("member-1", 1, CourseVisibility.PUBLIC);
  }

  @Test
  @DisplayName("공개 범위가 누락되면 400 Bad Request와 INVALID_REQUEST를 반환한다")
  void rejectsMissingVisibility() throws Exception {
    // given
    String request =
        """
        {}
        """;

    // when
    ResultActions result =
        mvc.perform(
            patch("/api/v1/courses/1/visibility")
                .principal(new UsernamePasswordAuthenticationToken("member-1", null, List.of()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(request));

    // then
    result
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.success").value(false))
        .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    verifyNoInteractions(courseFacade);
  }

  @Test
  @DisplayName("임시저장(DRAFT) 상태의 코스 공개 범위를 변경하려고 하면 400 Bad Request를 반환한다")
  void rejectsUpdatingVisibilityForDraftCourse() throws Exception {
    // given
    doThrow(new CourseException(CourseErrorCode.CANNOT_CHANGE_DRAFT_VISIBILITY))
        .when(courseFacade)
        .updateCourseVisibility("member-1", 1, CourseVisibility.PUBLIC);

    String request =
        """
        {
          "visibility": "PUBLIC"
        }
        """;

    // when
    ResultActions result =
        mvc.perform(
            patch("/api/v1/courses/1/visibility")
                .principal(new UsernamePasswordAuthenticationToken("member-1", null, List.of()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(request));

    // then
    result
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.success").value(false))
        .andExpect(jsonPath("$.code").value("CANNOT_CHANGE_DRAFT_VISIBILITY"));
    verify(courseFacade).updateCourseVisibility("member-1", 1, CourseVisibility.PUBLIC);
  }

  @Test
  @DisplayName("존재하지 않거나 삭제된 코스 또는 타인의 코스 공개 범위 변경 요청 시 404를 반환한다")
  void returnsNotFoundWhenCourseNotFoundOnUpdateVisibility() throws Exception {
    // given
    doThrow(new CourseException(CourseErrorCode.NOT_FOUND))
        .when(courseFacade)
        .updateCourseVisibility("member-1", 999, CourseVisibility.PUBLIC);

    String request =
        """
        {
          "visibility": "PUBLIC"
        }
        """;

    // when
    ResultActions result =
        mvc.perform(
            patch("/api/v1/courses/999/visibility")
                .principal(new UsernamePasswordAuthenticationToken("member-1", null, List.of()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(request));

    // then
    result
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.success").value(false))
        .andExpect(jsonPath("$.code").value("COURSE_NOT_FOUND"));
    verify(courseFacade).updateCourseVisibility("member-1", 999, CourseVisibility.PUBLIC);
  }

  @Test
  @DisplayName("코스 생성 조건을 정상적으로 수정하면 200 OK와 수정된 조건 및 장소 목록을 반환한다")
  void updatesCourseConditionsSuccessfully() throws Exception {
    // given
    LocalDateTime startAt = LocalDateTime.of(2026, 12, 1, 10, 0);
    LocalDateTime endAt = LocalDateTime.of(2026, 12, 1, 14, 0);
    LocalDateTime updatedAt = LocalDateTime.of(2026, 11, 24, 18, 0);

    CourseConditionsResult conditionsResult =
        new CourseConditionsResult(
            new RegionSummaryResult("11", "서울특별시", "110", "종로구"),
            startAt,
            endAt,
            240,
            CourseTransport.CAR);

    UpdateCourseConditionsResult expectedResult =
        new UpdateCourseConditionsResult(1, conditionsResult, List.of(), updatedAt, 3L);

    when(courseFacade.updateCourseConditions(
            eq("member-1"), any(UpdateCourseConditionsCommand.class)))
        .thenReturn(expectedResult);

    String request =
        """
        {
          "region": "11",
          "startAt": "2026-12-01T10:00:00",
          "endAt": "2026-12-01T14:00:00",
          "durationMinutes": 240,
          "transport": "CAR"
        }
        """;

    // when
    ResultActions result =
        mvc.perform(
            patch("/api/v1/courses/1/conditions")
                .principal(new UsernamePasswordAuthenticationToken("member-1", null, List.of()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(request));

    // then
    result
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.success").value(true))
        .andExpect(jsonPath("$.data.courseId").value(1))
        .andExpect(jsonPath("$.data.conditions.region.sidoCode").value("11"))
        .andExpect(jsonPath("$.data.conditions.region.sidoName").value("서울특별시"))
        .andExpect(jsonPath("$.data.conditions.region.sigunguCode").value("110"))
        .andExpect(jsonPath("$.data.conditions.region.sigunguName").value("종로구"))
        .andExpect(jsonPath("$.data.conditions.startAt").value("2026-12-01T10:00:00"))
        .andExpect(jsonPath("$.data.conditions.endAt").value("2026-12-01T14:00:00"))
        .andExpect(jsonPath("$.data.conditions.durationMinutes").value(240))
        .andExpect(jsonPath("$.data.conditions.transport").value("CAR"))
        .andExpect(jsonPath("$.data.places").isArray())
        .andExpect(jsonPath("$.data.scrapCount").value(3))
        .andExpect(jsonPath("$.data.updatedAt").value("2026-11-24T18:00:00"));
  }

  @Test
  @DisplayName("지역 코드 형식이 올바르지 않으면 400 Bad Request를 반환한다")
  void rejectsUpdatingConditionsWhenRegionIsInvalid() throws Exception {
    // given
    String request =
        """
        {
          "region": "1111"
        }
        """;

    // when
    ResultActions result =
        mvc.perform(
            patch("/api/v1/courses/1/conditions")
                .principal(new UsernamePasswordAuthenticationToken("member-1", null, List.of()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(request));

    // then
    result
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.success").value(false))
        .andExpect(jsonPath("$.code").value("INVALID_COURSE_REGION"));
    verifyNoInteractions(courseFacade);
  }

  @Test
  @DisplayName("종료 시각이 시작 시각 이전이면 400 Bad Request를 반환한다")
  void rejectsUpdatingConditionsWhenEndAtBeforeStartAt() throws Exception {
    // given
    String request =
        """
        {
          "startAt": "2026-12-01T14:00:00",
          "endAt": "2026-12-01T10:00:00"
        }
        """;

    // when
    ResultActions result =
        mvc.perform(
            patch("/api/v1/courses/1/conditions")
                .principal(new UsernamePasswordAuthenticationToken("member-1", null, List.of()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(request));

    // then
    result
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.success").value(false))
        .andExpect(jsonPath("$.code").value("INVALID_COURSE_END_AT"));
    verifyNoInteractions(courseFacade);
  }

  @Test
  @DisplayName("확정(ACTIVE) 상태의 코스 생성 조건을 수정하려고 하면 400 Bad Request를 반환한다")
  void rejectsUpdatingConditionsWhenActiveCourse() throws Exception {
    // given
    doThrow(new CourseException(CourseErrorCode.CANNOT_EDIT_ACTIVE_COURSE))
        .when(courseFacade)
        .updateCourseConditions(eq("member-1"), any(UpdateCourseConditionsCommand.class));

    String request =
        """
        {
          "transport": "CAR"
        }
        """;

    // when
    ResultActions result =
        mvc.perform(
            patch("/api/v1/courses/1/conditions")
                .principal(new UsernamePasswordAuthenticationToken("member-1", null, List.of()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(request));

    // then
    result
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.success").value(false))
        .andExpect(jsonPath("$.code").value("CANNOT_EDIT_ACTIVE_COURSE"));
  }

  @Test
  @DisplayName("존재하지 않거나 삭제된 코스 또는 타인의 코스 조건 수정 요청 시 404를 반환한다")
  void returnsNotFoundWhenCourseNotFoundOnUpdateConditions() throws Exception {
    // given
    doThrow(new CourseException(CourseErrorCode.NOT_FOUND))
        .when(courseFacade)
        .updateCourseConditions(eq("member-1"), any(UpdateCourseConditionsCommand.class));

    String request =
        """
        {
          "transport": "CAR"
        }
        """;

    // when
    ResultActions result =
        mvc.perform(
            patch("/api/v1/courses/999/conditions")
                .principal(new UsernamePasswordAuthenticationToken("member-1", null, List.of()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(request));

    // then
    result
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.success").value(false))
        .andExpect(jsonPath("$.code").value("COURSE_NOT_FOUND"));
  }

  @Test
  @DisplayName("코스 이동수단을 정상적으로 변경하면 200과 변경된 정보를 반환한다")
  void updatesCourseTransportSuccessfully() throws Exception {
    // given
    UpdateCourseTransportResult result =
        new UpdateCourseTransportResult(1, CourseTransport.WALKING);
    when(courseFacade.updateCourseTransport("member-1", 1, CourseTransport.WALKING))
        .thenReturn(result);

    String request =
        """
        {
          "transport": "WALKING"
        }
        """;

    // when
    ResultActions response =
        mvc.perform(
            patch("/api/v1/courses/1/transport")
                .principal(new UsernamePasswordAuthenticationToken("member-1", null, List.of()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(request));

    // then
    response
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.success").value(true))
        .andExpect(jsonPath("$.data.courseId").value(1))
        .andExpect(jsonPath("$.data.transport").value("WALKING"));
  }

  @Test
  @DisplayName("코스 이동수단이 누락되면 400을 반환한다")
  void rejectsUpdatingTransportWhenMissingBody() throws Exception {
    // given
    String request =
        """
        {}
        """;

    // when
    ResultActions result =
        mvc.perform(
            patch("/api/v1/courses/1/transport")
                .principal(new UsernamePasswordAuthenticationToken("member-1", null, List.of()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(request));

    // then
    result
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.success").value(false))
        .andExpect(jsonPath("$.code").value("COURSE_TRANSPORT_REQUIRED"));
  }

  @Test
  @DisplayName("확정된 코스의 이동수단을 변경하려고 하면 400을 반환한다")
  void rejectsUpdatingTransportForActiveCourse() throws Exception {
    // given
    doThrow(new CourseException(CourseErrorCode.CANNOT_EDIT_ACTIVE_COURSE))
        .when(courseFacade)
        .updateCourseTransport(eq("member-1"), eq(1), eq(CourseTransport.CAR));

    String request =
        """
        {
          "transport": "CAR"
        }
        """;

    // when
    ResultActions result =
        mvc.perform(
            patch("/api/v1/courses/1/transport")
                .principal(new UsernamePasswordAuthenticationToken("member-1", null, List.of()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(request));

    // then
    result
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.success").value(false))
        .andExpect(jsonPath("$.code").value("CANNOT_EDIT_ACTIVE_COURSE"));
  }

  @Test
  @DisplayName("존재하지 않거나 삭제된 코스 또는 타인의 코스 이동수단 변경 요청 시 404를 반환한다")
  void returnsNotFoundWhenCourseNotFoundOnUpdateTransport() throws Exception {
    // given
    doThrow(new CourseException(CourseErrorCode.NOT_FOUND))
        .when(courseFacade)
        .updateCourseTransport(eq("member-1"), eq(999), eq(CourseTransport.CAR));

    String request =
        """
        {
          "transport": "CAR"
        }
        """;

    // when
    ResultActions result =
        mvc.perform(
            patch("/api/v1/courses/999/transport")
                .principal(new UsernamePasswordAuthenticationToken("member-1", null, List.of()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(request));

    // then
    result
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.success").value(false))
        .andExpect(jsonPath("$.code").value("COURSE_NOT_FOUND"));
  }

  @Test
  @DisplayName("코스 목록 및 필터 조회 시 조건에 맞는 페이지 응답을 반환한다")
  void findsCoursesWithFiltersSuccessfully() throws Exception {
    // given
    LocalDateTime createdAt = LocalDateTime.of(2026, 11, 20, 10, 0);
    LocalDateTime updatedAt = LocalDateTime.of(2026, 11, 20, 12, 0);
    CourseCardResult card =
        new CourseCardResult(
            1,
            "행궁동 로맨틱 산책 코스",
            "행궁동 일대를 여유롭게 산책하는 데이트 코스입니다.",
            List.of(
                new CourseCardPlaceResult(
                    1,
                    10,
                    "블루엘리펀트 스페이스 성수",
                    "EXHIBITION_MUSEUM",
                    "https://example.com/place-1.jpg"),
                new CourseCardPlaceResult(
                    2, 20, "어니언 성수", "CAFE_DESSERT", "https://example.com/place-2.jpg")),
            new RegionSummaryResult("41", "경기도", "111", "수원시 장안구"),
            List.of("로맨틱", "아늑함"),
            180,
            CourseTransport.WALKING,
            CourseStatus.ACTIVE,
            CourseVisibility.PUBLIC,
            3,
            128L,
            createdAt,
            updatedAt);
    CourseSearchCommand expectedCommand =
        new CourseSearchCommand(
            List.of(new RegionFilter("41", List.of("111"))),
            List.of("로맨틱", "아늑함"),
            CourseDurationFilter.ALL,
            CourseTransport.WALKING,
            CourseSort.POPULAR,
            0,
            20);
    when(courseFacade.findCourses(expectedCommand))
        .thenReturn(new PageResult<>(List.of(card), 0, 20, 1));

    // when
    ResultActions result =
        mvc.perform(
            get("/api/v1/courses")
                .param("regions", "[{\"sidoCode\":\"41\",\"sigunguCodes\":[\"111\"]}]")
                .param("themes", "로맨틱", "아늑함")
                .param("duration", "ALL")
                .param("transport", "WALKING")
                .param("sort", "POPULAR")
                .param("page", "0")
                .param("size", "20"));

    // then
    result
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.success").value(true))
        .andExpect(jsonPath("$.data.content[0].courseId").value(1))
        .andExpect(jsonPath("$.data.content[0].title").value("행궁동 로맨틱 산책 코스"))
        .andExpect(
            jsonPath("$.data.content[0].courseSummary").value("행궁동 일대를 여유롭게 산책하는 데이트 코스입니다."))
        .andExpect(jsonPath("$.data.content[0].places[0].order").value(1))
        .andExpect(jsonPath("$.data.content[0].places[0].placeId").value(10))
        .andExpect(jsonPath("$.data.content[0].places[0].name").value("블루엘리펀트 스페이스 성수"))
        .andExpect(jsonPath("$.data.content[0].places[0].category").value("EXHIBITION_MUSEUM"))
        .andExpect(
            jsonPath("$.data.content[0].places[0].imageUrl")
                .value("https://example.com/place-1.jpg"))
        .andExpect(jsonPath("$.data.content[0].places[1].order").value(2))
        .andExpect(jsonPath("$.data.content[0].places[1].name").value("어니언 성수"))
        .andExpect(jsonPath("$.data.content[0].places[1].category").value("CAFE_DESSERT"))
        .andExpect(jsonPath("$.data.content[0].region.sidoCode").value("41"))
        .andExpect(jsonPath("$.data.content[0].region.sidoName").value("경기도"))
        .andExpect(jsonPath("$.data.content[0].region.sigunguCode").value("111"))
        .andExpect(jsonPath("$.data.content[0].region.sigunguName").value("수원시 장안구"))
        .andExpect(jsonPath("$.data.content[0].themes[0]").value("로맨틱"))
        .andExpect(jsonPath("$.data.content[0].themes[1]").value("아늑함"))
        .andExpect(jsonPath("$.data.content[0].durationMinutes").value(180))
        .andExpect(jsonPath("$.data.content[0].transport").value("WALKING"))
        .andExpect(jsonPath("$.data.content[0].status").value("ACTIVE"))
        .andExpect(jsonPath("$.data.content[0].visibility").value("PUBLIC"))
        .andExpect(jsonPath("$.data.content[0].placeCount").value(3))
        .andExpect(jsonPath("$.data.content[0].likeCount").value(128))
        .andExpect(jsonPath("$.data.page").value(0))
        .andExpect(jsonPath("$.data.size").value(20))
        .andExpect(jsonPath("$.data.totalElements").value(1))
        .andExpect(jsonPath("$.data.totalPages").value(1));
    verify(courseFacade).findCourses(expectedCommand);
  }

  @Test
  @DisplayName("코스 필터 조회 시 콘셉트가 2개를 초과하면 400과 INVALID_REQUEST를 반환한다")
  void rejectsTooManyThemesOnFindCourses() throws Exception {
    // given

    // when
    ResultActions result = mvc.perform(get("/api/v1/courses").param("themes", "로맨틱", "아늑함", "감성적"));

    // then
    result
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.success").value(false))
        .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    verifyNoInteractions(courseFacade);
  }

  @Test
  @DisplayName("코스 필터 조회 시 지원하지 않는 소요 시간 필터이면 400과 INVALID_REQUEST를 반환한다")
  void rejectsUnsupportedDurationOnFindCourses() throws Exception {
    // given

    // when
    ResultActions result = mvc.perform(get("/api/v1/courses").param("duration", "120"));

    // then
    result
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.success").value(false))
        .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    verifyNoInteractions(courseFacade);
  }

  @Test
  @DisplayName("코스 필터 조회 시 지역 필터 JSON 형식이 잘못되면 400과 INVALID_REGION_PATH를 반환한다")
  void rejectsInvalidRegionsJsonOnFindCourses() throws Exception {
    // given

    // when
    ResultActions result = mvc.perform(get("/api/v1/courses").param("regions", "invalid-json"));

    // then
    result
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.success").value(false))
        .andExpect(jsonPath("$.code").value("INVALID_REGION_PATH"));
    verifyNoInteractions(courseFacade);
  }

  @Test
  @DisplayName("코스 필터 조회 시 끝자리가 0인 시군구 코드가 시도당 3개를 초과하면 400과 EXCEEDED_SIGUNGU_LIMIT을 반환한다")
  void rejectsExceededSigunguLimitOnFindCourses() throws Exception {
    // given

    // when
    ResultActions result =
        mvc.perform(
            get("/api/v1/courses")
                .param(
                    "regions",
                    "[{\"sidoCode\":\"11\",\"sigunguCodes\":[\"680\",\"650\",\"710\",\"110\"]}]"));

    // then
    result
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.success").value(false))
        .andExpect(jsonPath("$.code").value("EXCEEDED_SIGUNGU_LIMIT"));
    verifyNoInteractions(courseFacade);
  }

  @Test
  @DisplayName("인증된 회원의 임시저장 코스 목록을 기본 페이지(0), 크기(20), 정렬(LATEST)로 조회한다")
  void findsDraftCoursesWithDefaultParameters() throws Exception {
    // given
    LocalDateTime createdAt = LocalDateTime.of(2026, 12, 1, 9, 0);
    LocalDateTime updatedAt = LocalDateTime.of(2026, 12, 1, 9, 30);
    LocalDateTime startAt = LocalDateTime.of(2026, 12, 1, 10, 0);
    LocalDateTime endAt = LocalDateTime.of(2026, 12, 1, 14, 0);
    CoursePlaceDetailResult place =
        new CoursePlaceDetailResult(
            101,
            10,
            "블루보틀 삼청",
            "CAFE_DESSERT",
            "서울특별시 종로구 북촌로 5길",
            new BigDecimal("37.58123400"),
            new BigDecimal("126.98123400"),
            "https://example.com/images/place-1.jpg",
            1,
            30);
    DraftCourseCardResult draft =
        new DraftCourseCardResult(
            10,
            CourseStatus.DRAFT,
            2L,
            new RegionSummaryResult("11", "서울특별시", "110", "종로구"),
            CourseTransport.WALKING,
            startAt,
            endAt,
            1,
            List.of(place),
            createdAt,
            updatedAt);
    when(courseFacade.findDraftCourses("member-1", 0, 20, MyCourseSort.LATEST))
        .thenReturn(new PageResult<>(List.of(draft), 0, 20, 1L));

    // when
    ResultActions result =
        mvc.perform(
            get("/api/v1/courses/drafts")
                .principal(new UsernamePasswordAuthenticationToken("member-1", null, List.of())));

    // then
    result
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.success").value(true))
        .andExpect(jsonPath("$.data.content.length()").value(1))
        .andExpect(jsonPath("$.data.content[0].courseId").value(10))
        .andExpect(jsonPath("$.data.content[0].status").value("DRAFT"))
        .andExpect(jsonPath("$.data.content[0].version").value(2))
        .andExpect(jsonPath("$.data.content[0].region.sidoCode").value("11"))
        .andExpect(jsonPath("$.data.content[0].region.sigunguName").value("종로구"))
        .andExpect(jsonPath("$.data.content[0].transport").value("WALKING"))
        .andExpect(jsonPath("$.data.content[0].placeCount").value(1))
        .andExpect(jsonPath("$.data.content[0].places[0].coursePlaceId").value(101))
        .andExpect(jsonPath("$.data.content[0].places[0].stayMinutes").value(30))
        .andExpect(jsonPath("$.data.content[0].title").doesNotExist())
        .andExpect(jsonPath("$.data.content[0].themes").doesNotExist())
        .andExpect(jsonPath("$.data.content[0].courseSummary").doesNotExist())
        .andExpect(jsonPath("$.data.content[0].beforeVisit").doesNotExist())
        .andExpect(jsonPath("$.data.content[0].visibility").doesNotExist())
        .andExpect(jsonPath("$.data.page").value(0))
        .andExpect(jsonPath("$.data.size").value(20))
        .andExpect(jsonPath("$.data.totalElements").value(1))
        .andExpect(jsonPath("$.data.totalPages").value(1));
    verify(courseFacade).findDraftCourses("member-1", 0, 20, MyCourseSort.LATEST);
  }

  @Test
  @DisplayName("임시저장 코스 목록 조회 시 지정한 page, size, sort를 Facade에 그대로 전달한다")
  void findsDraftCoursesWithCustomPaginationAndSort() throws Exception {
    // given
    when(courseFacade.findDraftCourses("member-1", 2, 10, MyCourseSort.OLDEST))
        .thenReturn(new PageResult<>(List.of(), 2, 10, 0L));

    // when
    ResultActions result =
        mvc.perform(
            get("/api/v1/courses/drafts")
                .param("page", "2")
                .param("size", "10")
                .param("sort", "OLDEST")
                .principal(new UsernamePasswordAuthenticationToken("member-1", null, List.of())));

    // then
    result
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.success").value(true))
        .andExpect(jsonPath("$.data.content").isEmpty())
        .andExpect(jsonPath("$.data.page").value(2))
        .andExpect(jsonPath("$.data.size").value(10));
    verify(courseFacade).findDraftCourses("member-1", 2, 10, MyCourseSort.OLDEST);
  }

  @Test
  @DisplayName("임시저장 코스 목록 조회 시 page가 음수이면 400과 INVALID_PAGINATION을 반환한다")
  void rejectsNegativePageOnFindDraftCourses() throws Exception {
    // given
    String negativePage = "-1";

    // when
    ResultActions result =
        mvc.perform(
            get("/api/v1/courses/drafts")
                .param("page", negativePage)
                .principal(new UsernamePasswordAuthenticationToken("member-1", null, List.of())));

    // then
    result
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.success").value(false))
        .andExpect(jsonPath("$.code").value("INVALID_PAGINATION"));
    verifyNoInteractions(courseFacade);
  }

  @Test
  @DisplayName("임시저장 코스 목록 조회 시 size가 0 이하이면 400과 INVALID_PAGINATION을 반환한다")
  void rejectsNonPositiveSizeOnFindDraftCourses() throws Exception {
    // given
    String invalidSize = "0";

    // when
    ResultActions result =
        mvc.perform(
            get("/api/v1/courses/drafts")
                .param("size", invalidSize)
                .principal(new UsernamePasswordAuthenticationToken("member-1", null, List.of())));

    // then
    result
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.success").value(false))
        .andExpect(jsonPath("$.code").value("INVALID_PAGINATION"));
    verifyNoInteractions(courseFacade);
  }

  @Test
  @DisplayName("임시저장 코스 목록 조회 시 지원하지 않는 정렬 기준이면 400과 INVALID_REQUEST를 반환한다")
  void rejectsUnsupportedSortOnFindDraftCourses() throws Exception {
    // given
    String unsupportedSort = "POPULAR";

    // when
    ResultActions result =
        mvc.perform(
            get("/api/v1/courses/drafts")
                .param("sort", unsupportedSort)
                .principal(new UsernamePasswordAuthenticationToken("member-1", null, List.of())));

    // then
    result
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.success").value(false))
        .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    verifyNoInteractions(courseFacade);
  }

  @Test
  @DisplayName("최초 코스 임시저장 요청 시 201 Created와 발급된 courseId, version, 방문 목록을 반환한다")
  void createsDraftCourseOnFirstSave() throws Exception {
    // given
    LocalDateTime savedAt = LocalDateTime.of(2026, 11, 15, 10, 0);
    SaveCourseDraftResult draftResult =
        new SaveCourseDraftResult(
            101,
            true,
            CourseStatus.DRAFT,
            1L,
            null,
            List.of(new SaveCourseDraftPlaceResult(12, 501, 1, 30)),
            savedAt);
    when(courseFacade.saveDraft(eq("member-1"), any(SaveCourseDraftCommand.class)))
        .thenReturn(draftResult);
    String request =
        """
        {
          "places": [
            {
              "placeId": 12,
              "order": 1
            }
          ]
        }
        """;

    // when
    ResultActions result =
        mvc.perform(
            post("/api/v1/courses/drafts")
                .principal(new UsernamePasswordAuthenticationToken("member-1", null, List.of()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(request));

    // then
    result
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.success").value(true))
        .andExpect(jsonPath("$.data.courseId").value(101))
        .andExpect(jsonPath("$.data.status").value("DRAFT"))
        .andExpect(jsonPath("$.data.version").value(1))
        .andExpect(jsonPath("$.data.transport").isEmpty())
        .andExpect(jsonPath("$.data.places.length()").value(1))
        .andExpect(jsonPath("$.data.places[0].placeId").value(12))
        .andExpect(jsonPath("$.data.places[0].coursePlaceId").value(501))
        .andExpect(jsonPath("$.data.places[0].order").value(1))
        .andExpect(jsonPath("$.data.places[0].stayMinutes").value(30))
        .andExpect(jsonPath("$.data.savedAt").exists());
    SaveCourseDraftCommand expected =
        new SaveCourseDraftCommand(
            null,
            false,
            null,
            true,
            List.of(new SaveCourseDraftPlaceCommand(12, null, 1, false, null)),
            false,
            null,
            null);
    verify(courseFacade).saveDraft("member-1", expected);
  }

  @Test
  @DisplayName("기존 임시저장 코스의 이동수단만 변경할 때 places를 생략하면 200 OK를 반환한다")
  void updatesExistingDraftTransportWithoutPlaces() throws Exception {
    // given
    LocalDateTime savedAt = LocalDateTime.of(2026, 11, 15, 10, 5);
    SaveCourseDraftResult draftResult =
        new SaveCourseDraftResult(
            101,
            false,
            CourseStatus.DRAFT,
            2L,
            CourseTransport.WALKING,
            List.of(new SaveCourseDraftPlaceResult(12, 501, 1, 30)),
            savedAt);
    when(courseFacade.saveDraft(eq("member-1"), any(SaveCourseDraftCommand.class)))
        .thenReturn(draftResult);
    String request =
        """
        {
          "courseId": 101,
          "transport": "WALKING"
        }
        """;

    // when
    ResultActions result =
        mvc.perform(
            post("/api/v1/courses/drafts")
                .principal(new UsernamePasswordAuthenticationToken("member-1", null, List.of()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(request));

    // then
    result
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.success").value(true))
        .andExpect(jsonPath("$.data.courseId").value(101))
        .andExpect(jsonPath("$.data.version").value(2))
        .andExpect(jsonPath("$.data.transport").value("WALKING"))
        .andExpect(jsonPath("$.data.places[0].coursePlaceId").value(501));
    SaveCourseDraftCommand expected =
        new SaveCourseDraftCommand(
            101, false, null, false, null, true, CourseTransport.WALKING, null);
    verify(courseFacade).saveDraft("member-1", expected);
  }

  @Test
  @DisplayName("기존 임시저장 갱신 시 places 빈 배열과 conditions null을 전달하면 초기화 명령으로 전달한다")
  void updatesExistingDraftWithEmptyPlacesAndNullConditions() throws Exception {
    // given
    LocalDateTime savedAt = LocalDateTime.of(2026, 11, 15, 10, 10);
    SaveCourseDraftResult draftResult =
        new SaveCourseDraftResult(101, false, CourseStatus.DRAFT, 3L, null, List.of(), savedAt);
    when(courseFacade.saveDraft(eq("member-1"), any(SaveCourseDraftCommand.class)))
        .thenReturn(draftResult);
    String request =
        """
        {
          "courseId": 101,
          "conditions": null,
          "places": [],
          "transport": null
        }
        """;

    // when
    ResultActions result =
        mvc.perform(
            post("/api/v1/courses/drafts")
                .principal(new UsernamePasswordAuthenticationToken("member-1", null, List.of()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(request));

    // then
    result
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.places").isEmpty())
        .andExpect(jsonPath("$.data.transport").isEmpty());
    SaveCourseDraftCommand expected =
        new SaveCourseDraftCommand(101, true, null, true, List.of(), true, null, null);
    verify(courseFacade).saveDraft("member-1", expected);
  }

  @Test
  @DisplayName("임시저장 요청에 places가 명시적 null이면 400과 INVALID_DRAFT_PLACES를 반환한다")
  void rejectsExplicitNullPlacesOnSaveDraft() throws Exception {
    // given
    String request =
        """
        {
          "courseId": 101,
          "places": null
        }
        """;

    // when
    ResultActions result =
        mvc.perform(
            post("/api/v1/courses/drafts")
                .principal(new UsernamePasswordAuthenticationToken("member-1", null, List.of()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(request));

    // then
    result
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.success").value(false))
        .andExpect(jsonPath("$.code").value("INVALID_DRAFT_PLACES"));
    verifyNoInteractions(courseFacade);
  }

  @Test
  @DisplayName("최초 임시저장 요청에 첫 방문이 없으면 400과 INVALID_DRAFT_PLACES를 반환한다")
  void rejectsMissingFirstPlaceOnInitialDraftSave() throws Exception {
    // given
    String request =
        """
        {
          "transport": "CAR"
        }
        """;

    // when
    ResultActions result =
        mvc.perform(
            post("/api/v1/courses/drafts")
                .principal(new UsernamePasswordAuthenticationToken("member-1", null, List.of()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(request));

    // then
    result
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("INVALID_DRAFT_PLACES"));
    verifyNoInteractions(courseFacade);
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "{\"courseId\":101,\"title\":\"임시 제목\"}",
        "{\"courseId\":101,\"themes\":[\"로맨틱\"]}",
        "{\"courseId\":101,\"courseSummary\":\"소개글\"}",
        "{\"courseId\":101,\"beforeVisit\":[\"예약 필수\"]}",
        "{\"courseId\":101,\"visibility\":\"PUBLIC\"}"
      })
  @DisplayName("임시저장 요청에 AI 생성 필드나 공개 범위가 포함되면 400과 UNSUPPORTED_DRAFT_FIELD를 반환한다")
  void rejectsForbiddenFieldsOnSaveDraft(String request) throws Exception {
    // given
    UsernamePasswordAuthenticationToken auth =
        new UsernamePasswordAuthenticationToken("member-1", null, List.of());

    // when
    ResultActions result =
        mvc.perform(
            post("/api/v1/courses/drafts")
                .principal(auth)
                .contentType(MediaType.APPLICATION_JSON)
                .content(request));

    // then
    result
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("UNSUPPORTED_DRAFT_FIELD"));
    verifyNoInteractions(courseFacade);
  }

  @ParameterizedTest
  @ValueSource(ints = {0, 601})
  @DisplayName("임시저장 방문 체류 시간이 1~600분 범위를 벗어나면 400과 INVALID_DRAFT_STAY_MINUTE를 반환한다")
  void rejectsOutOfRangeStayMinutesOnSaveDraft(int invalidStayMinutes) throws Exception {
    // given
    String request =
        """
        {
          "places": [
            {
              "placeId": 12,
              "order": 1,
              "stayMinutes": %d
            }
          ]
        }
        """
            .formatted(invalidStayMinutes);

    // when
    ResultActions result =
        mvc.perform(
            post("/api/v1/courses/drafts")
                .principal(new UsernamePasswordAuthenticationToken("member-1", null, List.of()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(request));

    // then
    result
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("INVALID_DRAFT_STAY_MINUTE"));
    verifyNoInteractions(courseFacade);
  }

  @Test
  @DisplayName("임시저장 방문 순서가 1부터 연속되지 않으면 400과 INVALID_COURSE_PLACE_ORDER를 반환한다")
  void rejectsNonContiguousOrderOnSaveDraft() throws Exception {
    // given
    String request =
        """
        {
          "places": [
            {"placeId": 12, "order": 1, "stayMinutes": 30},
            {"placeId": 34, "order": 3, "stayMinutes": 30}
          ]
        }
        """;

    // when
    ResultActions result =
        mvc.perform(
            post("/api/v1/courses/drafts")
                .principal(new UsernamePasswordAuthenticationToken("member-1", null, List.of()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(request));

    // then
    result
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("INVALID_COURSE_PLACE_ORDER"));
    verifyNoInteractions(courseFacade);
  }

  @Test
  @DisplayName("임시저장 방문 목록에 같은 장소가 3회 이상 포함되면 400과 MAX_PLACE_DUPLICATION_EXCEEDED를 반환한다")
  void rejectsMoreThanTwoDuplicatePlacesOnSaveDraft() throws Exception {
    // given
    String request =
        """
        {
          "places": [
            {"placeId": 12, "order": 1, "stayMinutes": 30},
            {"placeId": 12, "order": 2, "stayMinutes": 45},
            {"placeId": 12, "order": 3, "stayMinutes": 60}
          ]
        }
        """;

    // when
    ResultActions result =
        mvc.perform(
            post("/api/v1/courses/drafts")
                .principal(new UsernamePasswordAuthenticationToken("member-1", null, List.of()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(request));

    // then
    result
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("MAX_PLACE_DUPLICATION_EXCEEDED"));
    verifyNoInteractions(courseFacade);
  }

  @Test
  @DisplayName("임시저장 갱신 시 중복된 coursePlaceId를 전달하면 400과 INVALID_COURSE_PLACE_ID를 반환한다")
  void rejectsDuplicateCoursePlaceIdOnSaveDraft() throws Exception {
    // given
    String request =
        """
        {
          "courseId": 101,
          "places": [
            {"placeId": 12, "coursePlaceId": 501, "order": 1, "stayMinutes": 30},
            {"placeId": 12, "coursePlaceId": 501, "order": 2, "stayMinutes": 45}
          ]
        }
        """;

    // when
    ResultActions result =
        mvc.perform(
            post("/api/v1/courses/drafts")
                .principal(new UsernamePasswordAuthenticationToken("member-1", null, List.of()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(request));

    // then
    result
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("INVALID_COURSE_PLACE_ID"));
    verifyNoInteractions(courseFacade);
  }

  @Test
  @DisplayName("기존 임시저장 코스에 timeEstimate만 별도 전송하면 200 OK와 기존 버전을 반환한다")
  void savesTimeEstimateSeparatelyOnSaveDraft() throws Exception {
    // given
    LocalDateTime calculatedAt = LocalDateTime.of(2026, 11, 15, 10, 5);
    SaveCourseDraftResult draftResult =
        new SaveCourseDraftResult(
            101,
            false,
            CourseStatus.DRAFT,
            2L,
            CourseTransport.WALKING,
            List.of(new SaveCourseDraftPlaceResult(12, 501, 1, 30)),
            calculatedAt);
    when(courseFacade.saveDraft(eq("member-1"), any(SaveCourseDraftCommand.class)))
        .thenReturn(draftResult);
    String request =
        """
        {
          "courseId": 101,
          "timeEstimate": {
            "basedOnVersion": 2,
            "totalTravelMinutes": 25,
            "calculatedAt": "2026-11-15T10:05:00"
          }
        }
        """;

    // when
    ResultActions result =
        mvc.perform(
            post("/api/v1/courses/drafts")
                .principal(new UsernamePasswordAuthenticationToken("member-1", null, List.of()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(request));

    // then
    result
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.success").value(true))
        .andExpect(jsonPath("$.data.courseId").value(101))
        .andExpect(jsonPath("$.data.version").value(2));
    SaveCourseDraftCommand expected =
        new SaveCourseDraftCommand(
            101,
            false,
            null,
            false,
            null,
            false,
            null,
            new SaveCourseDraftTimeEstimateCommand(2L, 25, calculatedAt));
    verify(courseFacade).saveDraft("member-1", expected);
  }

  @Test
  @DisplayName("임시저장 요청에 timeEstimate와 다른 수정 필드를 혼합하면 400과 INVALID_DRAFT_TIME_ESTIMATE를 반환한다")
  void rejectsMixingTimeEstimateWithOtherDraftFields() throws Exception {
    // given
    String request =
        """
        {
          "courseId": 101,
          "transport": "WALKING",
          "timeEstimate": {
            "basedOnVersion": 2,
            "totalTravelMinutes": 25,
            "calculatedAt": "2026-11-15T10:05:00"
          }
        }
        """;

    // when
    ResultActions result =
        mvc.perform(
            post("/api/v1/courses/drafts")
                .principal(new UsernamePasswordAuthenticationToken("member-1", null, List.of()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(request));

    // then
    result
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("INVALID_DRAFT_TIME_ESTIMATE"));
    verifyNoInteractions(courseFacade);
  }

  @Test
  @DisplayName("임시저장 요청에 courseId 없이 timeEstimate를 보내거나 음수 이동시간이면 400을 반환한다")
  void rejectsInvalidTimeEstimatePayloadOnSaveDraft() throws Exception {
    // given
    String request =
        """
        {
          "courseId": 101,
          "timeEstimate": {
            "basedOnVersion": 2,
            "totalTravelMinutes": -5,
            "calculatedAt": "2026-11-15T10:05:00"
          }
        }
        """;

    // when
    ResultActions result =
        mvc.perform(
            post("/api/v1/courses/drafts")
                .principal(new UsernamePasswordAuthenticationToken("member-1", null, List.of()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(request));

    // then
    result
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("INVALID_DRAFT_TIME_ESTIMATE"));
    verifyNoInteractions(courseFacade);
  }

  @Test
  @DisplayName("비회원이 공개 코스의 예상시간을 조회하면 200 OK와 예상시간 스냅샷을 반환한다")
  void returnsCourseEstimatedTimeForAnonymousUser() throws Exception {
    // given
    LocalDateTime calculatedAt = LocalDateTime.of(2026, 11, 15, 10, 5);
    LocalDateTime expiresAt = LocalDateTime.of(2026, 11, 16, 10, 5);
    CourseEstimatedTimeResult expected =
        new CourseEstimatedTimeResult(120, 25, 145, 2L, calculatedAt, expiresAt);
    when(courseFacade.getCourseEstimatedTime(1, null)).thenReturn(expected);

    // when
    ResultActions result = mvc.perform(get("/api/v1/courses/1/estimated-time"));

    // then
    result
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.success").value(true))
        .andExpect(jsonPath("$.data.totalStayMinutes").value(120))
        .andExpect(jsonPath("$.data.totalTravelMinutes").value(25))
        .andExpect(jsonPath("$.data.estimatedTotalMinutes").value(145))
        .andExpect(jsonPath("$.data.basedOnVersion").value(2))
        .andExpect(jsonPath("$.data.calculatedAt").value("2026-11-15T10:05:00"))
        .andExpect(jsonPath("$.data.expiresAt").value("2026-11-16T10:05:00"));
    verify(courseFacade).getCourseEstimatedTime(1, null);
  }

  @Test
  @DisplayName("작성자가 이동시간 미저장 코스의 예상시간을 조회하면 null 필드를 포함해 200 OK를 반환한다")
  void returnsCourseEstimatedTimeWithNullFieldsForAuthor() throws Exception {
    // given
    CourseEstimatedTimeResult expected =
        new CourseEstimatedTimeResult(90, null, null, 1L, null, null);
    when(courseFacade.getCourseEstimatedTime(10, "member-1")).thenReturn(expected);

    // when
    ResultActions result =
        mvc.perform(
            get("/api/v1/courses/10/estimated-time")
                .principal(new UsernamePasswordAuthenticationToken("member-1", null, List.of())));

    // then
    result
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.success").value(true))
        .andExpect(jsonPath("$.data.totalStayMinutes").value(90))
        .andExpect(jsonPath("$.data.totalTravelMinutes").isEmpty())
        .andExpect(jsonPath("$.data.estimatedTotalMinutes").isEmpty())
        .andExpect(jsonPath("$.data.basedOnVersion").value(1))
        .andExpect(jsonPath("$.data.calculatedAt").isEmpty())
        .andExpect(jsonPath("$.data.expiresAt").isEmpty());
    verify(courseFacade).getCourseEstimatedTime(10, "member-1");
  }

  @Test
  @DisplayName("예상시간 조회 대상 코스가 없거나 권한이 없으면 404와 COURSE_NOT_FOUND를 반환한다")
  void returnsNotFoundWhenCourseEstimatedTimeIsNotAccessible() throws Exception {
    // given
    when(courseFacade.getCourseEstimatedTime(999, null))
        .thenThrow(new CourseException(CourseErrorCode.NOT_FOUND));

    // when
    ResultActions result = mvc.perform(get("/api/v1/courses/999/estimated-time"));

    // then
    result
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.success").value(false))
        .andExpect(jsonPath("$.code").value("COURSE_NOT_FOUND"));
  }

  @Test
  @DisplayName("임시저장 코스를 최종 확정하면 200 OK와 ACTIVE 상태 및 생성된 코스 소개 정보를 반환한다")
  void confirmsCourseSuccessfully() throws Exception {
    // given
    LocalDateTime confirmedAt = LocalDateTime.of(2026, 11, 15, 10, 30);
    ConfirmCourseResult confirmResult =
        new ConfirmCourseResult(
            101,
            "성수 카페 외 1곳 코스",
            List.of("로맨틱", "감성적"),
            "성수 카페 -> 서울숲 순서로 둘러보는 데이트 코스입니다.",
            CourseStatus.ACTIVE,
            CourseVisibility.PUBLIC,
            confirmedAt,
            List.of("주말 방문 전 예약을 확인하세요."));
    ConfirmCourseCommand expectedCommand =
        new ConfirmCourseCommand(
            101, List.of(501, 502), CourseTransport.WALKING, CourseVisibility.PUBLIC);
    when(courseFacade.confirmCourse("member-1", expectedCommand)).thenReturn(confirmResult);
    String request =
        """
        {
          "coursePlaceIds": [501, 502],
          "transport": "WALKING",
          "visibility": "PUBLIC"
        }
        """;

    // when
    ResultActions result =
        mvc.perform(
            post("/api/v1/courses/101/confirm")
                .principal(new UsernamePasswordAuthenticationToken("member-1", null, List.of()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(request));

    // then
    result
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.success").value(true))
        .andExpect(jsonPath("$.data.courseId").value(101))
        .andExpect(jsonPath("$.data.title").value("성수 카페 외 1곳 코스"))
        .andExpect(jsonPath("$.data.themes[0]").value("로맨틱"))
        .andExpect(jsonPath("$.data.themes[1]").value("감성적"))
        .andExpect(jsonPath("$.data.courseSummary").value("성수 카페 -> 서울숲 순서로 둘러보는 데이트 코스입니다."))
        .andExpect(jsonPath("$.data.status").value("ACTIVE"))
        .andExpect(jsonPath("$.data.visibility").value("PUBLIC"))
        .andExpect(jsonPath("$.data.confirmedAt").value("2026-11-15T10:30:00"))
        .andExpect(jsonPath("$.data.beforeVisit[0]").value("주말 방문 전 예약을 확인하세요."));
    verify(courseFacade).confirmCourse("member-1", expectedCommand);
  }

  @Test
  @DisplayName("코스 최종 확정 시 coursePlaceIds가 2개 미만이면 400과 INVALID_CONFIRM_PLACES를 반환한다")
  void rejectsConfirmWithFewerThanTwoCoursePlaceIds() throws Exception {
    // given
    String request =
        """
        {
          "coursePlaceIds": [501],
          "transport": "WALKING",
          "visibility": "PUBLIC"
        }
        """;

    // when
    ResultActions result =
        mvc.perform(
            post("/api/v1/courses/101/confirm")
                .principal(new UsernamePasswordAuthenticationToken("member-1", null, List.of()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(request));

    // then
    result
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("INVALID_CONFIRM_PLACES"));
    verifyNoInteractions(courseFacade);
  }

  @Test
  @DisplayName("코스 최종 확정 시 coursePlaceIds에 중복 식별자가 있으면 400과 INVALID_COURSE_PLACE_ID를 반환한다")
  void rejectsConfirmWithDuplicateCoursePlaceIds() throws Exception {
    // given
    String request =
        """
        {
          "coursePlaceIds": [501, 501],
          "transport": "WALKING",
          "visibility": "PUBLIC"
        }
        """;

    // when
    ResultActions result =
        mvc.perform(
            post("/api/v1/courses/101/confirm")
                .principal(new UsernamePasswordAuthenticationToken("member-1", null, List.of()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(request));

    // then
    result
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("INVALID_COURSE_PLACE_ID"));
    verifyNoInteractions(courseFacade);
  }

  @Test
  @DisplayName("코스 최종 확정 시 visibility가 누락되면 400과 COURSE_VISIBILITY_REQUIRED를 반환한다")
  void rejectsConfirmWithoutVisibility() throws Exception {
    // given
    String request =
        """
        {
          "coursePlaceIds": [501, 502],
          "transport": "WALKING"
        }
        """;

    // when
    ResultActions result =
        mvc.perform(
            post("/api/v1/courses/101/confirm")
                .principal(new UsernamePasswordAuthenticationToken("member-1", null, List.of()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(request));

    // then
    result
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COURSE_VISIBILITY_REQUIRED"));
    verifyNoInteractions(courseFacade);
  }

  @Test
  @DisplayName("코스 최종 확정 시 transport가 누락되면 400과 COURSE_TRANSPORT_REQUIRED를 반환한다")
  void rejectsConfirmWithoutTransport() throws Exception {
    // given
    String request =
        """
        {
          "coursePlaceIds": [501, 502],
          "visibility": "PUBLIC"
        }
        """;

    // when
    ResultActions result =
        mvc.perform(
            post("/api/v1/courses/101/confirm")
                .principal(new UsernamePasswordAuthenticationToken("member-1", null, List.of()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(request));

    // then
    result
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COURSE_TRANSPORT_REQUIRED"));
    verifyNoInteractions(courseFacade);
  }

  @Test
  @DisplayName("이미 확정된 코스를 다시 확정하려 하면 409와 COURSE_ALREADY_CONFIRMED를 반환한다")
  void returnsConflictWhenCourseAlreadyConfirmed() throws Exception {
    // given
    when(courseFacade.confirmCourse(eq("member-1"), any(ConfirmCourseCommand.class)))
        .thenThrow(new CourseException(CourseErrorCode.ALREADY_CONFIRMED));
    String request =
        """
        {
          "coursePlaceIds": [501, 502],
          "transport": "WALKING",
          "visibility": "PUBLIC"
        }
        """;

    // when
    ResultActions result =
        mvc.perform(
            post("/api/v1/courses/101/confirm")
                .principal(new UsernamePasswordAuthenticationToken("member-1", null, List.of()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(request));

    // then
    result
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.success").value(false))
        .andExpect(jsonPath("$.code").value("COURSE_ALREADY_CONFIRMED"));
  }
}
