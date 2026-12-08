package com.todayit.course.dto.response;

import com.todayit.course.service.model.CourseCardPlaceResult;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 코스 카드 응답에 포함되는 방문 장소 요약 정보입니다.
 *
 * @param order 방문 순서 (1부터 시작)
 * @param placeId 장소 식별자
 * @param name 장소 이름
 * @param category 장소 카테고리 코드
 * @param imageUrl 장소 대표 이미지 URL, 없으면 null
 */
@Schema(description = "코스 카드 내 방문 장소 요약 정보입니다.")
public record CourseCardPlaceResponse(
    @Schema(
            description =
                """
                코스 내 방문 순서입니다.

                - `1`부터 시작하는 연속된 정수입니다.
                """,
            example = "1",
            requiredMode = Schema.RequiredMode.REQUIRED)
        int order,
    @Schema(description = "장소 식별자입니다.", example = "10", requiredMode = Schema.RequiredMode.REQUIRED)
        int placeId,
    @Schema(
            description = "장소 이름입니다.",
            example = "블루엘리펀트 스페이스 성수",
            requiredMode = Schema.RequiredMode.REQUIRED)
        String name,
    @Schema(
            description =
                """
                장소 카테고리 코드입니다.

                - `RESTAURANT`: 음식점
                - `CAFE_DESSERT`: 카페·디저트
                - `EXHIBITION_MUSEUM`: 전시·박물관
                - `PERFORMANCE`: 공연
                - `EXPERIENCE`: 체험
                - `PLAY_LEISURE`: 놀이·레저
                - `NATURE_WALK`: 자연·산책
                - `SHOPPING`: 쇼핑
                - `LANDMARK_VIEW`: 명소·전망
                """,
            allowableValues = {
              "RESTAURANT",
              "CAFE_DESSERT",
              "EXHIBITION_MUSEUM",
              "PERFORMANCE",
              "EXPERIENCE",
              "PLAY_LEISURE",
              "NATURE_WALK",
              "SHOPPING",
              "LANDMARK_VIEW"
            },
            example = "EXHIBITION_MUSEUM",
            requiredMode = Schema.RequiredMode.REQUIRED)
        String category,
    @Schema(
            description =
                """
                장소 대표 이미지 URL입니다.

                - 등록된 대표 이미지가 없으면 `null`을 반환합니다.
                """,
            example = "https://example.com/place-1.jpg",
            nullable = true,
            requiredMode = Schema.RequiredMode.REQUIRED)
        String imageUrl) {

  /**
   * 서비스 장소 요약 결과를 응답 DTO로 변환합니다.
   *
   * @param result 코스 카드 장소 요약 결과
   * @return 코스 카드 장소 요약 응답 DTO
   */
  public static CourseCardPlaceResponse from(CourseCardPlaceResult result) {
    return new CourseCardPlaceResponse(
        result.order(), result.placeId(), result.name(), result.category(), result.imageUrl());
  }
}
