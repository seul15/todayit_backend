package com.todayit.course.dto.response;

import com.todayit.course.entity.CourseStatus;
import com.todayit.course.service.model.CopyCourseResult;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 코스 복사 응답 DTO입니다.
 *
 * @param courseId 새로 생성된 DRAFT 코스 식별자
 * @param originalCourseId 원본 코스 식별자
 * @param title 코스명 (복사 직후 null)
 * @param status 코스 상태 (DRAFT)
 * @param version 저장된 초안 버전
 * @param places 복사된 장소 목록 (원본 순서 유지, 체류시간 null)
 * @param createdAt 생성 일시
 */
@Schema(description = "코스 복사 결과 응답입니다.")
public record CopyCourseResponse(
    @Schema(
            description = "복사로 새로 생성된 임시저장(`DRAFT`) 코스 식별자입니다.",
            example = "4",
            requiredMode = Schema.RequiredMode.REQUIRED)
        int courseId,
    @Schema(
            description = "복사 대상이 된 원본 코스 식별자입니다.",
            example = "1",
            requiredMode = Schema.RequiredMode.REQUIRED)
        int originalCourseId,
    @Schema(
            description =
                """
                코스 제목입니다.

                - 복사 직후에는 임시저장 상태이므로 항상 `null`을 반환합니다.
                """,
            nullable = true,
            requiredMode = Schema.RequiredMode.REQUIRED)
        String title,
    @Schema(
            description =
                """
                코스 상태입니다.

                - `DRAFT`: 임시저장
                - `ACTIVE`: 확정
                - `DELETED`: 삭제
                - 복사 직후에는 항상 `DRAFT`를 반환합니다.
                """,
            example = "DRAFT",
            requiredMode = Schema.RequiredMode.REQUIRED)
        CourseStatus status,
    @Schema(
            description =
                """
                저장된 초안 편집 버전입니다.

                - 복사 직후 초기 버전은 `1`입니다.
                """,
            example = "1",
            requiredMode = Schema.RequiredMode.REQUIRED)
        long version,
    @Schema(
            description =
                """
                원본 코스에서 복사된 방문 장소 목록입니다.

                - 원본의 방문 순서(`order`)를 그대로 유지하여 오름차순으로 정렬됩니다.
                - 각 장소의 체류 시간(`stayMinutes`)은 복사 직후 `null`로 초기화됩니다.
                """,
            requiredMode = Schema.RequiredMode.REQUIRED)
        List<CoursePlaceResponse> places,
    @Schema(
            description =
                """
                복사된 코스 생성 일시입니다.

                - ISO 8601 형식(`yyyy-MM-dd'T'HH:mm:ss`)으로 반환합니다.
                """,
            example = "2026-11-19T17:32:45",
            requiredMode = Schema.RequiredMode.REQUIRED)
        LocalDateTime createdAt) {

  /**
   * 장소 목록을 방어적으로 복사합니다.
   *
   * @param courseId 새로 생성된 DRAFT 코스 식별자
   * @param originalCourseId 원본 코스 식별자
   * @param title 코스명
   * @param status 코스 상태
   * @param version 저장된 초안 버전
   * @param places 복사된 장소 목록
   * @param createdAt 생성 일시
   */
  public CopyCourseResponse {
    places = places == null ? List.of() : List.copyOf(places);
  }

  /**
   * 서비스 결과 모델로부터 응답 DTO를 생성합니다.
   *
   * @param result 코스 복사 결과 모델
   * @return 코스 복사 응답 DTO
   */
  public static CopyCourseResponse from(CopyCourseResult result) {
    return new CopyCourseResponse(
        result.courseId(),
        result.originalCourseId(),
        result.title(),
        result.status(),
        result.version(),
        result.places().stream().map(CoursePlaceResponse::from).toList(),
        result.createdAt());
  }
}
