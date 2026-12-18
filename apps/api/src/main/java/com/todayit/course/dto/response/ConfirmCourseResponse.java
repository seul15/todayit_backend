package com.todayit.course.dto.response;

import com.todayit.course.entity.CourseStatus;
import com.todayit.course.entity.CourseVisibility;
import com.todayit.course.service.model.ConfirmCourseResult;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 코스 최종 확정 응답 DTO입니다.
 *
 * @param courseId 확정된 코스 식별자
 * @param title 생성 및 저장된 코스 제목
 * @param themes 선택 및 저장된 콘셉트 목록 (최대 2개)
 * @param courseSummary 생성 및 저장된 코스 소개글
 * @param status 확정 후 코스 상태 (ACTIVE)
 * @param visibility 설정된 공개 범위
 * @param confirmedAt 확정 및 저장 완료 시각
 * @param beforeVisit 방문 전 유의사항 목록 (최대 5개, 없으면 빈 배열)
 */
@Schema(description = "코스 최종 확정 응답입니다.")
public record ConfirmCourseResponse(
    @Schema(
            description = "확정된 코스 식별자입니다.",
            example = "101",
            requiredMode = Schema.RequiredMode.REQUIRED)
        int courseId,
    @Schema(
            description =
                """
                AI가 생성하여 저장한 코스 제목입니다.

                - 최대 40자 이내 문자열입니다.
                """,
            example = "성수 카페 외 1곳 코스",
            requiredMode = Schema.RequiredMode.REQUIRED)
        String title,
    @ArraySchema(
            arraySchema =
                @Schema(
                    description =
                        """
                        AI가 허용 콘셉트 내에서 선택하여 저장한 코스 콘셉트 목록입니다.

                        - 중복 없이 최대 2개까지 포함됩니다.
                        - 허용 콘셉트: `조용함`, `로맨틱`, `아늑함`, `감성적`, `활기참`, `이색적`, `여유로움`, `고급스러움`, `레트로`, `자연친화적`
                        """,
                    example = "[\"로맨틱\", \"감성적\"]",
                    requiredMode = Schema.RequiredMode.REQUIRED),
            schema =
                @Schema(
                    type = "string",
                    allowableValues = {
                      "조용함", "로맨틱", "아늑함", "감성적", "활기참", "이색적", "여유로움", "고급스러움", "레트로", "자연친화적"
                    }))
        List<String> themes,
    @Schema(
            description =
                """
                AI가 생성하여 저장한 코스 소개글입니다.

                - 최대 350자 이내이며, 마침표로 끝나는 3~5개의 문장으로 구성됩니다.
                """,
            example = "성수 카페에서 데이트를 시작해 보세요. 이어 서울숲을 둘러보세요. 서로의 취향을 이야기하며 마무리해 보세요.",
            requiredMode = Schema.RequiredMode.REQUIRED)
        String courseSummary,
    @Schema(
            description =
                """
                확정 후 코스 상태입니다.

                - `DRAFT`: 임시저장
                - `ACTIVE`: 확정
                - `DELETED`: 삭제
                - 최종 확정 응답에서는 항상 `ACTIVE`를 반환합니다.
                """,
            example = "ACTIVE",
            requiredMode = Schema.RequiredMode.REQUIRED)
        CourseStatus status,
    @Schema(
            description =
                """
                요청으로 설정된 코스 공개 범위입니다.

                - `PUBLIC`: 전체 공개
                - `PRIVATE`: 비공개 (작성자만 조회 가능)
                """,
            example = "PUBLIC",
            requiredMode = Schema.RequiredMode.REQUIRED)
        CourseVisibility visibility,
    @Schema(
            description =
                """
                코스 확정 및 저장이 완료된 일시입니다.

                - ISO 8601 형식(`yyyy-MM-dd'T'HH:mm:ss`)으로 반환합니다.
                """,
            example = "2026-11-15T10:30:00",
            requiredMode = Schema.RequiredMode.REQUIRED)
        LocalDateTime confirmedAt,
    @Schema(
            description =
                """
                원천 정보에서 확인한 방문 전 유의사항 목록입니다.

                - 최대 5개(각 100자 이내)까지 포함됩니다.
                - 생성된 유의사항이 없으면 빈 배열(`[]`)을 반환합니다.
                """,
            example = "[\"성수 카페: 휴무 - 매주 월요일\"]",
            requiredMode = Schema.RequiredMode.REQUIRED)
        List<String> beforeVisit) {

  /**
   * 콘셉트 목록과 방문 전 유의사항 목록을 방어적으로 복사합니다.
   *
   * @param courseId 확정된 코스 식별자
   * @param title 생성 및 저장된 코스 제목
   * @param themes 선택 및 저장된 콘셉트 목록
   * @param courseSummary 생성 및 저장된 코스 소개글
   * @param status 확정 후 코스 상태
   * @param visibility 설정된 공개 범위
   * @param confirmedAt 확정 및 저장 완료 시각
   * @param beforeVisit 방문 전 유의사항 목록
   */
  public ConfirmCourseResponse {
    themes = themes == null ? List.of() : List.copyOf(themes);
    beforeVisit = beforeVisit == null ? List.of() : List.copyOf(beforeVisit);
  }

  /**
   * 서비스 결과 모델로부터 응답 DTO를 생성합니다.
   *
   * @param result 코스 최종 확정 결과 모델
   * @return 코스 최종 확정 응답 DTO
   */
  public static ConfirmCourseResponse from(ConfirmCourseResult result) {
    return new ConfirmCourseResponse(
        result.courseId(),
        result.title(),
        result.themes(),
        result.courseSummary(),
        result.status(),
        result.visibility(),
        result.confirmedAt(),
        result.beforeVisit());
  }
}
