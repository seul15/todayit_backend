package com.todayit.course.service.model;

import com.todayit.course.entity.CourseStatus;
import com.todayit.course.entity.CourseVisibility;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 코스 최종 확정 결과를 담는 서비스 결과 모델입니다.
 *
 * @param courseId 확정된 코스 식별자
 * @param title 생성 및 저장된 코스 제목
 * @param themes 선택 및 저장된 콘셉트 이름 목록 (최대 2개)
 * @param courseSummary 생성 및 저장된 코스 소개글
 * @param status 확정 후 코스 상태 (ACTIVE)
 * @param visibility 설정된 공개 범위 (PUBLIC 또는 PRIVATE)
 * @param confirmedAt 확정 및 저장 완료 시각
 * @param beforeVisit 방문 전 유의사항 목록 (최대 5개, 없으면 빈 목록)
 */
public record ConfirmCourseResult(
    int courseId,
    String title,
    List<String> themes,
    String courseSummary,
    CourseStatus status,
    CourseVisibility visibility,
    LocalDateTime confirmedAt,
    List<String> beforeVisit) {

  /**
   * 콘셉트 목록과 방문 전 유의사항 목록을 방어적으로 복사합니다.
   *
   * @param courseId 확정된 코스 식별자
   * @param title 생성 및 저장된 코스 제목
   * @param themes 선택 및 저장된 콘셉트 이름 목록
   * @param courseSummary 생성 및 저장된 코스 소개글
   * @param status 확정 후 코스 상태
   * @param visibility 설정된 공개 범위
   * @param confirmedAt 확정 및 저장 완료 시각
   * @param beforeVisit 방문 전 유의사항 목록
   */
  public ConfirmCourseResult {
    themes = themes == null ? List.of() : List.copyOf(themes);
    beforeVisit = beforeVisit == null ? List.of() : List.copyOf(beforeVisit);
  }
}
