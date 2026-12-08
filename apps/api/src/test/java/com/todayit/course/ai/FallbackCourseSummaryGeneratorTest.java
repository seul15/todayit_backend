package com.todayit.course.ai;

import static org.assertj.core.api.Assertions.assertThat;

import com.todayit.course.entity.CourseTransport;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class FallbackCourseSummaryGeneratorTest {

  @Test
  @DisplayName("방문 장소 목록으로부터 40자 이내 제목과 350자 이내 소개글을 생성하고 콘셉트·유의사항은 빈 목록으로 반환한다")
  void generatesTitleAndSummaryWithinLimits() {
    // given
    CourseAiProperties properties =
        new CourseAiProperties("openai", "gpt-4o-mini", "secret-key", Duration.ofSeconds(30));
    FallbackCourseSummaryGenerator generator = new FallbackCourseSummaryGenerator(properties);
    CourseSummaryGenerationInput input =
        new CourseSummaryGenerationInput(
            101,
            CourseTransport.WALKING,
            List.of(
                new CourseSummaryVisitInput(501, 10, "성수 카페", "CAFE", "서울 성동구", 1, 60),
                new CourseSummaryVisitInput(502, 20, "서울숲", "PARK", "서울 성동구", 2, 90)),
            List.of("로맨틱", "감성적"));

    // when
    CourseSummaryGenerationResult result = generator.generate(input);

    // then
    assertThat(result.title()).isEqualTo("성수 카페 외 1곳 코스");
    assertThat(result.title().length()).isLessThanOrEqualTo(40);
    assertThat(result.themes()).isEmpty();
    assertThat(result.courseSummary()).isEqualTo("성수 카페 -> 서울숲 순서로 둘러보는 데이트 코스입니다.");
    assertThat(result.courseSummary().length()).isLessThanOrEqualTo(350);
    assertThat(result.beforeVisit()).isEmpty();
  }

  @Test
  @DisplayName("장소명이 매우 길어도 제목은 40자, 소개글은 350자 이하로 잘라 반환한다")
  void truncatesOverlyLongTitleAndSummary() {
    // given
    CourseAiProperties properties = new CourseAiProperties("", "", "", Duration.ofSeconds(30));
    FallbackCourseSummaryGenerator generator = new FallbackCourseSummaryGenerator(properties);
    String longPlaceName = "아주긴장소이름".repeat(30);
    CourseSummaryGenerationInput input =
        new CourseSummaryGenerationInput(
            102,
            CourseTransport.CAR,
            List.of(
                new CourseSummaryVisitInput(601, 1, longPlaceName, "CAFE", "서울", 1, 30),
                new CourseSummaryVisitInput(602, 2, longPlaceName, "PARK", "서울", 2, 30)),
            List.of());

    // when
    CourseSummaryGenerationResult result = generator.generate(input);

    // then
    assertThat(result.title()).isNotBlank();
    assertThat(result.title().length()).isLessThanOrEqualTo(40);
    assertThat(result.courseSummary()).isNotBlank();
    assertThat(result.courseSummary().length()).isLessThanOrEqualTo(350);
  }

  @Test
  @DisplayName("유효한 장소명이 없으면 기본 제목과 기본 소개글을 반환한다")
  void returnsDefaultTextWhenPlaceNamesAreBlank() {
    // given
    CourseAiProperties properties = new CourseAiProperties("", "", "", Duration.ofSeconds(30));
    FallbackCourseSummaryGenerator generator = new FallbackCourseSummaryGenerator(properties);
    CourseSummaryGenerationInput input =
        new CourseSummaryGenerationInput(
            103,
            CourseTransport.PUBLIC_TRANSPORT,
            List.of(
                new CourseSummaryVisitInput(701, 1, "  ", "CAFE", "서울", 1, null),
                new CourseSummaryVisitInput(702, 2, "", "PARK", "서울", 2, null)),
            List.of());

    // when
    CourseSummaryGenerationResult result = generator.generate(input);

    // then
    assertThat(result.title()).isEqualTo("데이트 코스");
    assertThat(result.courseSummary()).isEqualTo("선택한 장소를 순서대로 둘러보는 데이트 코스입니다.");
    assertThat(result.themes()).isEmpty();
    assertThat(result.beforeVisit()).isEmpty();
  }

  @Test
  @DisplayName("CourseAiProperties의 toString은 apiKey 값을 노출하지 않고 마스킹한다")
  void redactsApiKeyInToString() {
    // given
    CourseAiProperties properties =
        new CourseAiProperties("openai", "gpt-4o-mini", "sk-super-secret", Duration.ofSeconds(30));

    // when
    String rendered = properties.toString();

    // then
    assertThat(rendered).doesNotContain("sk-super-secret");
    assertThat(rendered).contains("apiKey=REDACTED");
    assertThat(rendered).contains("provider=openai");
    assertThat(rendered).contains("model=gpt-4o-mini");
  }
}
