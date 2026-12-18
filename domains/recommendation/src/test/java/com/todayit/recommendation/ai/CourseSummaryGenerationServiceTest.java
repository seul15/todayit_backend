package com.todayit.recommendation.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class CourseSummaryGenerationServiceTest {

  private static final String CONDITION = "박물관: 휴무 - 월요일";
  private static final CourseSummaryGenerationInput INPUT =
      new CourseSummaryGenerationInput(
          101,
          "WALKING",
          List.of(
              new CourseSummaryVisitInput(
                  501,
                  10,
                  "박물관",
                  "EXHIBITION_MUSEUM",
                  "서울",
                  1,
                  null,
                  List.of(),
                  List.of(CONDITION)),
              new CourseSummaryVisitInput(
                  502, 20, "카페", "CAFE_DESSERT", "서울", 2, null, List.of(), List.of()),
              new CourseSummaryVisitInput(
                  503,
                  10,
                  "박물관",
                  "EXHIBITION_MUSEUM",
                  "서울",
                  3,
                  null,
                  List.of(),
                  List.of(CONDITION))),
          List.of("감성적", "여유로움"));
  private static final CourseSummaryGenerationResult VALID =
      new CourseSummaryGenerationResult(
          "문화와 휴식",
          List.of("감성적"),
          "박물관에서 시작해 보세요. 이어 카페를 방문해 보세요. 다시 박물관에서 마무리해 보세요.",
          List.of(CONDITION));

  @Test
  @DisplayName("방문 순서와 원천 근거가 일치하면 생성 결과를 반환한다")
  void acceptsValidResult() {
    // given
    CourseSummaryGenerationService service = new CourseSummaryGenerationService(input -> VALID);

    // when
    CourseSummaryGenerationResult result = service.generate(INPUT);

    // then
    assertEquals(VALID, result);
  }

  @Test
  @DisplayName("형식 오류 후 한 번 다시 생성한다")
  void retriesInvalidResultOnce() {
    // given
    AtomicInteger calls = new AtomicInteger();
    CourseSummaryGenerationService service =
        new CourseSummaryGenerationService(input -> calls.incrementAndGet() == 1 ? null : VALID);

    // when
    CourseSummaryGenerationResult result = service.generate(INPUT);

    // then
    assertEquals(VALID, result);
    assertEquals(2, calls.get());
  }

  @Test
  @DisplayName("재방문 누락, 미등록 콘셉트, 근거 없는 유의사항, 글자수 초과를 거부한다")
  void rejectsInvalidResults() {
    // given
    List<CourseSummaryGenerationResult> invalidResults =
        List.of(
            new CourseSummaryGenerationResult(
                VALID.title(), VALID.themes(), "박물관을 보세요. 카페를 방문하세요. 마무리하세요.", List.of()),
            new CourseSummaryGenerationResult(
                VALID.title(), List.of("미등록"), VALID.courseSummary(), List.of()),
            new CourseSummaryGenerationResult(
                VALID.title(), VALID.themes(), VALID.courseSummary(), List.of("카페: 예약 필수")),
            new CourseSummaryGenerationResult(
                "가".repeat(41), VALID.themes(), VALID.courseSummary(), List.of()),
            new CourseSummaryGenerationResult(
                VALID.title(), List.of("감성적", "감성적"), VALID.courseSummary(), List.of()),
            new CourseSummaryGenerationResult(
                VALID.title(), VALID.themes(), "박물관과 카페를 방문하고 박물관에 갑니다.", List.of()),
            new CourseSummaryGenerationResult(
                VALID.title(), VALID.themes(), VALID.courseSummary() + "가".repeat(350), List.of()),
            new CourseSummaryGenerationResult(
                VALID.title(),
                VALID.themes(),
                VALID.courseSummary(),
                List.of(CONDITION, CONDITION)));

    // when & then
    for (CourseSummaryGenerationResult invalid : invalidResults) {
      CourseSummaryGenerationService service = new CourseSummaryGenerationService(input -> invalid);
      assertThrows(IllegalStateException.class, () -> service.generate(INPUT));
    }
  }

  @Test
  @DisplayName("외부 호출 오류는 재시도하지 않는다")
  void doesNotRetryProviderFailure() {
    // given
    AtomicInteger calls = new AtomicInteger();
    CourseSummaryGenerationService service =
        new CourseSummaryGenerationService(
            input -> {
              calls.incrementAndGet();
              throw new IllegalStateException("timeout");
            });

    // when & then
    assertThrows(IllegalStateException.class, () -> service.generate(INPUT));
    assertEquals(1, calls.get());
  }

  @Test
  @DisplayName("두 번째 생성 결과도 유효하지 않으면 실패한다")
  void rejectsSecondInvalidResult() {
    // given
    AtomicInteger calls = new AtomicInteger();
    CourseSummaryGenerationService service =
        new CourseSummaryGenerationService(
            input -> {
              calls.incrementAndGet();
              return null;
            });

    // when & then
    assertThrows(IllegalStateException.class, () -> service.generate(INPUT));
    assertEquals(2, calls.get());
  }

  @Test
  @DisplayName("우선 방문 조건을 누락한 결과는 다시 생성한다")
  void retriesWhenPriorityConditionIsMissing() {
    // given
    AtomicInteger calls = new AtomicInteger();
    CourseSummaryGenerationResult incomplete =
        new CourseSummaryGenerationResult(
            VALID.title(), VALID.themes(), VALID.courseSummary(), List.of());
    CourseSummaryGenerationService service =
        new CourseSummaryGenerationService(
            input -> calls.incrementAndGet() == 1 ? incomplete : VALID);

    // when
    CourseSummaryGenerationResult result = service.generate(INPUT);

    // then
    assertEquals(VALID, result);
    assertEquals(2, calls.get());
  }

  @Test
  @DisplayName("우선 조건이 다섯 개를 넘으면 우선 조건 다섯 개를 선택한다")
  void requiresFivePriorityConditions() {
    // given
    List<String> conditions =
        List.of(
            "박물관: 휴무 - 월요일",
            "박물관: 예약 안내 - 사전 예약 필수",
            "박물관: 입장 제한 - 입장 마감 17시",
            "박물관: 체험 연령 - 만 12세 이상",
            "박물관: 필수 준비물 - 신분증 지참 필수",
            "박물관: 작품 수령 - 3주 후 수령",
            "박물관: 이용시간 - 10:00~18:00");
    CourseSummaryGenerationInput input =
        new CourseSummaryGenerationInput(
            101,
            "WALKING",
            List.of(
                new CourseSummaryVisitInput(
                    501, 10, "박물관", "EXHIBITION_MUSEUM", "서울", 1, null, List.of(), conditions),
                new CourseSummaryVisitInput(
                    502, 20, "카페", "CAFE_DESSERT", "서울", 2, null, List.of(), List.of()),
                new CourseSummaryVisitInput(
                    503, 10, "박물관", "EXHIBITION_MUSEUM", "서울", 3, null, List.of(), conditions)),
            INPUT.allowedThemes());
    CourseSummaryGenerationResult incomplete =
        new CourseSummaryGenerationResult(
            VALID.title(),
            VALID.themes(),
            VALID.courseSummary(),
            List.of(
                conditions.get(0),
                conditions.get(1),
                conditions.get(2),
                conditions.get(3),
                conditions.get(6)));
    CourseSummaryGenerationResult complete =
        new CourseSummaryGenerationResult(
            VALID.title(), VALID.themes(), VALID.courseSummary(), conditions.subList(0, 5));

    // when
    CourseSummaryGenerationService invalidService =
        new CourseSummaryGenerationService(ignored -> incomplete);
    CourseSummaryGenerationService validService =
        new CourseSummaryGenerationService(ignored -> complete);

    // then
    assertThrows(IllegalStateException.class, () -> invalidService.generate(input));
    assertEquals(complete, validService.generate(input));
  }

  @Test
  @DisplayName("소개글에 줄바꿈이 포함되면 생성 결과를 거부한다")
  void rejectsLineBreak() {
    // given
    CourseSummaryGenerationResult invalid =
        new CourseSummaryGenerationResult(
            VALID.title(),
            VALID.themes(),
            VALID.courseSummary().replace(". ", ".\n"),
            VALID.beforeVisit());
    CourseSummaryGenerationService service = new CourseSummaryGenerationService(input -> invalid);

    // when & then
    assertThrows(IllegalStateException.class, () -> service.generate(INPUT));
  }

  @Test
  @DisplayName("입장마감에 공백이 없어도 우선 방문 조건으로 검증한다")
  void requiresEntryDeadlineWithoutSpace() {
    // given
    String condition = "박물관: 이용시간 - 10:00~18:00 (입장마감 17:00)";
    CourseSummaryGenerationInput input =
        new CourseSummaryGenerationInput(
            INPUT.courseId(),
            INPUT.transport(),
            INPUT.visits().stream()
                .map(
                    visit ->
                        new CourseSummaryVisitInput(
                            visit.coursePlaceId(),
                            visit.placeId(),
                            visit.name(),
                            visit.category(),
                            visit.address(),
                            visit.order(),
                            visit.stayMinutes(),
                            visit.sources(),
                            visit.name().equals("박물관") ? List.of(condition) : List.of()))
                .toList(),
            INPUT.allowedThemes());
    CourseSummaryGenerationResult incomplete =
        new CourseSummaryGenerationResult(
            VALID.title(), VALID.themes(), VALID.courseSummary(), List.of());
    CourseSummaryGenerationResult complete =
        new CourseSummaryGenerationResult(
            VALID.title(), VALID.themes(), VALID.courseSummary(), List.of(condition));
    CourseSummaryGenerationService invalidService =
        new CourseSummaryGenerationService(ignored -> incomplete);
    CourseSummaryGenerationService validService =
        new CourseSummaryGenerationService(ignored -> complete);

    // when & then
    assertThrows(IllegalStateException.class, () -> invalidService.generate(input));
    assertEquals(complete, validService.generate(input));
  }

  @Test
  @DisplayName("마침표가 아닌 문장 종결 부호를 사용하면 생성 결과를 거부한다")
  void rejectsNonPeriodSentenceEndings() {
    // given
    List<String> summaries =
        List.of(
            VALID.courseSummary().replaceFirst("\\.", "?"),
            VALID.courseSummary().replaceFirst("\\.", "!"),
            VALID.courseSummary().substring(0, VALID.courseSummary().length() - 1) + "!");

    // when & then
    for (String summary : summaries) {
      CourseSummaryGenerationResult invalid =
          new CourseSummaryGenerationResult(
              VALID.title(), VALID.themes(), summary, VALID.beforeVisit());
      CourseSummaryGenerationService service = new CourseSummaryGenerationService(input -> invalid);
      assertThrows(IllegalStateException.class, () -> service.generate(INPUT));
    }
  }

  @Test
  @DisplayName("정확한 장소명 안의 문장부호는 문장 수와 종결 부호 검증에서 제외한다")
  void ignoresPunctuationInsideExactVisitNames() {
    // given
    CourseSummaryGenerationInput input =
        new CourseSummaryGenerationInput(
            101,
            "WALKING",
            List.of(
                new CourseSummaryVisitInput(
                    501, 10, "와! 체험관", "EXPERIENCE", "서울", 1, null, List.of(), List.of()),
                new CourseSummaryVisitInput(
                    502, 20, "No. 1 카페? 라운지", "CAFE_DESSERT", "서울", 2, null, List.of(), List.of())),
            INPUT.allowedThemes());
    CourseSummaryGenerationResult valid =
        new CourseSummaryGenerationResult(
            "체험과 휴식",
            List.of("감성적"),
            "와! 체험관을 둘러봅니다. No. 1 카페? 라운지에서 커피를 즐깁니다. 대화를 나눕니다.",
            List.of());
    CourseSummaryGenerationService service = new CourseSummaryGenerationService(ignored -> valid);

    // when & then
    assertEquals(valid, service.generate(input));
    for (String summary :
        List.of(
            "와! 체험관을 둘러봅니다. No. 1 카페? 라운지에서 커피를 즐깁니다.",
            valid.courseSummary().replace("둘러봅니다.", "둘러봅니다!"),
            valid.courseSummary().replace("대화를 나눕니다.", "대화를 나눕니다?"))) {
      CourseSummaryGenerationResult invalid =
          new CourseSummaryGenerationResult(valid.title(), valid.themes(), summary, List.of());
      CourseSummaryGenerationService invalidService =
          new CourseSummaryGenerationService(ignored -> invalid);
      assertThrows(IllegalStateException.class, () -> invalidService.generate(input));
    }
  }

  @Test
  @DisplayName("장소명 끝의 마침표가 소개글의 마지막 마침표인 경우를 허용한다")
  void acceptsPlaceNameEndingWithFinalPeriod() {
    // given
    CourseSummaryGenerationInput input =
        new CourseSummaryGenerationInput(
            101,
            "WALKING",
            List.of(
                new CourseSummaryVisitInput(
                    501, 10, "박물관", "EXHIBITION_MUSEUM", "서울", 1, null, List.of(), List.of()),
                new CourseSummaryVisitInput(
                    502, 20, "No. 1 카페.", "CAFE_DESSERT", "서울", 2, null, List.of(), List.of())),
            INPUT.allowedThemes());
    CourseSummaryGenerationResult valid =
        new CourseSummaryGenerationResult(
            "문화와 휴식", List.of("감성적"), "박물관을 둘러봅니다. 산책하며 대화를 나눕니다. 마지막 방문지는 No. 1 카페.", List.of());
    CourseSummaryGenerationService service = new CourseSummaryGenerationService(ignored -> valid);

    // when & then
    assertEquals(valid, service.generate(input));
  }

  @Test
  @DisplayName("입장 마감이 없다는 이용시간은 필수 우선 조건으로 요구하지 않는다")
  void treatsNoEntryDeadlineAsOptionalHours() {
    // given
    for (String condition :
        List.of("박물관: 이용시간 - 10:00~18:00 (입장 마감 없음)", "박물관: 이용시간 - 10:00~18:00 (입장마감은 없습니다.)")) {
      CourseSummaryGenerationInput input =
          new CourseSummaryGenerationInput(
              INPUT.courseId(),
              INPUT.transport(),
              INPUT.visits().stream()
                  .map(
                      visit ->
                          new CourseSummaryVisitInput(
                              visit.coursePlaceId(),
                              visit.placeId(),
                              visit.name(),
                              visit.category(),
                              visit.address(),
                              visit.order(),
                              visit.stayMinutes(),
                              visit.sources(),
                              visit.name().equals("박물관") ? List.of(condition) : List.of()))
                  .toList(),
              INPUT.allowedThemes());
      CourseSummaryGenerationResult withoutHours =
          new CourseSummaryGenerationResult(
              VALID.title(), VALID.themes(), VALID.courseSummary(), List.of());
      CourseSummaryGenerationResult withHours =
          new CourseSummaryGenerationResult(
              VALID.title(), VALID.themes(), VALID.courseSummary(), List.of(condition));
      CourseSummaryGenerationService withoutHoursService =
          new CourseSummaryGenerationService(ignored -> withoutHours);
      CourseSummaryGenerationService withHoursService =
          new CourseSummaryGenerationService(ignored -> withHours);

      // when & then
      assertEquals(withoutHours, withoutHoursService.generate(input));
      assertEquals(withHours, withHoursService.generate(input));
    }
  }
}
