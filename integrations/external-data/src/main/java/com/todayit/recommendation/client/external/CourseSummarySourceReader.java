package com.todayit.recommendation.client.external;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** 수집된 외부 장소 원천에서 소개와 방문 조건을 추출합니다. */
public final class CourseSummarySourceReader {

  private static final JsonMapper JSON = JsonMapper.builder().build();
  private static final Pattern NOT_REQUIRED =
      Pattern.compile("불필요|필수(?:는|가)?\\s*(아님|아니|아닙)|필요\\s*(없|하지 않)|제한\\s*없|예약 없이|예매 없이");
  private static final String RESERVATION_SUBJECT = "(?:예약|예매|신청)(?:을|를|이|가|은|는)?";
  private static final String RESERVATION_QUALIFIERS =
      "\\s*(?:(?:미리|사전에|전화로|온라인으로|홈페이지에서|방문 전|" + "\\d+\\s*일\\s*전(?:까지)?|반드시|꼭)\\s*)*";
  private static final Pattern OPTIONAL_RESERVATION =
      Pattern.compile(
          RESERVATION_SUBJECT
              + RESERVATION_QUALIFIERS
              + "(?:불필요|(?:필수|의무)(?:는|가|이)?\\s*(?:아님|아니|아닙)|"
              + "필요\\s*(?:없|하지 않)|없이|하지 않아도|안 해도)"
              + "|(?:예약|예매)\\s*제(?:는|가|이)?\\s*(?:아님|아니|아닙|로\\s*운영하지 않)");
  private static final Pattern REQUIRED_RESERVATION =
      Pattern.compile(
          RESERVATION_SUBJECT
              + RESERVATION_QUALIFIERS
              + "(?:필수(?!\\s*여부)|해야|하여야|하셔야|의무(?!\\s*여부)|"
              + "필요(?!\\s*(?:여부|시|하면|한 경우)))");
  private static final Pattern REQUIRED_RESERVATION_FLAG = Pattern.compile("(?:필수|의무)(?:입니다)?[.]?");
  private static final Pattern OPTIONAL_RESERVATION_FLAG =
      Pattern.compile(
          "(?:불필요(?:합니다)?|(?:필수|의무)(?:는|가|이)?\\s*(?:아님|아닙니다)|필요\\s*(?:없음|없습니다|하지 않습니다))[.]?");
  private static final Pattern EXCLUSIVE_RESERVATION =
      Pattern.compile("100\\s*%\\s*(?:사전\\s*)?(?:예약|예매)\\s*제(?:로\\s*운영(?:합니다|됩니다))?[.]?$");
  private static final Pattern NO_CLOSURE = Pattern.compile("(?:휴무|휴관)(?:일)?\\s*(?:이|은|는|가)?\\s*없");
  private static final Pattern SIMPLE_CLOSED_DAY =
      Pattern.compile(
          "^((?:매주\\s*)?[월화수목금토일]요일)" + "(?:(?:은|는|에)?\\s*(?:휴무|휴관)(?:일)?(?:입니다|합니다)?)?[.]?$");
  private static final Pattern PICKUP =
      Pattern.compile(
          "(수령|픽업).*(필수|해야|가능|이후|부터|까지)|" + "(\\d+\\s*(일|주|개월|달)\\s*(후|뒤|이후)).*(수령|픽업)");
  private static final Pattern ENTRY_LIMIT =
      Pattern.compile("(입장|관람|이용).*(마감(?!\\s*(?:이|은|는|가)?\\s*없)|제한|불가|금지)");
  private static final Pattern AGE_LIMIT = Pattern.compile("(연령|나이|\\d+\\s*세).*(이상|이하|미만|제한|불가)");
  private static final Pattern REQUIRED_ITEMS = Pattern.compile("(준비물|지참).*(필수|해야|의무)");
  private static final Map<String, String> CONDITION_FIELDS =
      Map.ofEntries(
          Map.entry("restdate", "휴무"),
          Map.entry("restdateculture", "휴무"),
          Map.entry("restdateleports", "휴무"),
          Map.entry("restdateshopping", "휴무"),
          Map.entry("restdatefood", "휴무"),
          Map.entry("usetime", "이용시간"),
          Map.entry("usetimeculture", "이용시간"),
          Map.entry("usetimeleports", "이용시간"),
          Map.entry("opentime", "이용시간"),
          Map.entry("opentimefood", "이용시간"),
          Map.entry("useseason", "운영기간"),
          Map.entry("usefee", "입장요금"),
          Map.entry("usefeeleports", "이용요금"),
          Map.entry("expagerange", "체험 연령"),
          Map.entry("expagerangeleports", "체험 연령"),
          Map.entry("reservation", "예약 안내"),
          Map.entry("reservationfood", "예약 안내"),
          Map.entry("RESTDY_INFO_CN", "휴무"),
          Map.entry("BSNS_TM_CN", "이용시간"),
          Map.entry("RSRV_MTHD_NM", "예약 안내"),
          Map.entry("ONLINE_RSRV_INFO_CN", "예약 안내"));

  private CourseSummarySourceReader() {}

  /**
   * 공급원별로 수집된 장소 소개와 체험·메뉴 정보를 추출합니다.
   *
   * @param sources 공급원 코드와 원천 payload가 포함된 JSON 목록
   * @return 원천에 명시된 장소 소개
   */
  public static List<String> summaries(List<String> sources) {
    Set<String> summaries = new LinkedHashSet<>();
    for (String source : sources) {
      JsonNode root = read(source);
      if (root == null) {
        continue;
      }
      String provider = root.path("provider").asText("");
      for (JsonNode item : objects(root)) {
        List<String> fields =
            switch (provider) {
              case "CULTURE" -> List.of("culCont");
              case "REDTABLE" -> List.of("RSTR_INTRCN_CONT");
              default -> List.of("overview", "expguide", "firstmenu", "treatmenu");
            };
        for (String field : fields) {
          String value = clean(item.path(field).asText(""));
          if (!isMissing(value) && value.length() <= 3000) {
            summaries.add(
                (provider.isEmpty() ? "TOUR_API" : provider) + " " + field + ": " + value);
          }
        }
      }
    }
    return List.copyOf(summaries);
  }

  /**
   * 방문 계획에 영향을 주는 원천 조건을 추출합니다.
   *
   * @param name 정확한 장소명
   * @param sources 공급원 코드와 원천 payload가 포함된 JSON 목록
   * @return 장소명이 포함된 방문 안내 후보
   */
  public static List<String> conditions(String name, List<String> sources) {
    Map<String, Set<String>> fields = new LinkedHashMap<>();
    Set<String> conditions = new LinkedHashSet<>();
    Map<String, Set<String>> descriptions = new LinkedHashMap<>();
    boolean reservationOptional = false;
    for (String source : sources) {
      JsonNode root = read(source);
      if (root == null) {
        continue;
      }
      for (JsonNode item : objects(root)) {
        for (String field : CONDITION_FIELDS.keySet().stream().sorted().toList()) {
          String value = clean(item.path(field).asText(""));
          String label = CONDITION_FIELDS.get(field);
          if ("예약 안내".equals(label)
              && (isReservationOptional(value)
                  || OPTIONAL_RESERVATION_FLAG.matcher(value).matches())) {
            reservationOptional = true;
          }
          if (isMissing(value) || ("예약 안내".equals(label) && !isReservationFieldRequired(value))) {
            continue;
          }
          fields.computeIfAbsent(label, key -> new LinkedHashSet<>()).add(value);
        }
        for (String field : List.of("overview", "expguide", "culCont", "RSTR_INTRCN_CONT")) {
          String value = clean(item.path(field).asText(""));
          for (String sentence : value.split("(?<=[.!?])\\s+")) {
            for (String clause : sentence.split("(?:이며|이고|하고|하며|지만|;)\\s+")) {
              if (isReservationOptional(clause)) {
                reservationOptional = true;
              }
              for (String label : conditionLabels(clause)) {
                descriptions.computeIfAbsent(label, key -> new LinkedHashSet<>()).add(clause);
              }
            }
          }
        }
      }
    }
    Set<String> reservations = fields.get("예약 안내");
    if (reservations != null && reservations.size() > 1) {
      if (reservations.stream()
          .allMatch(value -> REQUIRED_RESERVATION_FLAG.matcher(value).matches())) {
        String first = reservations.iterator().next();
        reservations.clear();
        reservations.add(first);
      } else {
        reservations.removeIf(value -> REQUIRED_RESERVATION_FLAG.matcher(value).matches());
      }
    }
    descriptions.forEach(
        (label, values) -> {
          Set<String> structured = fields.get(label);
          if (structured == null) {
            fields.put(label, values);
          } else if (structured.size() == 1) {
            String value = structured.iterator().next();
            if ("예약 안내".equals(label) && REQUIRED_RESERVATION_FLAG.matcher(value).matches()) {
              // 필수 여부만 명시된 필드보다 원천의 구체적인 예약 조건을 우선합니다.
              fields.put(label, values);
            } else if (values.stream()
                .anyMatch(description -> !sameCondition(label, value, description))) {
              structured.addAll(values);
            }
          } else if ("휴무".equals(label)) {
            structured.addAll(values);
          }
        });
    if (reservationOptional) {
      fields.remove("예약 안내");
    }
    fields.forEach(
        (label, values) -> {
          // 같은 휴무일의 표현 차이는 합치되, 서로 다른 조건은 임의로 선택하지 않습니다.
          String value = values.iterator().next();
          if (values.size() == 1
              || ("휴무".equals(label)
                  && values.stream().allMatch(other -> sameCondition(label, value, other)))) {
            String condition = name + ": " + label + " - " + value;
            boolean validCondition =
                "예약 안내".equals(label)
                    ? isReservationFieldRequired(value)
                    : !value.matches(".*(연중무휴|휴무\\s*없음|제한\\s*없음).*")
                        && !NOT_REQUIRED.matcher(value).find()
                        && !("휴무".equals(label) && NO_CLOSURE.matcher(value).find());
            if (validCondition
                && !value.matches(".*(별도 문의|문의 필요|확인 필요|확인 바랍니다|미정).*")
                && !("체험 연령".equals(label) && value.matches(".*(전 연령|전연령|모든 연령|누구나).*"))
                && !("운영기간".equals(label) && value.matches("연중|상시|사계절"))
                && condition.length() <= 100) {
              if (conditions.stream().noneMatch(existing -> existing.endsWith(" - " + value))) {
                conditions.add(condition);
              }
            }
          }
        });
    return List.copyOf(conditions);
  }

  private static List<String> conditionLabels(String sentence) {
    List<String> labels = new ArrayList<>();
    if (isReservationRequired(sentence)) {
      labels.add("예약 안내");
    }
    if (NOT_REQUIRED.matcher(sentence).find()) {
      return labels;
    }
    if (PICKUP.matcher(sentence).find()) {
      labels.add("작품 수령");
    }
    if (ENTRY_LIMIT.matcher(sentence).find()) {
      labels.add("입장 제한");
    }
    if (AGE_LIMIT.matcher(sentence).find()) {
      labels.add("체험 연령");
    }
    if (REQUIRED_ITEMS.matcher(sentence).find()) {
      labels.add("필수 준비물");
    }
    if ((sentence.contains("휴관") || sentence.contains("휴무"))
        && !sentence.contains("확인")
        && !sentence.contains("문의")) {
      labels.add("휴무");
    }
    return labels;
  }

  private static boolean sameCondition(String label, String value, String description) {
    if (value.equals(description)) {
      return true;
    }
    if ("휴무".equals(label)) {
      return sameSimpleClosedDay(value, description);
    }
    // 예약 필수의 단순 표현만 동등하게 취급합니다. 추가 조건은 임의로 합치지 않습니다.
    return "예약 안내".equals(label)
        && value.matches("(?:사전 )?(?:예약|예매)(?:이|가)? 필수(?:입니다)?[.]?")
        && description.matches("(?:체험을 위해 |공연 관람을 위해 )?(?:사전 )?(?:예약|예매)(?:이|가)? 필수(?:입니다)?[.]?");
  }

  private static boolean sameSimpleClosedDay(String value, String description) {
    Matcher first = SIMPLE_CLOSED_DAY.matcher(value);
    Matcher second = SIMPLE_CLOSED_DAY.matcher(description);
    return first.matches()
        && second.matches()
        && first.group(1).replaceAll("\\s+", "").equals(second.group(1).replaceAll("\\s+", ""));
  }

  private static boolean isReservationOptional(String value) {
    return OPTIONAL_RESERVATION.matcher(value).find();
  }

  private static boolean isReservationRequired(String value) {
    return (REQUIRED_RESERVATION.matcher(value).find()
            || EXCLUSIVE_RESERVATION.matcher(value).find())
        && !isReservationOptional(value);
  }

  private static boolean isReservationFieldRequired(String value) {
    return REQUIRED_RESERVATION_FLAG.matcher(value).matches() || isReservationRequired(value);
  }

  private static boolean isMissing(String value) {
    return value.isBlank() || value.matches("(?i)^(없음|해당 없음|해당없음|미정|미확인|정보 없음|none|n/a|-)$");
  }

  private static JsonNode read(String source) {
    if (source == null || source.isBlank()) {
      return null;
    }
    try {
      return JSON.readTree(source);
    } catch (JacksonException exception) {
      return null;
    }
  }

  private static List<JsonNode> objects(JsonNode root) {
    List<JsonNode> items = new ArrayList<>();
    String provider = root.path("provider").asText("");
    JsonNode payload = root.path("payload");
    switch (provider) {
      case "TOUR_API" -> {
        addObjects(items, payload.path("common"));
        addObjects(items, payload.path("intro"));
      }
      case "CULTURE" -> addObjects(items, payload.path("detail"));
      case "REDTABLE" -> {
        addObjects(items, payload.path("basic"));
        addObjects(items, payload.path("operations"));
      }
      // 기존 TourAPI 테스트용 원천 레코드 형식도 지원합니다.
      case "" -> addObjects(items, root);
      default -> {
        // 확인되지 않은 공급원은 사용하지 않습니다.
      }
    }
    return items;
  }

  private static void addObjects(List<JsonNode> items, JsonNode node) {
    if (node.isArray()) {
      for (JsonNode item : node) {
        if (item.isObject()) {
          items.add(item);
        }
      }
    } else if (node.isObject()) {
      items.add(node);
    }
  }

  private static String clean(String text) {
    return text.replaceAll("<[^>]*>", " ").replaceAll("\\s+", " ").strip();
  }
}
