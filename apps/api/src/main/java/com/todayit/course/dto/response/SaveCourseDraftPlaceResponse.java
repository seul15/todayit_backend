package com.todayit.course.dto.response;

import com.todayit.course.service.model.SaveCourseDraftPlaceResult;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 임시저장된 코스 방문 장소 응답 DTO입니다.
 *
 * @param placeId 장소 식별자
 * @param coursePlaceId 서버가 발급하거나 유지한 방문 식별자
 * @param order 방문 순서 (1부터 연속)
 * @param stayMinutes 체류 시간(분), 미입력 시 null
 */
@Schema(description = "임시저장된 코스 방문 장소 응답입니다.")
public record SaveCourseDraftPlaceResponse(
    @Schema(description = "장소 식별자입니다.", example = "12", requiredMode = Schema.RequiredMode.REQUIRED)
        int placeId,
    @Schema(
            description =
                """
                코스 내 방문 항목 식별자입니다.

                - 기존 방문은 전달된 `coursePlaceId`를 유지합니다.
                - 새로 추가된 방문은 서버가 신규 발급한 ID를 반환합니다.
                """,
            example = "501",
            requiredMode = Schema.RequiredMode.REQUIRED)
        int coursePlaceId,
    @Schema(
            description =
                """
                코스 내 방문 순서입니다.

                - `1`부터 시작하는 연속된 정수입니다.
                """,
            example = "1",
            requiredMode = Schema.RequiredMode.REQUIRED)
        int order,
    @Schema(
            description =
                """
                예상 체류 시간(분)입니다.

                - 분 단위 정수이며, 미입력(예: 코스 복사 직후) 시 `null`을 반환합니다.
                """,
            example = "30",
            nullable = true,
            requiredMode = Schema.RequiredMode.REQUIRED)
        Integer stayMinutes) {

  /**
   * 서비스 방문 장소 결과를 API 응답 DTO로 변환합니다.
   *
   * @param result 임시저장 방문 장소 결과
   * @return 임시저장 방문 장소 응답 DTO
   */
  public static SaveCourseDraftPlaceResponse from(SaveCourseDraftPlaceResult result) {
    return new SaveCourseDraftPlaceResponse(
        result.placeId(), result.coursePlaceId(), result.order(), result.stayMinutes());
  }
}
