package com.todayit.course.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.todayit.recommendation.ai.CourseSummaryGenerationInput;
import com.todayit.recommendation.ai.CourseSummaryGenerationResult;
import com.todayit.recommendation.ai.CourseSummaryGenerator;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

class CourseAiConfigTest {

  private final ApplicationContextRunner contextRunner =
      new ApplicationContextRunner()
          .withUserConfiguration(CourseAiConfig.class, GeneratorConsumerConfig.class);

  @Test
  @DisplayName("외부 생성기 빈이 없으면 생성 요청이 실패한다")
  void failsGenerationWhenNoProviderBeanExists() {
    // given
    AtomicReference<CourseSummaryGenerator> injected = new AtomicReference<>();

    // when
    contextRunner.run(
        context -> injected.set(context.getBean(GeneratorConsumer.class).generator()));

    // then
    assertThatThrownBy(() -> injected.get().generate(null))
        .isInstanceOf(IllegalStateException.class);
  }

  @Test
  @DisplayName("외부 생성기 빈이 CourseAiConfig 이후에 등록되어도 충돌 없이 외부 생성기가 단일 주입된다")
  void injectsCustomProviderWithoutConflictRegardlessOfLoadOrder() {
    // given
    ApplicationContextRunner runner =
        contextRunner.withUserConfiguration(CustomCourseSummaryGeneratorConfig.class);
    AtomicReference<CourseSummaryGenerator> injected = new AtomicReference<>();

    // when
    runner.run(context -> injected.set(context.getBean(GeneratorConsumer.class).generator()));

    // then
    assertThat(injected.get()).isInstanceOf(CustomCourseSummaryGenerator.class);
  }

  @Configuration(proxyBeanMethods = false)
  static class GeneratorConsumerConfig {

    @Bean
    GeneratorConsumer generatorConsumer(CourseSummaryGenerator courseSummaryGenerator) {
      return new GeneratorConsumer(courseSummaryGenerator);
    }
  }

  @Configuration(proxyBeanMethods = false)
  static class CustomCourseSummaryGeneratorConfig {

    @Bean
    CourseSummaryGenerator customCourseSummaryGenerator() {
      return new CustomCourseSummaryGenerator();
    }
  }

  record GeneratorConsumer(CourseSummaryGenerator generator) {}

  static class CustomCourseSummaryGenerator implements CourseSummaryGenerator {

    @Override
    public CourseSummaryGenerationResult generate(CourseSummaryGenerationInput input) {
      return new CourseSummaryGenerationResult("커스텀 제목", List.of(), "커스텀 소개", List.of());
    }
  }
}
