package com.todayit.recommendation.client.external;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class CourseSummarySourceReaderTest {

  @Test
  @DisplayName("원천 운영 조건은 보존하고 예약 방식은 필수 조건으로 취급하지 않는다")
  void extractsOnlyExplicitConditions() {
    // given
    List<String> sources =
        List.of(
            """
                    [{"overview":"전시를 소개합니다.","spendtime":"90분"}]
                    """,
            """
                    [{"restdateculture":"월요일","reservationfood":"전화예약","parkingculture":"가능"}]
                    """);

    // when
    List<String> result = CourseSummarySourceReader.conditions("박물관", sources);

    // then
    assertThat(result).containsExactly("박물관: 휴무 - 월요일");
    assertThat(CourseSummarySourceReader.summaries(sources))
        .containsExactly("TOUR_API overview: 전시를 소개합니다.");
  }

  @Test
  @DisplayName("원천 정보가 없으면 유의사항 후보가 없다")
  void returnsEmptyWithoutSources() {
    assertThat(CourseSummarySourceReader.conditions("카페", List.of())).isEmpty();
  }

  @Test
  @DisplayName("예매 필수와 작품 수령 기간을 방문 조건으로 추출한다")
  void extractsBookingAndPickup() {
    // given
    List<String> sources =
        List.of(
            """
                    {"provider":"TOUR_API","payload":{"intro":[{
                      "expguide":"제작한 작품은 소성 과정을 거쳐 3주 후 수령합니다."
                    }],"common":[{
                      "overview":"공연 관람을 위해 사전 예매가 필수입니다."
                    }]}}
                    """);

    // when
    List<String> result = CourseSummarySourceReader.conditions("체험 공간", sources);

    // then
    assertThat(result)
        .containsExactlyInAnyOrder(
            "체험 공간: 예약 안내 - 공연 관람을 위해 사전 예매가 필수입니다.",
            "체험 공간: 작품 수령 - 제작한 작품은 소성 과정을 거쳐 3주 후 수령합니다.");
  }

  @Test
  @DisplayName("예매 가능 및 예약 불필요는 필수 조건으로 추출하지 않는다")
  void excludesOptionalBooking() {
    // given
    List<String> sources =
        List.of(
            """
                    [{"overview":"사전 예매가 가능합니다. 예약 필수는 아닙니다."}]
                    """);

    // when
    List<String> result = CourseSummarySourceReader.conditions("공연장", sources);

    // then
    assertThat(result).isEmpty();
  }

  @Test
  @DisplayName("문화시설과 레드테이블의 실제 수집 필드를 읽는다")
  void readsCollectedProviderFields() {
    // given
    List<String> sources =
        List.of(
            """
                    {"provider":"CULTURE","payload":{"detail":{"culCont":"전시 공간입니다."}}}
                    """,
            """
                    {"provider":"REDTABLE","payload":{
                      "basic":{"RSTR_INTRCN_CONT":"한식 음식점입니다."},
                      "operations":{"RESTDY_INFO_CN":"매주 월요일","BSNS_TM_CN":"11:00~20:00",
                                    "RSRV_MTHD_NM":"전화예약"}
                    }}
                    """);

    // when
    List<String> summaries = CourseSummarySourceReader.summaries(sources);
    List<String> conditions = CourseSummarySourceReader.conditions("장소", sources);

    // then
    assertThat(summaries)
        .containsExactly("CULTURE culCont: 전시 공간입니다.", "REDTABLE RSTR_INTRCN_CONT: 한식 음식점입니다.");
    assertThat(conditions).containsExactlyInAnyOrder("장소: 휴무 - 매주 월요일", "장소: 이용시간 - 11:00~20:00");
  }

  @Test
  @DisplayName("서로 다른 휴무 정보는 임의로 확정하지 않는다")
  void excludesConflictingClosedDays() {
    // given
    List<String> sources =
        List.of(
            """
                    {"provider":"TOUR_API","payload":{"intro":[{"restdatefood":"월요일"}]}}
                    """,
            """
                    {"provider":"REDTABLE","payload":{"operations":{"RESTDY_INFO_CN":"화요일"}}}
                    """);

    // when
    List<String> result = CourseSummarySourceReader.conditions("식당", sources);

    // then
    assertThat(result).isEmpty();
  }

  @Test
  @DisplayName("구조화된 휴무와 설명문이 충돌하면 휴무 후보를 제외한다")
  void excludesConflictingDescription() {
    // given
    List<String> sources =
        List.of("[{\"restdateculture\":\"매주 월요일\",\"overview\":\"매주 화요일은 휴관합니다.\"}]");

    // when
    List<String> result = CourseSummarySourceReader.conditions("박물관", sources);

    // then
    assertThat(result).isEmpty();
  }

  @Test
  @DisplayName("설명문에 예약 불필요가 명시되면 충돌하는 필수 예약을 제외한다")
  void excludesConflictingReservation() {
    // given
    List<String> sources = List.of("[{\"reservation\":\"사전 예약 필수\",\"overview\":\"예약은 불필요합니다.\"}]");

    // when
    List<String> result = CourseSummarySourceReader.conditions("공방", sources);

    // then
    assertThat(result).isEmpty();
  }

  @Test
  @DisplayName("같은 예약 조건은 한 번만 반환하고 복합 조건은 함께 추출한다")
  void extractsMultipleConditions() {
    // given
    List<String> sources =
        List.of(
            """
            [{"reservation":"사전 예약 필수",
              "overview":"사전 예약이 필수이며 만 12세 이상만 체험할 수 있습니다."}]
            """);

    // when
    List<String> result = CourseSummarySourceReader.conditions("공방", sources);

    // then
    assertThat(result)
        .containsExactlyInAnyOrder("공방: 예약 안내 - 사전 예약 필수", "공방: 체험 연령 - 만 12세 이상만 체험할 수 있습니다.");
  }

  @Test
  @DisplayName("잘못된 JSON을 제외하고 정상 원천의 요금을 보존한다")
  void skipsInvalidSourceAndPreservesFee() {
    // given
    List<String> sources = List.of("{", "[{\"usefee\":\"성인 5000원\"}]");

    // when
    List<String> result = CourseSummarySourceReader.conditions("박물관", sources);

    // then
    assertThat(result).containsExactly("박물관: 입장요금 - 성인 5000원");
  }

  @Test
  @DisplayName("연령 제한이 없다는 안내가 필수 예약 조건을 제거하지 않는다")
  void preservesRequiredReservationWithUnrelatedOptionalCondition() {
    // given
    List<String> sources =
        List.of(
            """
            [{"reservation":"사전 예약 필수",
              "overview":"사전 예약이 필수이며 연령 제한 없음."}]
            """);

    // when
    List<String> result = CourseSummarySourceReader.conditions("공방", sources);

    // then
    assertThat(result).containsExactly("공방: 예약 안내 - 사전 예약 필수");
  }

  @Test
  @DisplayName("예약 가능과 다른 필수 조건을 예약 필수로 오인하지 않는다")
  void doesNotTreatOtherRequiredConditionAsReservation() {
    // given
    List<String> sources = List.of("[{\"reservation\":\"예약 가능, 신분증 지참 필수\"}]");

    // when
    List<String> result = CourseSummarySourceReader.conditions("공방", sources);

    // then
    assertThat(result).isEmpty();
  }

  @Test
  @DisplayName("조건부 예약과 예약 필요 여부 안내는 필수 예약으로 분류하지 않는다")
  void excludesConditionalAndUnclearReservation() {
    // given
    List<String> sources =
        List.of("[{\"reservation\":\"예약 필요 시 전화 문의\"}]", "[{\"reservationfood\":\"예약 필수 여부 확인\"}]");

    // when & then
    for (String source : sources) {
      assertThat(CourseSummarySourceReader.conditions("공방", List.of(source))).isEmpty();
    }
  }

  @Test
  @DisplayName("예약의 필요 또는 의무를 부정하는 표현은 필수 조건으로 취급하지 않는다")
  void excludesNegatedReservationWithQualifier() {
    // given
    List<String> sources =
        List.of(
            "[{\"reservation\":\"예약이 꼭 필요하지 않습니다.\"}]", "[{\"reservation\":\"예약이 의무는 아닙니다.\"}]");

    // when & then
    for (String source : sources) {
      assertThat(CourseSummarySourceReader.conditions("공방", List.of(source))).isEmpty();
    }
  }

  @Test
  @DisplayName("동일한 휴무일의 설명문 표현은 구조화된 휴무 정보와 충돌하지 않는다")
  void preservesEquivalentClosedDay() {
    // given
    List<String> sources =
        List.of(
            """
            [{"restdateculture":"매주 월요일",
              "overview":"매주 월요일은 휴관합니다."}]
            """,
            "[{\"RESTDY_INFO_CN\":\"매주 월요일 휴무\"}]");

    // when
    List<String> singleSourceResult =
        CourseSummarySourceReader.conditions("박물관", List.of(sources.getFirst()));
    List<String> multipleSourceResult = CourseSummarySourceReader.conditions("박물관", sources);

    // then
    assertThat(singleSourceResult).containsExactly("박물관: 휴무 - 매주 월요일");
    assertThat(multipleSourceResult).containsExactly("박물관: 휴무 - 매주 월요일");
  }

  @Test
  @DisplayName("휴무일의 표현 차이가 있어도 실제로 다른 요일이면 후보를 제외한다")
  void excludesConflictingClosedDayWithEquivalentDescription() {
    // given
    List<String> sources =
        List.of(
            """
            [{"restdateculture":"매주 월요일",
              "overview":"매주 월요일은 휴관합니다."}]
            """,
            "[{\"RESTDY_INFO_CN\":\"매주 화요일 휴무\"}]");

    // when
    List<String> result = CourseSummarySourceReader.conditions("박물관", sources);

    // then
    assertThat(result).isEmpty();
  }

  @Test
  @DisplayName("예약 전용 필드의 필수 여부와 명시적인 사전 예약제 안내를 추출한다")
  void extractsExplicitReservationFlagsAndExclusiveBooking() {
    // given
    List<String> cases =
        List.of(
            """
            {"reservation":"필수"}
            """,
            """
            {"overview":"100% 사전 예약제로 운영합니다."}
            """,
            """
            {"reservation":"필수","overview":"100% 사전 예약제로 운영합니다."}
            """,
            """
            [{"reservation":"필수"},{"reservationfood":"의무"}]
            """,
            """
            [{"reservation":"필수"},{"reservationfood":"사전 예약 필수"}]
            """);
    List<String> expected =
        List.of(
            "공방: 예약 안내 - 필수",
            "공방: 예약 안내 - 100% 사전 예약제로 운영합니다.",
            "공방: 예약 안내 - 100% 사전 예약제로 운영합니다.",
            "공방: 예약 안내 - 필수",
            "공방: 예약 안내 - 사전 예약 필수");

    // when & then
    for (int index = 0; index < cases.size(); index++) {
      assertThat(CourseSummarySourceReader.conditions("공방", List.of(cases.get(index))))
          .containsExactly(expected.get(index));
    }
  }

  @Test
  @DisplayName("일반 설명의 필수 단어와 예약제 부정 및 필수 여부 충돌은 제외한다")
  void excludesAmbiguousAndContradictoryReservationFlags() {
    // given
    List<String> sources =
        List.of(
            """
            {"overview":"필수."}
            """,
            """
            {"overview":"100% 사전 예약제가 아닙니다."}
            """,
            """
            [{"reservation":"필수"},{"reservationfood":"불필요"}]
            """,
            """
            {"reservation":"필수","overview":"100% 사전 예약제가 아닙니다."}
            """,
            """
            {"reservation":"필수","overview":"100% 사전 예약제로 운영하지 않습니다."}
            """);

    // when & then
    for (String source : sources) {
      assertThat(CourseSummarySourceReader.conditions("공방", List.of(source))).isEmpty();
    }
  }

  @Test
  @DisplayName("휴무일과 입장 마감이 없다는 설명은 제한 조건으로 추출하지 않는다")
  void excludesAbsentClosuresAndEntryDeadlines() {
    // given
    List<String> sources =
        List.of(
            """
            {"overview":"정기 휴무일은 없습니다. 입장 마감은 없습니다."}
            """,
            """
            {"restdateculture":"휴관일이 없습니다."}
            """,
            """
            {"overview":"입장마감 없음."}
            """);

    // when & then
    for (String source : sources) {
      assertThat(CourseSummarySourceReader.conditions("박물관", List.of(source))).isEmpty();
    }
  }

  @Test
  @DisplayName("입장 마감이 없어도 구조화된 이용시간 정보는 보존한다")
  void preservesHoursWithoutEntryDeadline() {
    // given
    List<String> sources =
        List.of(
            """
            {"usetimeculture":"10:00~18:00 (입장 마감 없음)"}
            """);

    // when & then
    assertThat(CourseSummarySourceReader.conditions("박물관", sources))
        .containsExactly("박물관: 이용시간 - 10:00~18:00 (입장 마감 없음)");
  }
}
