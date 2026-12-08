package com.todayit.course.dto.response;

import com.todayit.course.service.model.CourseEstimatedTimeResult;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;

/**
 * 코스 예상시간 조회 응답 DTO입니다.
 *
 * @param totalStayMinutes 저장된 방문별 체류시간 합계(분), 미입력·미확정 시 null
 * @param totalTravelMinutes 저장된 장소 간 이동시간 합계(분), 미확인 시 null
 * @param estimatedTotalMinutes 총 예상시간(체류시간 + 이동시간, 분), 미확정 시 null
 * @param basedOnVersion 예상시간이 기준하는 코스 버전
 * @param calculatedAt 예상시간 계산 시각, 미계산 시 null
 * @param expiresAt 예상시간 만료 시각, 미계산 시 null
 */
@Schema(description = "코스 예상시간 조회 응답입니다.")
public record CourseEstimatedTimeResponse(
    @Schema(
            description =
                """
                저장된 방문별 체류시간 합계(분)입니다.

                - 분 단위 정수로 반환합니다.
                - 방문 장소가 없거나 체류시간이 미입력된 장소가 하나라도 있으면 `null`을 반환합니다.
                """,
            example = "120",
            nullable = true,
            requiredMode = Schema.RequiredMode.REQUIRED)
        Integer totalStayMinutes,
    @Schema(
            description =
                """
                저장된 장소 간 이동시간 합계(분)입니다.

                - 분 단위 정수로 반환합니다.
                - 미확인 상태이면 `null`을 반환하며 `0`분으로 대체하지 않습니다.
                """,
            example = "25",
            nullable = true,
            requiredMode = Schema.RequiredMode.REQUIRED)
        Integer totalTravelMinutes,
    @Schema(
            description =
                """
                총 예상 소요시간(분)입니다.

                - `totalStayMinutes + totalTravelMinutes` 합계를 분 단위로 반환합니다.
                - 필수 값이 미입력·미확인 상태이면 `null`을 반환합니다.
                - 캐시가 만료된 경우에는 참고용으로 기존 계산 값을 반환합니다.
                """,
            example = "145",
            nullable = true,
            requiredMode = Schema.RequiredMode.REQUIRED)
        Integer estimatedTotalMinutes,
    @Schema(
            description =
                """
                예상시간이 기준하는 코스 편집 버전입니다.

                - 코스의 `version`이 변경되면 예상시간을 재계산해야 합니다.
                """,
            example = "2",
            requiredMode = Schema.RequiredMode.REQUIRED)
        long basedOnVersion,
    @Schema(
            description =
                """
                예상시간이 계산된 일시입니다.

                - ISO 8601 형식(`yyyy-MM-dd'T'HH:mm:ss`)으로 반환합니다.
                - 미계산 상태이면 `null`을 반환합니다.
                """,
            example = "2026-11-15T10:05:00",
            nullable = true,
            requiredMode = Schema.RequiredMode.REQUIRED)
        LocalDateTime calculatedAt,
    @Schema(
            description =
                """
                예상시간 캐시 만료 일시입니다.

                - ISO 8601 형식(`yyyy-MM-dd'T'HH:mm:ss`)으로 반환합니다.
                - 미계산 상태이면 `null`을 반환합니다.
                """,
            example = "2026-11-16T10:05:00",
            nullable = true,
            requiredMode = Schema.RequiredMode.REQUIRED)
        LocalDateTime expiresAt) {

  /**
   * 서비스 결과 모델로부터 응답 DTO를 생성합니다.
   *
   * @param result 코스 예상시간 조회 결과 모델
   * @return 코스 예상시간 조회 응답 DTO
   */
  public static CourseEstimatedTimeResponse from(CourseEstimatedTimeResult result) {
    return new CourseEstimatedTimeResponse(
        result.totalStayMinutes(),
        result.totalTravelMinutes(),
        result.estimatedTotalMinutes(),
        result.basedOnVersion(),
        result.calculatedAt(),
        result.expiresAt());
  }
}
