package com.todayit.recommendation.client.external;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.todayit.recommendation.ai.CourseSummaryGenerationInput;
import com.todayit.recommendation.ai.CourseSummaryGenerationResult;
import com.todayit.recommendation.ai.CourseSummaryVisitInput;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class SpringAiCourseSummaryGeneratorTest {

  private final ChatModel model = mock(ChatModel.class);
  private final SpringAiCourseSummaryGenerator generator =
      new SpringAiCourseSummaryGenerator(model, JsonMapper.builder().build());
  private final CourseSummaryGenerationInput input =
      new CourseSummaryGenerationInput(101, "WALKING", List.of(), List.of());

  @Test
  @DisplayName("정상 JSON 응답에서 네 AI 생성 필드를 읽는다")
  void parsesValidResponse() {
    // given
    respond(
        """
        {"title":"코스","themes":[],"courseSummary":"소개글","beforeVisit":[]}
        """);

    // when
    CourseSummaryGenerationResult result = generator.generate(input);

    // then
    assertThat(result.title()).isEqualTo("코스");
    assertThat(result.courseSummary()).isEqualTo("소개글");
    assertThat(result.themes()).isEmpty();
    assertThat(result.beforeVisit()).isEmpty();
  }

  @Test
  @DisplayName("알 수 없는 필드나 잘못된 JSON 형식은 유효하지 않은 결과로 처리한다")
  void rejectsInvalidResponse() {
    // given
    respond(
        """
        {"title":"코스","themes":[],"courseSummary":"소개글","beforeVisit":[],"extra":1}
        """);

    // when & then
    assertThat(generator.generate(input)).isNull();
    respond("JSON이 아닙니다.");
    assertThat(generator.generate(input)).isNull();
    respond(
        """
        {"title":"코스","themes":[1],"courseSummary":"소개글","beforeVisit":[]}
        """);
    assertThat(generator.generate(input)).isNull();
  }

  @Test
  @DisplayName("AI 요청에는 생성에 필요한 입력만 전달하고 재방문 순서와 원천 정보를 유지한다")
  void sendsOnlyRequiredInput() {
    // given
    CourseSummaryGenerationInput repeatedInput =
        new CourseSummaryGenerationInput(
            101,
            "WALKING",
            List.of(
                new CourseSummaryVisitInput(
                    11,
                    21,
                    "미술관",
                    "EXHIBITION_MUSEUM",
                    "서울 종로구",
                    1,
                    60,
                    List.of("현대 회화 전시"),
                    List.of("미술관: 휴무 - 월요일")),
                new CourseSummaryVisitInput(
                    12,
                    21,
                    "미술관",
                    "EXHIBITION_MUSEUM",
                    "서울 종로구",
                    2,
                    null,
                    List.of("현대 회화 전시"),
                    List.of("미술관: 휴무 - 월요일"))),
            List.of("감성적"));
    respond(
        """
        {"title":"코스","themes":[],"courseSummary":"소개글","beforeVisit":[]}
        """);

    // when
    generator.generate(repeatedInput);

    // then
    ArgumentCaptor<Prompt> captor = ArgumentCaptor.forClass(Prompt.class);
    verify(model).call(captor.capture());
    JsonMapper mapper = JsonMapper.builder().build();
    JsonNode request = mapper.readTree(captor.getValue().getUserMessage().getText());
    assertThat(request)
        .isEqualTo(
            mapper.readTree(
                """
                {
                  "allowedThemes": ["감성적"],
                  "visits": [
                    {
                      "placeId": 21,
                      "name": "미술관",
                      "category": "EXHIBITION_MUSEUM",
                      "order": 1,
                      "sources": ["현대 회화 전시"],
                      "beforeVisitCandidates": ["미술관: 휴무 - 월요일"]
                    },
                    {
                      "placeId": 21,
                      "name": "미술관",
                      "category": "EXHIBITION_MUSEUM",
                      "order": 2,
                      "sources": ["현대 회화 전시"],
                      "beforeVisitCandidates": ["미술관: 휴무 - 월요일"]
                    }
                  ]
                }
                """));
  }

  private void respond(String response) {
    when(model.call(any(Prompt.class)))
        .thenReturn(new ChatResponse(List.of(new Generation(new AssistantMessage(response)))));
  }
}
