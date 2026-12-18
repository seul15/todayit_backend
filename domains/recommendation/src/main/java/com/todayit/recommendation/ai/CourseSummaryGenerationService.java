package com.todayit.recommendation.ai;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/** 생성된 코스 소개가 확정 정책을 만족하는지 검증합니다. */
public class CourseSummaryGenerationService {

  private static final Pattern SENTENCE_END = Pattern.compile("[.!?](?=\\s|$)");

  private static final Pattern ENTRY_DEADLINE =
      Pattern.compile("입장\\s*마감(?!\\s*(?:이|은|는|가)?\\s*없)");

  private static final Pattern LINE_BREAK = Pattern.compile("\\R");

  private final CourseSummaryGenerator generator;

  /**
   * 외부 AI 생성기를 주입받습니다.
   *
   * @param generator 외부 AI 생성기
   */
  public CourseSummaryGenerationService(CourseSummaryGenerator generator) {
    this.generator = generator;
  }

  /**
   * 코스 소개를 생성하고 형식이 유효하지 않으면 한 번 다시 생성합니다.
   *
   * @param input 코스 방문 정보 및 허용 콘셉트
   * @return 검증된 코스 소개
   * @throws IllegalStateException 두 번의 생성 모두 정책을 만족하지 못한 경우
   */
  public CourseSummaryGenerationResult generate(CourseSummaryGenerationInput input) {
    for (int attempt = 0; attempt < 2; attempt++) {
      CourseSummaryGenerationResult result = generator.generate(input);
      if (isValid(input, result)) {
        return result;
      }
    }
    throw new IllegalStateException("코스 소개 생성 결과가 유효하지 않습니다.");
  }

  private boolean isValid(
      CourseSummaryGenerationInput input, CourseSummaryGenerationResult result) {
    if (result == null
        || !validText(result.title(), 40)
        || !validText(result.courseSummary(), 350)
        || result.themes().size() > 2
        || new HashSet<>(result.themes()).size() != result.themes().size()
        || !input.allowedThemes().containsAll(result.themes())
        || result.beforeVisit().size() > 5
        || new HashSet<>(result.beforeVisit()).size() != result.beforeVisit().size()) {
      return false;
    }
    String summary = result.courseSummary();
    StringBuilder sentenceText = new StringBuilder(summary);
    int offset = 0;
    Map<String, Integer> candidates = new LinkedHashMap<>();
    Set<String> priorityCandidates = new HashSet<>();
    Set<String> reservationCandidates = new HashSet<>();
    for (CourseSummaryVisitInput visit : input.visits()) {
      if (visit.name() == null || visit.name().isBlank()) {
        return false;
      }
      int index = summary.indexOf(visit.name(), offset);
      if (index < 0) {
        return false;
      }
      offset = index + visit.name().length();
      // 정확한 장소명 내부의 문장부호는 문장 종결 부호로 세지 않습니다.
      sentenceText.replace(
          index, offset, visit.name().replace('.', '_').replace('!', '_').replace('?', '_'));
      if (offset == summary.length() && visit.name().endsWith(".")) {
        sentenceText.setCharAt(offset - 1, '.');
      }
      for (String candidate : visit.beforeVisitCandidates()) {
        candidates.putIfAbsent(candidate, visit.order());
        if (isPriorityCondition(visit.name(), candidate)) {
          priorityCandidates.add(candidate);
          if (candidate.startsWith(visit.name() + ": 예약 안내 - ")) {
            reservationCandidates.add(candidate);
          }
        }
      }
    }
    String sentenceSummary = sentenceText.toString();
    long sentences = SENTENCE_END.matcher(sentenceSummary).results().count();
    if (sentences < 3
        || sentences > 5
        || !sentenceSummary.endsWith(".")
        || SENTENCE_END
            .matcher(sentenceSummary)
            .results()
            .anyMatch(end -> !".".equals(end.group()))) {
      return false;
    }
    int previousOrder = 0;
    for (String condition : result.beforeVisit()) {
      Integer order = candidates.get(condition);
      if (!validText(condition, 100) || order == null || order < previousOrder) {
        return false;
      }
      previousOrder = order;
    }
    long selectedPriorityCount =
        result.beforeVisit().stream().filter(priorityCandidates::contains).count();
    long selectedReservationCount =
        result.beforeVisit().stream().filter(reservationCandidates::contains).count();
    return selectedPriorityCount == Math.min(5, priorityCandidates.size())
        && selectedReservationCount == Math.min(5, reservationCandidates.size());
  }

  private boolean isPriorityCondition(String name, String candidate) {
    String prefix = name + ": ";
    if (!candidate.startsWith(prefix)) {
      return false;
    }
    String condition = candidate.substring(prefix.length());
    return List.of("휴무 - ", "예약 안내 - ", "체험 연령 - ", "작품 수령 - ", "입장 제한 - ", "필수 준비물 - ", "운영기간 - ")
            .stream()
            .anyMatch(condition::startsWith)
        || (condition.startsWith("이용시간 - ") && ENTRY_DEADLINE.matcher(condition).find());
  }

  private boolean validText(String text, int maxLength) {
    return text != null
        && !text.isBlank()
        && text.equals(text.strip())
        && !LINE_BREAK.matcher(text).find()
        && text.length() <= maxLength;
  }
}
