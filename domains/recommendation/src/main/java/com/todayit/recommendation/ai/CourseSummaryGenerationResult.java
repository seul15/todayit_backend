package com.todayit.recommendation.ai;

import java.util.List;

/**
 * 코스 확정 시 AI 소개 생성기가 반환하는 결과 모델입니다.
 *
 * @param title 생성된 코스 제목 (1~40자)
 * @param themes 허용 콘셉트 내에서 선택된 콘셉트 이름 목록 (최대 2개)
 * @param courseSummary 생성된 코스 소개글 (1~350자)
 * @param beforeVisit 방문 전 유의사항 목록 (최대 5개, 각 100자 이내, 없으면 빈 목록)
 */
public record CourseSummaryGenerationResult(
    String title, List<String> themes, String courseSummary, List<String> beforeVisit) {

  /**
   * 콘셉트 목록과 방문 전 유의사항 목록을 방어적으로 복사합니다.
   *
   * @param title 생성된 코스 제목
   * @param themes 선택된 콘셉트 이름 목록
   * @param courseSummary 생성된 코스 소개글
   * @param beforeVisit 방문 전 유의사항 목록
   */
  public CourseSummaryGenerationResult {
    themes = themes == null ? List.of() : List.copyOf(themes);
    beforeVisit = beforeVisit == null ? List.of() : List.copyOf(beforeVisit);
  }
}
