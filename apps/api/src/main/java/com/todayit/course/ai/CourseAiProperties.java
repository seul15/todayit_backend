package com.todayit.course.ai;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * 코스 확정 AI 소개 생성 연동에 사용하는 환경별 설정입니다.
 *
 * @param provider AI 제공자 식별자 (예: openai, anthropic, gemini)
 * @param model 사용할 AI 모델명
 * @param apiKey AI 제공자 API 키
 * @param timeout 외부 AI 호출 제한 시간
 */
@ConfigurationProperties("todayit.ai.course-summary")
public record CourseAiProperties(
    String provider, String model, String apiKey, @DefaultValue("30s") Duration timeout) {

  /**
   * API 키가 로그에 노출되지 않도록 마스킹된 문자열을 반환합니다.
   *
   * @return 인증 정보를 숨긴 설정 문자열
   */
  @Override
  public String toString() {
    return "CourseAiProperties[provider="
        + provider
        + ", model="
        + model
        + ", apiKey=REDACTED, timeout="
        + timeout
        + "]";
  }
}
