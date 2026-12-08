package com.todayit.course.dto.request;

import com.todayit.course.exception.CourseErrorCode;
import com.todayit.course.exception.CourseException;
import com.todayit.course.service.command.SaveCourseDraftTimeEstimateCommand;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;

/**
 * 코스 임시저장 요청의 예상 이동시간 후보 DTO입니다.
 *
 * @param basedOnVersion 이동시간 계산 기준이 된 초안 편집 버전 (1 이상)
 * @param totalTravelMinutes 장소 간 이동시간 합계(분, 0 이상)
 * @param calculatedAt 이동시간 계산 시각
 */
@Schema(
    description =
        """
        FE에서 계산한 장소 간 예상 이동시간 정보입니다.

        - 최신 임시저장 완료 후 `courseId`와 함께 별도 요청으로 전송하며, 장소·조건·이동수단 수정과 혼합할 수 없습니다.
        - `basedOnVersion`이 서버의 현재 초안 `version`과 일치할 때만 저장하며, 다르면 낡은 계산 결과로 폐기합니다.
        """)
public record SaveCourseDraftTimeEstimateRequest(
    @Schema(
            description = "이동시간 계산 기준이 된 초안 편집 버전입니다. 1 이상의 정수로 입력합니다.",
            example = "2",
            requiredMode = Schema.RequiredMode.REQUIRED)
        Long basedOnVersion,
    @Schema(
            description = "장소 간 이동시간 합계(분)입니다. 0 이상의 정수로 입력합니다.",
            example = "25",
            requiredMode = Schema.RequiredMode.REQUIRED)
        Integer totalTravelMinutes,
    @Schema(
            description = "이동시간 계산 시각입니다. ISO 8601 형식으로 입력합니다.",
            example = "2026-11-15T10:05:00",
            requiredMode = Schema.RequiredMode.REQUIRED)
        LocalDateTime calculatedAt) {

  /**
   * 예상 이동시간 후보 필드의 필수 여부와 범위를 검증합니다.
   *
   * @throws CourseException 기준 버전, 이동시간 합계, 또는 계산 시각이 유효하지 않은 경우
   */
  public void validate() {
    if (basedOnVersion == null
        || basedOnVersion < 1L
        || totalTravelMinutes == null
        || totalTravelMinutes < 0
        || calculatedAt == null) {
      throw new CourseException(CourseErrorCode.INVALID_TIME_ESTIMATE);
    }
  }

  /**
   * 서비스 예상 이동시간 명령 객체로 변환합니다.
   *
   * @return 예상 이동시간 명령
   */
  public SaveCourseDraftTimeEstimateCommand toCommand() {
    return new SaveCourseDraftTimeEstimateCommand(basedOnVersion, totalTravelMinutes, calculatedAt);
  }
}
