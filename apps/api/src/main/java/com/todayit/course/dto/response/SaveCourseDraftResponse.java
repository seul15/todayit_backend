package com.todayit.course.dto.response;

import com.todayit.course.entity.CourseStatus;
import com.todayit.course.entity.CourseTransport;
import com.todayit.course.service.model.SaveCourseDraftResult;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 코스 임시저장 생성 및 갱신 응답 DTO입니다.
 *
 * @param courseId 임시저장 코스 식별자
 * @param status 코스 상태 (DRAFT)
 * @param version 저장된 편집 버전
 * @param transport 저장된 이동수단, 미입력 시 null
 * @param places 저장된 방문 장소 목록 (순서 오름차순)
 * @param savedAt 저장 시각
 */
@Schema(description = "코스 임시저장 응답입니다.")
public record SaveCourseDraftResponse(
    @Schema(
            description = "임시저장 코스 식별자입니다.",
            example = "101",
            requiredMode = Schema.RequiredMode.REQUIRED)
        int courseId,
    @Schema(
            description =
                """
                코스 상태입니다.

                - `DRAFT`: 임시저장
                - `ACTIVE`: 확정
                - `DELETED`: 삭제
                - 임시저장 응답에서는 항상 `DRAFT`를 반환합니다.
                """,
            example = "DRAFT",
            requiredMode = Schema.RequiredMode.REQUIRED)
        CourseStatus status,
    @Schema(
            description =
                """
                저장된 임시저장 편집 버전입니다.

                - 최초 생성 시 `1`이며, 내용 변경 시 `1`씩 증가합니다.
                - 예상 이동시간(`timeEstimate`) 단독 저장 시에는 증가하지 않습니다.
                """,
            example = "1",
            requiredMode = Schema.RequiredMode.REQUIRED)
        long version,
    @Schema(
            description =
                """
                저장된 이동수단입니다.

                - `CAR`: 자동차
                - `WALKING`: 도보
                - `PUBLIC_TRANSPORT`: 대중교통
                - 미입력 시 `null`을 반환합니다.
                """,
            example = "WALKING",
            nullable = true,
            requiredMode = Schema.RequiredMode.REQUIRED)
        CourseTransport transport,
    @Schema(
            description =
                """
                저장된 방문 장소 목록입니다.

                - 방문 순서(`order`) 기준 오름차순으로 정렬됩니다.
                - 새로 추가된 방문 항목은 서버가 발급한 `coursePlaceId`를 포함합니다.
                - 저장된 장소가 없으면 빈 배열(`[]`)을 반환합니다.
                """,
            requiredMode = Schema.RequiredMode.REQUIRED)
        List<SaveCourseDraftPlaceResponse> places,
    @Schema(
            description =
                """
                임시저장이 완료된 일시입니다.

                - ISO 8601 형식(`yyyy-MM-dd'T'HH:mm:ss`)으로 반환합니다.
                """,
            example = "2026-11-15T10:00:00",
            requiredMode = Schema.RequiredMode.REQUIRED)
        LocalDateTime savedAt) {

  /**
   * 방문 장소 목록을 방어적으로 복사합니다.
   *
   * @param courseId 코스 식별자
   * @param status 코스 상태
   * @param version 저장된 편집 버전
   * @param transport 저장된 이동수단
   * @param places 저장된 방문 장소 목록
   * @param savedAt 저장 시각
   */
  public SaveCourseDraftResponse {
    places = places == null ? List.of() : List.copyOf(places);
  }

  /**
   * 서비스 임시저장 결과를 API 응답 DTO로 변환합니다.
   *
   * @param result 임시저장 결과 모델
   * @return 코스 임시저장 응답 DTO
   */
  public static SaveCourseDraftResponse from(SaveCourseDraftResult result) {
    List<SaveCourseDraftPlaceResponse> placeResponses =
        result.places().stream().map(SaveCourseDraftPlaceResponse::from).toList();
    return new SaveCourseDraftResponse(
        result.courseId(),
        result.status(),
        result.version(),
        result.transport(),
        placeResponses,
        result.savedAt());
  }
}
