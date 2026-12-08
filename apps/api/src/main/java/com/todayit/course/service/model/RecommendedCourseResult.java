package com.todayit.course.service.model;

import com.todayit.course.entity.CourseTransport;
import com.todayit.region.service.model.RegionSummaryResult;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 추천 코스 카드입니다.
 *
 * @param courseId 코스 식별자
 * @param title 저장된 코스 제목
 * @param courseSummary 저장된 소개글
 * @param places 방문 순서대로 정렬된 장소 요약 목록, 없으면 빈 목록
 * @param region 코스의 지역 요약
 * @param themes 저장된 콘셉트 이름
 * @param durationMinutes 저장된 총 예상시간(분, 미만료), 미확인·만료 시 null
 * @param transport 이동수단
 * @param placeCount 방문 수
 * @param likeCount 좋아요 수
 * @param createdAt 생성 일시
 * @param updatedAt 최근 공개 시각, 미확인 시 null
 */
public record RecommendedCourseResult(
    int courseId,
    String title,
    String courseSummary,
    List<CourseCardPlaceResult> places,
    RegionSummaryResult region,
    List<String> themes,
    Integer durationMinutes,
    CourseTransport transport,
    int placeCount,
    long likeCount,
    LocalDateTime createdAt,
    LocalDateTime updatedAt) {
  /** 장소 요약 목록과 콘셉트를 방어적으로 복사합니다. */
  public RecommendedCourseResult {
    places = places == null ? List.of() : List.copyOf(places);
    themes = themes == null ? List.of() : List.copyOf(themes);
  }
}
