package com.todayit.course.ai;

import java.util.List;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 외부 AI 생성기가 연결되기 전까지 기본 코스 제목과 소개글을 생성하는 폴백 구현체입니다.
 *
 * <p>원천 근거가 없는 방문 전 유의사항이나 임의 콘셉트는 추측하지 않고 빈 목록으로 반환합니다.
 */
public class FallbackCourseSummaryGenerator implements CourseSummaryGenerator {

  private static final Logger LOG = LoggerFactory.getLogger(FallbackCourseSummaryGenerator.class);
  private static final int MAX_TITLE_LENGTH = 40;
  private static final int MAX_SUMMARY_LENGTH = 350;
  private static final String DEFAULT_TITLE = "데이트 코스";
  private static final String DEFAULT_SUMMARY = "선택한 장소를 순서대로 둘러보는 데이트 코스입니다.";

  private final CourseAiProperties properties;

  /**
   * 환경별 AI 연동 설정을 주입받습니다.
   *
   * @param properties 코스 AI 연동 환경 설정
   */
  public FallbackCourseSummaryGenerator(CourseAiProperties properties) {
    this.properties = properties;
  }

  /** {@inheritDoc} */
  @Override
  public CourseSummaryGenerationResult generate(CourseSummaryGenerationInput input) {
    List<String> placeNames =
        input.visits().stream()
            .map(CourseSummaryVisitInput::name)
            .filter(name -> name != null && !name.isBlank())
            .map(String::strip)
            .toList();

    String title = buildTitle(placeNames);
    String summary = buildSummary(placeNames);

    LOG.info(
        "기본 폴백 코스 소개 생성 완료: courseId={}, provider={}, model={}, visitCount={}",
        input.courseId(),
        properties.provider(),
        properties.model(),
        input.visits().size());
    return new CourseSummaryGenerationResult(title, List.of(), summary, List.of());
  }

  private String buildTitle(List<String> placeNames) {
    if (placeNames.isEmpty()) {
      return DEFAULT_TITLE;
    }
    String first = placeNames.getFirst();
    String candidate =
        placeNames.size() == 1 ? first + " 코스" : first + " 외 " + (placeNames.size() - 1) + "곳 코스";
    return truncate(candidate, MAX_TITLE_LENGTH);
  }

  private String buildSummary(List<String> placeNames) {
    if (placeNames.isEmpty()) {
      return DEFAULT_SUMMARY;
    }
    String joined = placeNames.stream().collect(Collectors.joining(" -> "));
    String candidate = joined + " 순서로 둘러보는 데이트 코스입니다.";
    return truncate(candidate, MAX_SUMMARY_LENGTH);
  }

  private String truncate(String value, int maxLength) {
    if (value.length() <= maxLength) {
      return value;
    }
    return value.substring(0, maxLength).stripTrailing();
  }
}
