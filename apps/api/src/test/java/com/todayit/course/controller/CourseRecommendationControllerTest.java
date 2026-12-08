package com.todayit.course.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.todayit.common.exception.BusinessException;
import com.todayit.common.exception.GlobalExceptionHandler;
import com.todayit.course.entity.CourseTransport;
import com.todayit.course.service.CourseFacade;
import com.todayit.course.service.CourseRecommendationFacade;
import com.todayit.course.service.command.CourseRecommendationCommand;
import com.todayit.course.service.model.CourseCardPlaceResult;
import com.todayit.course.service.model.RecommendedCourseResult;
import com.todayit.member.exception.MemberErrorCode;
import com.todayit.region.service.model.RegionSummaryResult;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

@ExtendWith(MockitoExtension.class)
class CourseRecommendationControllerTest {
  @Mock private CourseRecommendationFacade facade;
  @Mock private CourseFacade courseFacade;
  private MockMvc mvc;

  @BeforeEach
  void setUp() {
    mvc =
        MockMvcBuilders.standaloneSetup(new CourseController(courseFacade, facade))
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();
  }

  @Test
  @DisplayName("반복 전달된 themes 쿼리 파라미터를 바인딩하고 인증된 회원 기준으로 추천 코스를 조회한다")
  void bindsRepeatedThemesAndUsesAuthenticatedMember() throws Exception {
    // given
    LocalDateTime createdAt = LocalDateTime.of(2026, 11, 20, 10, 0);
    LocalDateTime updatedAt = LocalDateTime.of(2026, 11, 20, 12, 0);
    RecommendedCourseResult card =
        new RecommendedCourseResult(
            1,
            "성수 갤러리 데이",
            "성수동 전시와 카페를 함께 즐기는 코스입니다.",
            List.of(
                new CourseCardPlaceResult(
                    1,
                    10,
                    "블루엘리펀트 스페이스 성수",
                    "EXHIBITION_MUSEUM",
                    "https://example.com/place-1.jpg")),
            new RegionSummaryResult("11", "서울특별시", "200", "성동구"),
            List.of("감성적"),
            180,
            CourseTransport.WALKING,
            1,
            12L,
            createdAt,
            updatedAt);
    when(facade.recommend(eq("member"), any())).thenReturn(List.of(card));

    // when
    ResultActions result =
        mvc.perform(
            get("/api/v1/courses/recommendations")
                .principal(new UsernamePasswordAuthenticationToken("member", null))
                .param("region", "11110")
                .param("themes", "감성적", "조용함")
                .param("transport", "WALKING")
                .param("durationMinutes", "120"));

    // then
    result
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.success").value(true))
        .andExpect(jsonPath("$.data.courses[0].courseId").value(1))
        .andExpect(jsonPath("$.data.courses[0].places[0].order").value(1))
        .andExpect(jsonPath("$.data.courses[0].places[0].name").value("블루엘리펀트 스페이스 성수"))
        .andExpect(jsonPath("$.data.courses[0].places[0].category").value("EXHIBITION_MUSEUM"))
        .andExpect(
            jsonPath("$.data.courses[0].places[0].imageUrl")
                .value("https://example.com/place-1.jpg"))
        .andExpect(jsonPath("$.data.courses[0].durationMinutes").value(180))
        .andExpect(jsonPath("$.data.courses[0].createdAt").exists());
    verify(facade)
        .recommend(
            "member",
            new CourseRecommendationCommand(
                "11110", List.of("감성적", "조용함"), 120, CourseTransport.WALKING));
  }

  @Test
  @DisplayName("유효하지 않은 추천 조회 조건이면 파사드 호출 전에 400 Bad Request를 반환한다")
  void rejectsInvalidQueryBeforeCallingFacade() throws Exception {
    // given
    UsernamePasswordAuthenticationToken principal =
        new UsernamePasswordAuthenticationToken("member", null);

    // when
    ResultActions result =
        mvc.perform(
            get("/api/v1/courses/recommendations")
                .principal(principal)
                .param("durationMinutes", "0"));

    // then
    result
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("INVALID_REQUEST"))
        .andExpect(jsonPath("$.message").value("예상시간 상한은 양수이어야 합니다."));
    verifyNoInteractions(facade);
  }

  @Test
  @DisplayName("추천 요청 회원을 찾을 수 없으면 404 Not Found를 반환한다")
  void returnsMemberNotFoundError() throws Exception {
    // given
    when(facade.recommend(eq("member"), any()))
        .thenThrow(new BusinessException(MemberErrorCode.MEMBER_NOT_FOUND));

    // when
    ResultActions result =
        mvc.perform(
            get("/api/v1/courses/recommendations")
                .principal(new UsernamePasswordAuthenticationToken("member", null)));

    // then
    result
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("MEMBER_NOT_FOUND"))
        .andExpect(jsonPath("$.message").value("회원을 찾을 수 없습니다."));
  }
}
