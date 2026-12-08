package com.todayit.course.ai;

/**
 * 코스 최종 확정 시 제목, 콘셉트, 소개글 및 방문 전 유의사항을 생성하는 확장 인터페이스입니다.
 *
 * <p>외부 AI 제공자 연동 구현체를 Spring 빈으로 등록하면 기본 폴백 구현체 대신 자동으로 사용됩니다.
 */
public interface CourseSummaryGenerator {

  /**
   * 확정 대상 코스의 방문 정보와 허용 콘셉트 목록을 바탕으로 코스 소개 정보를 생성합니다.
   *
   * @param input 코스 방문 정보 및 허용 콘셉트 입력
   * @return 생성된 제목, 콘셉트, 소개글, 방문 전 유의사항
   */
  CourseSummaryGenerationResult generate(CourseSummaryGenerationInput input);
}
