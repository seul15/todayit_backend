package com.todayit.recommendation.client.external;

import com.todayit.recommendation.ai.CourseSummaryGenerationInput;
import com.todayit.recommendation.ai.CourseSummaryGenerationResult;
import com.todayit.recommendation.ai.CourseSummaryGenerator;
import com.todayit.recommendation.ai.CourseSummaryVisitInput;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/** Spring AI를 통해 코스 소개를 생성합니다. */
public class SpringAiCourseSummaryGenerator implements CourseSummaryGenerator {

  private final ChatModel model;
  private final JsonMapper json;
  private final String systemPrompt;

  /**
   * 채팅 모델과 JSON 변환기를 주입받고 프롬프트를 읽습니다.
   *
   * @param model Spring AI 채팅 모델
   * @param json JSON 변환기
   * @throws IllegalStateException 코스 요약 생성에 필요한 상태가 유효하지 않은 경우
   */
  public SpringAiCourseSummaryGenerator(ChatModel model, JsonMapper json) {
    this.model = model;
    this.json = json;
    try (InputStream stream = getClass().getResourceAsStream("/prompts/course-summary.txt")) {
      if (stream == null) {
        throw new IllegalStateException("코스 소개 프롬프트가 없습니다.");
      }
      this.systemPrompt = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
    } catch (IOException e) {
      throw new IllegalStateException("코스 소개 프롬프트를 읽을 수 없습니다.", e);
    }
  }

  /**
   * 방문 정보와 허용 콘셉트를 Spring AI에 전달하고 응답 JSON에서 코스 소개 정보를 읽습니다.
   *
   * @param input 코스 방문 정보 및 허용 콘셉트 입력
   * @return 생성된 제목, 콘셉트, 소개글 및 방문 전 유의사항, 응답 형식이 유효하지 않으면 null
   */
  @Override
  public CourseSummaryGenerationResult generate(CourseSummaryGenerationInput input) {
    ChatResponse chatResponse =
        model.call(
            new Prompt(
                List.of(new SystemMessage(systemPrompt), new UserMessage(writeInput(input)))));
    if (chatResponse == null || chatResponse.getResult() == null) {
      return null;
    }
    String response = chatResponse.getResult().getOutput().getText();
    if (response == null || response.isBlank()) {
      return null;
    }
    try {
      JsonNode root = json.readTree(response);
      if (!root.isObject()
          || root.size() != 4
          || !root.path("title").isString()
          || !root.path("courseSummary").isString()) {
        return null;
      }
      List<String> themes = readStrings(root.path("themes"));
      List<String> beforeVisit = readStrings(root.path("beforeVisit"));
      if (themes == null || beforeVisit == null) {
        return null;
      }
      return new CourseSummaryGenerationResult(
          root.path("title").asText(), themes, root.path("courseSummary").asText(), beforeVisit);
    } catch (tools.jackson.core.JacksonException e) {
      return null;
    }
  }

  private String writeInput(CourseSummaryGenerationInput input) {
    ObjectNode request = json.createObjectNode();
    request.set("allowedThemes", json.valueToTree(input.allowedThemes()));
    ArrayNode visits = request.putArray("visits");
    for (CourseSummaryVisitInput visit : input.visits()) {
      ObjectNode item = visits.addObject();
      item.put("placeId", visit.placeId());
      item.put("name", visit.name());
      item.put("category", visit.category());
      item.put("order", visit.order());
      item.set("sources", json.valueToTree(visit.sources()));
      item.set("beforeVisitCandidates", json.valueToTree(visit.beforeVisitCandidates()));
    }
    return json.writeValueAsString(request);
  }

  private List<String> readStrings(JsonNode node) {
    if (!node.isArray()) {
      return null;
    }
    List<String> values = new ArrayList<>();
    for (JsonNode item : node) {
      if (!item.isString()) {
        return null;
      }
      values.add(item.asText());
    }
    return values;
  }
}
