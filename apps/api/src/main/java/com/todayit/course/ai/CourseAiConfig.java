package com.todayit.course.ai;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Fallback;

/** 코스 확정 AI 연동 설정과 기본 폴백 생성기 빈을 구성합니다. */
@Configuration
@EnableConfigurationProperties(CourseAiProperties.class)
public class CourseAiConfig {

  /**
   * 별도 AI 구현체 빈이 없을 때 주입되는 기본 폴백 코스 소개 생성기를 등록합니다.
   *
   * @param properties 코스 AI 연동 환경 설정
   * @return 기본 폴백 코스 소개 생성기
   */
  @Bean
  @Fallback
  public CourseSummaryGenerator fallbackCourseSummaryGenerator(CourseAiProperties properties) {
    return new FallbackCourseSummaryGenerator(properties);
  }
}
