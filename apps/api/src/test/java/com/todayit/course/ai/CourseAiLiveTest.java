package com.todayit.course.ai;

import static org.assertj.core.api.Assertions.assertThat;

import com.todayit.course.entity.CourseTransport;
import com.todayit.course.entity.Theme;
import com.todayit.course.repository.CourseRepository;
import com.todayit.place.entity.Category;
import com.todayit.recommendation.ai.CourseSummaryGenerationInput;
import com.todayit.recommendation.ai.CourseSummaryGenerationResult;
import com.todayit.recommendation.ai.CourseSummaryGenerationService;
import com.todayit.recommendation.ai.CourseSummaryVisitInput;
import com.todayit.recommendation.client.external.CourseSummarySourceReader;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

/** 명시적으로 활성화한 경우에만 가상 자료로 실제 AI 모델에 요청합니다. */
@SpringBootTest
@ActiveProfiles("test")
@EnabledIfEnvironmentVariable(named = "AI_LIVE_TEST", matches = "true")
class CourseAiLiveTest {

  private static final Logger LOG = LoggerFactory.getLogger(CourseAiLiveTest.class);

  @Autowired private CourseSummaryGenerationService service;
  @Autowired private CourseRepository courseRepository;

  @ParameterizedTest(name = "{0}")
  @MethodSource("courseInputs")
  @DisplayName("다양한 방문 자료로 실제 AI 코스 소개를 생성하고 검증한다")
  void generatesCourseSummaryFromLiveModel(
      String scenario,
      int courseId,
      CourseTransport transport,
      List<CourseSummaryVisitInput> visits,
      List<String> expectedConditions,
      int minimumConditionCount) {
    // given
    List<String> allowedThemes =
        courseRepository.findAllThemes().stream().map(Theme::getName).toList();
    assertThat(allowedThemes).isNotEmpty();
    CourseSummaryGenerationInput input =
        new CourseSummaryGenerationInput(courseId, transport.name(), visits, allowedThemes);
    List<String> candidates =
        visits.stream()
            .flatMap(visit -> visit.beforeVisitCandidates().stream())
            .distinct()
            .toList();

    assertThat(candidates).containsAll(expectedConditions);
    LOG.info("SCENARIO: {}", scenario);
    LOG.info("INPUT: {}", input);

    // when
    CourseSummaryGenerationResult result = service.generate(input);

    // then
    LOG.info("TITLE: {}", result.title());
    LOG.info("THEMES: {}", result.themes());
    LOG.info("SUMMARY: {}", result.courseSummary());
    LOG.info("SUMMARY_LENGTH: {}", result.courseSummary().length());
    LOG.info("BEFORE_VISIT: {}", result.beforeVisit());

    assertThat(result.title()).isNotBlank().hasSizeLessThanOrEqualTo(40);
    assertThat(result.courseSummary()).isNotBlank().hasSizeLessThanOrEqualTo(350);
    assertThat(result.themes())
        .hasSizeLessThanOrEqualTo(2)
        .doesNotHaveDuplicates()
        .isSubsetOf(allowedThemes);
    assertThat(result.beforeVisit())
        .hasSizeBetween(minimumConditionCount, 5)
        .doesNotHaveDuplicates()
        .isSubsetOf(candidates)
        .containsAll(expectedConditions);
    assertThat(result.beforeVisit())
        .allSatisfy(condition -> assertThat(condition).isNotBlank().hasSizeLessThanOrEqualTo(100));
    if (candidates.isEmpty()) {
      assertThat(result.beforeVisit()).isEmpty();
    }
  }

  private static Stream<Arguments> courseInputs() {
    String cafe =
        """
            {"overview":"직접 로스팅한 원두를 사용하는 카페입니다.",
             "firstmenu":"핸드드립 커피","treatmenu":"카페라테, 치즈케이크"}
            """;
    String restaurant =
        """
            {"overview":"제철 식재료를 사용해 식사를 제공하는 음식점입니다.",
             "firstmenu":"버섯 크림 파스타","treatmenu":"토마토 파스타, 리소토, 샐러드",
             "restdatefood":"매주 화요일"}
            """;
    return Stream.of(
        Arguments.of(
            "01 - Exhibition, Cafe, Restaurant",
            101,
            CourseTransport.WALKING,
            List.of(
                visit(
                    501,
                    10,
                    "서울 전시 공간",
                    Category.EXHIBITION_MUSEUM,
                    "서울특별시 종로구 율곡로 30",
                    1,
                    90,
                    """
                                    {"overview":"현대 회화와 사진 작품을 전시하는 공간입니다.",
                                     "restdateculture":"매주 월요일",
                                     "usetimeculture":"10:00~18:00 (입장 마감 17:30)","usefee":"무료"}
                                    """),
                visit(502, 20, "종로 카페거리", Category.CAFE_DESSERT, "서울특별시 종로구 인사동길 10", 2, 60, cafe),
                visit(503, 30, "오늘의 식당", Category.RESTAURANT, "서울특별시 종로구 종로 1", 3, 90, restaurant)),
            List.of(
                "서울 전시 공간: 휴무 - 매주 월요일",
                "서울 전시 공간: 이용시간 - 10:00~18:00 (입장 마감 17:30)",
                "오늘의 식당: 휴무 - 매주 화요일"),
            3),
        Arguments.of(
            "02 - Workshop, Cafe, Nature",
            102,
            CourseTransport.PUBLIC_TRANSPORT,
            List.of(
                visit(
                    601,
                    40,
                    "도예 원데이 클래스",
                    Category.EXPERIENCE,
                    "서울특별시 종로구 창덕궁길 50",
                    1,
                    120,
                    """
                                    {"overview":"직접 흙을 빚어 컵과 접시를 만드는 도자기 체험 공간입니다.",
                                     "expguide":"컵과 접시 제작 체험. 사전 예약이 필수입니다. 제작한 작품은 소성 과정을 거쳐 3주 후 수령합니다.",
                                     "expagerange":"만 12세 이상"}
                                    """),
                visit(602, 20, "종로 카페거리", Category.CAFE_DESSERT, "서울특별시 종로구 인사동길 10", 2, 45, cafe),
                visit(
                    603,
                    50,
                    "북악산 산책로",
                    Category.NATURE_WALK,
                    "서울특별시 종로구 북악산로 70",
                    3,
                    90,
                    """
                                    {"overview":"숲길을 따라 자연 경관을 감상할 수 있는 산책로입니다."}
                                    """)),
            List.of(
                "도예 원데이 클래스: 체험 연령 - 만 12세 이상",
                "도예 원데이 클래스: 예약 안내 - 사전 예약이 필수입니다.",
                "도예 원데이 클래스: 작품 수령 - 제작한 작품은 소성 과정을 거쳐 3주 후 수령합니다."),
            3),
        Arguments.of(
            "03 - Missing Source Data",
            103,
            CourseTransport.WALKING,
            List.of(
                visit(701, 60, "인사동 소품 상점", Category.SHOPPING, "서울특별시 종로구 인사동길 80", 1, null),
                visit(702, 70, "종로 공연장", Category.PERFORMANCE, "서울특별시 종로구 새문안로 40", 2, null),
                visit(703, 80, "남산 전망대", Category.LANDMARK_VIEW, "서울특별시 중구 남산공원길 90", 3, null)),
            List.of(),
            0),
        Arguments.of(
            "04 - Repeated Visit",
            104,
            CourseTransport.WALKING,
            List.of(
                visit(801, 20, "종로 카페거리", Category.CAFE_DESSERT, "서울특별시 종로구 인사동길 10", 1, 45, cafe),
                visit(
                    802,
                    90,
                    "도심 미술관",
                    Category.EXHIBITION_MUSEUM,
                    "서울특별시 중구 을지로 100",
                    2,
                    90,
                    """
                                    {"overview":"현대 가구와 시각 디자인 작품을 전시하는 미술관입니다.",
                                     "restdateculture":"매주 월요일","usetimeculture":"10:00~18:00"}
                                    """),
                visit(803, 20, "종로 카페거리", Category.CAFE_DESSERT, "서울특별시 종로구 인사동길 10", 3, 30, cafe)),
            List.of("도심 미술관: 휴무 - 매주 월요일"),
            1),
        Arguments.of(
            "05 - Five Places",
            105,
            CourseTransport.CAR,
            List.of(
                visit(
                    901,
                    100,
                    "도심 스포츠 센터",
                    Category.PLAY_LEISURE,
                    "서울특별시 종로구 종로 60",
                    1,
                    90,
                    """
                                    {"overview":"실내 클라이밍 체험 시설입니다.",
                                     "expagerangeleports":"만 14세 이상","usetimeleports":"10:00~20:00",
                                     "reservation":"사전 예약 필수"}
                                    """),
                visit(902, 30, "오늘의 식당", Category.RESTAURANT, "서울특별시 종로구 종로 1", 2, 90, restaurant),
                visit(
                    903,
                    60,
                    "인사동 소품 상점",
                    Category.SHOPPING,
                    "서울특별시 종로구 인사동길 80",
                    3,
                    40,
                    """
                                    {"overview":"수공예 소품과 생활용품을 판매하는 상점입니다.",
                                     "restdateshopping":"매주 수요일"}
                                    """),
                visit(
                    904,
                    80,
                    "남산 전망대",
                    Category.LANDMARK_VIEW,
                    "서울특별시 중구 남산공원길 90",
                    4,
                    60,
                    """
                                    {"overview":"서울 도심의 전경을 감상할 수 있는 전망 시설입니다.",
                                     "usetime":"10:00~21:00"}
                                    """),
                visit(
                    905,
                    70,
                    "종로 공연장",
                    Category.PERFORMANCE,
                    "서울특별시 종로구 새문안로 40",
                    5,
                    120,
                    """
                                    {"overview":"연극과 뮤지컬 공연이 진행되는 공연장입니다. 공연 관람을 위해 사전 예매가 필수입니다.",
                                     "restdateculture":"매주 월요일"}
                                    """)),
            List.of("도심 스포츠 센터: 예약 안내 - 사전 예약 필수", "종로 공연장: 예약 안내 - 공연 관람을 위해 사전 예매가 필수입니다."),
            5));
  }

  private static CourseSummaryVisitInput visit(
      int coursePlaceId,
      int placeId,
      String name,
      Category category,
      String address,
      int order,
      Integer stayMinutes,
      String... rawSourceJson) {
    List<String> rawSources =
        Stream.of(rawSourceJson)
            .map(raw -> "{\"provider\":\"TOUR_API\",\"payload\":{\"intro\":[" + raw + "]}}")
            .toList();
    return new CourseSummaryVisitInput(
        coursePlaceId,
        placeId,
        name,
        category.name(),
        address,
        order,
        stayMinutes,
        CourseSummarySourceReader.summaries(rawSources),
        CourseSummarySourceReader.conditions(name, rawSources));
  }
}
