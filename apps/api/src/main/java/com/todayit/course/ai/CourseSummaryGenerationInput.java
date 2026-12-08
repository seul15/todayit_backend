package com.todayit.course.ai;

import com.todayit.course.entity.CourseTransport;
import java.util.List;

/**
 * 코스 확정 시 AI 소개 생성기에 전달되는 입력 모델입니다.
 *
 * @param courseId 코스 식별자
 * @param transport 저장된 이동수단
 * @param visits 방문 순서대로 정렬된 장소 목록
 * @param allowedThemes 서버에서 허용하는 콘셉트 이름 목록
 */
public record CourseSummaryGenerationInput(
    int courseId,
    CourseTransport transport,
    List<CourseSummaryVisitInput> visits,
    List<String> allowedThemes) {

  /**
   * 방문 목록과 허용 콘셉트 목록을 방어적으로 복사합니다.
   *
   * @param courseId 코스 식별자
   * @param transport 저장된 이동수단
   * @param visits 방문 순서대로 정렬된 장소 목록
   * @param allowedThemes 서버에서 허용하는 콘셉트 이름 목록
   */
  public CourseSummaryGenerationInput {
    visits = visits == null ? List.of() : List.copyOf(visits);
    allowedThemes = allowedThemes == null ? List.of() : List.copyOf(allowedThemes);
  }
}
