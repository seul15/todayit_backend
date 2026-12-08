package com.todayit.course.dto.request;

import com.todayit.course.entity.CourseTransport;
import com.todayit.course.entity.CourseVisibility;
import com.todayit.course.exception.CourseErrorCode;
import com.todayit.course.exception.CourseException;
import com.todayit.course.service.command.ConfirmCourseCommand;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 코스 최종 확정 요청 DTO입니다.
 *
 * @param coursePlaceIds 저장된 DRAFT의 방문 순서대로 정렬된 코스 장소 식별자 목록 (최소 2개)
 * @param transport 저장된 DRAFT와 대조할 이동수단
 * @param visibility 확정 후 설정할 공개 범위
 */
@Schema(description = "코스 최종 확정 요청")
public record ConfirmCourseRequest(
    @Schema(
            description =
                """
                저장된 DRAFT 코스의 방문 순서대로 정렬된 코스 장소 식별자(`coursePlaceId`) 목록입니다.

                - 최소 2개 이상이어야 하며 중복 없이 저장된 방문 순서와 일치해야 합니다.
                """,
            example = "[501, 502]",
            requiredMode = Schema.RequiredMode.REQUIRED)
        List<Integer> coursePlaceIds,
    @Schema(
            description = "저장된 DRAFT 코스와 대조할 이동수단입니다 (`CAR`, `WALKING`, `PUBLIC_TRANSPORT`).",
            example = "WALKING",
            requiredMode = Schema.RequiredMode.REQUIRED)
        CourseTransport transport,
    @Schema(
            description = "확정 후 적용할 코스 공개 범위입니다 (`PUBLIC`, `PRIVATE`).",
            example = "PUBLIC",
            requiredMode = Schema.RequiredMode.REQUIRED)
        CourseVisibility visibility) {

  private static final int MIN_CONFIRM_PLACE_COUNT = 2;

  /**
   * 확정 요청의 필수 필드와 형식을 검증합니다.
   *
   * @throws CourseException 방문 목록 개수·식별자 오류, 이동수단 누락, 또는 공개 범위 누락 시
   */
  public void validate() {
    if (coursePlaceIds == null || coursePlaceIds.size() < MIN_CONFIRM_PLACE_COUNT) {
      throw new CourseException(CourseErrorCode.INVALID_CONFIRM_PLACES);
    }
    Set<Integer> uniqueIds = new HashSet<>();
    for (Integer coursePlaceId : coursePlaceIds) {
      if (coursePlaceId == null || coursePlaceId < 1 || !uniqueIds.add(coursePlaceId)) {
        throw new CourseException(CourseErrorCode.INVALID_COURSE_PLACE_ID);
      }
    }
    if (transport == null) {
      throw new CourseException(CourseErrorCode.TRANSPORT_REQUIRED);
    }
    if (visibility == null) {
      throw new CourseException(CourseErrorCode.VISIBILITY_REQUIRED);
    }
  }

  /**
   * 서비스 최종 확정 명령 객체로 변환합니다.
   *
   * @param courseId 확정할 코스 식별자
   * @return 코스 최종 확정 명령
   */
  public ConfirmCourseCommand toCommand(int courseId) {
    return new ConfirmCourseCommand(courseId, coursePlaceIds, transport, visibility);
  }
}
