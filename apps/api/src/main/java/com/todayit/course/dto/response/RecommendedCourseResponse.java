package com.todayit.course.dto.response;

import com.todayit.course.entity.CourseStatus;
import com.todayit.course.entity.CourseTransport;
import com.todayit.course.entity.CourseVisibility;
import com.todayit.course.service.model.RecommendedCourseResult;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 공개 확정 코스의 추천 카드 응답입니다.
 *
 * @param courseId 코스 식별자
 * @param title 저장된 코스 제목
 * @param courseSummary 저장된 소개글
 * @param places 방문 순서대로 정렬된 장소 요약 목록, 없으면 빈 목록
 * @param region 코스 지역 요약, 없으면 null
 * @param themes 콘셉트 이름 목록
 * @param durationMinutes 저장된 총 예상시간(분, 미만료), 미확인·만료 시 null
 * @param transport 이동수단 (CAR, WALKING, PUBLIC_TRANSPORT), 미확인 시 null
 * @param status 코스 상태 (ACTIVE)
 * @param visibility 공개 범위
 * @param placeCount 방문 수
 * @param likeCount 좋아요 수
 * @param createdAt 생성 시각
 * @param updatedAt 최근 공개 시각, 미확인 시 null
 */
@Schema(description = "추천 코스 카드 응답입니다.")
public record RecommendedCourseResponse(
    @Schema(description = "코스 식별자입니다.", example = "1", requiredMode = Schema.RequiredMode.REQUIRED)
        int courseId,
    @Schema(
            description =
                """
                코스 제목입니다.

                - 저장된 제목이 없으면 `null`을 반환합니다.
                """,
            example = "행궁동 로맨틱 산책 코스",
            nullable = true,
            requiredMode = Schema.RequiredMode.REQUIRED)
        String title,
    @Schema(
            description =
                """
                코스 소개글입니다.

                - 저장된 소개글이 없으면 `null`을 반환합니다.
                """,
            example = "행궁동 일대를 여유롭게 산책하는 데이트 코스입니다.",
            nullable = true,
            requiredMode = Schema.RequiredMode.REQUIRED)
        String courseSummary,
    @Schema(
            description =
                """
                코스 내 방문 장소 요약 목록입니다.

                - 방문 순서(`order`) 기준 오름차순으로 정렬됩니다.
                - 포함된 장소가 없으면 빈 배열(`[]`)을 반환합니다.
                """,
            requiredMode = Schema.RequiredMode.REQUIRED)
        List<CourseCardPlaceResponse> places,
    @Schema(
            description =
                """
                코스 행정 지역 요약 정보입니다.

                - 설정된 지역이 없으면 `null`을 반환합니다.
                """,
            nullable = true,
            requiredMode = Schema.RequiredMode.REQUIRED)
        CourseConditionRegionResponse region,
    @ArraySchema(
            arraySchema =
                @Schema(
                    description =
                        """
                        코스 콘셉트 목록입니다.

                        - 중복 없이 최대 2개까지 포함됩니다.
                        - 설정된 콘셉트가 없으면 빈 배열(`[]`)을 반환합니다.
                        - 허용 콘셉트: `조용함`, `로맨틱`, `아늑함`, `감성적`, `활기참`, `이색적`, `여유로움`, `고급스러움`, `레트로`, `자연친화적`
                        """,
                    example = "[\"로맨틱\", \"아늑함\"]",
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
                저장된 총 예상 소요시간(분)입니다.

                - 체류시간과 이동시간을 합산한 미만료 예상시간을 분 단위로 반환합니다.
                - 미확인 또는 만료 상태이면 `null`을 반환합니다.
                """,
            example = "180",
            nullable = true,
            requiredMode = Schema.RequiredMode.REQUIRED)
        Integer durationMinutes,
    @Schema(
            description =
                """
                코스의 이동수단입니다.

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
                코스 상태입니다.

                - `DRAFT`: 임시저장
                - `ACTIVE`: 확정
                - `DELETED`: 삭제
                - 추천 코스 조회에서는 항상 `ACTIVE`를 반환합니다.
                """,
            example = "ACTIVE",
            requiredMode = Schema.RequiredMode.REQUIRED)
        CourseStatus status,
    @Schema(
            description =
                """
                코스 공개 범위입니다.

                - `PUBLIC`: 전체 공개
                - `PRIVATE`: 비공개 (작성자만 조회 가능)
                - 추천 코스 조회에서는 항상 `PUBLIC`을 반환합니다.
                """,
            example = "PUBLIC",
            requiredMode = Schema.RequiredMode.REQUIRED)
        CourseVisibility visibility,
    @Schema(
            description = "코스에 포함된 총 방문 장소 수입니다.",
            example = "3",
            requiredMode = Schema.RequiredMode.REQUIRED)
        int placeCount,
    @Schema(
            description = "코스의 전체 좋아요 수입니다.",
            example = "128",
            requiredMode = Schema.RequiredMode.REQUIRED)
        long likeCount,
    @Schema(
            description =
                """
                코스 생성 일시입니다.

                - ISO 8601 형식(`yyyy-MM-dd'T'HH:mm:ss`)으로 반환합니다.
                """,
            example = "2026-10-12T10:00:00",
            requiredMode = Schema.RequiredMode.REQUIRED)
        LocalDateTime createdAt,
    @Schema(
            description =
                """
                코스 최근 수정·공개 일시입니다.

                - ISO 8601 형식(`yyyy-MM-dd'T'HH:mm:ss`)으로 반환합니다.
                - 수정·공개 이력이 없으면 `null`을 반환합니다.
                """,
            example = "2026-10-12T12:00:00",
            nullable = true,
            requiredMode = Schema.RequiredMode.REQUIRED)
        LocalDateTime updatedAt) {
  /** 장소 요약 목록과 콘셉트 목록을 방어적으로 복사합니다. */
  public RecommendedCourseResponse {
    places = places == null ? List.of() : List.copyOf(places);
    themes = themes == null ? List.of() : List.copyOf(themes);
  }

  /**
   * 추천 카드 조회 결과를 응답으로 변환합니다.
   *
   * @param result 추천 카드 결과
   * @return 추천 카드 응답
   */
  public static RecommendedCourseResponse from(RecommendedCourseResult result) {
    List<CourseCardPlaceResponse> placeResponses =
        result.places().stream().map(CourseCardPlaceResponse::from).toList();
    return new RecommendedCourseResponse(
        result.courseId(),
        result.title(),
        result.courseSummary(),
        placeResponses,
        CourseConditionRegionResponse.from(result.region()),
        result.themes(),
        result.durationMinutes(),
        result.transport(),
        CourseStatus.ACTIVE,
        CourseVisibility.PUBLIC,
        result.placeCount(),
        result.likeCount(),
        result.createdAt(),
        result.updatedAt());
  }
}
