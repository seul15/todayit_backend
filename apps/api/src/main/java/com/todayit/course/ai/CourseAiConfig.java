package com.todayit.course.ai;

import com.todayit.recommendation.ai.CourseSummaryGenerationService;
import com.todayit.recommendation.ai.CourseSummaryGenerator;
import com.todayit.recommendation.client.external.SpringAiCourseSummaryGenerator;
import java.time.Duration;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Fallback;
import tools.jackson.core.StreamReadFeature;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

/** 코스 확정 AI 연동 빈을 구성합니다. */
@Configuration
@EnableConfigurationProperties(CourseAiProperties.class)
public class CourseAiConfig {

  /**
   * Spring AI 모델이 설정되면 외부 코스 소개 생성기를 등록합니다.
   *
   * @param models 설정된 Spring AI 모델
   * @param properties 코스 AI 설정
   * @return 코스 소개 생성기
   * @throws IllegalArgumentException 코스 AI 설정값이 유효하지 않은 경우
   */
  @Bean
  @Fallback
  public CourseSummaryGenerator courseSummaryGenerator(
      ObjectProvider<ChatModel> models, CourseAiProperties properties) {
    ChatModel model = models.getIfAvailable();
    if (model == null) {
      return input -> {
        throw new IllegalStateException("코스 소개 AI 모델이 설정되지 않았습니다.");
      };
    }
    if (properties.timeout().isZero()
        || properties.timeout().isNegative()
        || properties.timeout().compareTo(Duration.ofMinutes(2)) > 0) {
      throw new IllegalArgumentException("코스 AI 호출 제한 시간은 0초 초과, 2분 이하여야 합니다.");
    }
    return new SpringAiCourseSummaryGenerator(
        model,
        JsonMapper.builder()
            .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .build());
  }

  /**
   * 생성기와 생성 결과 검증을 조합한 서비스를 등록합니다.
   *
   * @param generator 코스 소개 생성기
   * @return 코스 소개 생성 및 검증 서비스
   */
  @Bean
  public CourseSummaryGenerationService courseSummaryGenerationService(
      CourseSummaryGenerator generator) {
    return new CourseSummaryGenerationService(generator);
  }
}
