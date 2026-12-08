package com.todayit.member.dto.response;

import com.todayit.course.dto.response.CourseCardPlaceResponse;
import com.todayit.course.entity.CourseStatus;
import com.todayit.course.entity.CourseVisibility;
import com.todayit.course.service.model.MyCourseCardResult;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 회원의 내 코스·스크랩 코스 목록에서 사용하는 카드 응답을 정의한다.
 *
 * @param courseId 코스 식별자
 * @param title 코스 제목
 * @param status 코스 상태
 * @param visibility 코스 공개 범위
 * @param places 방문 순서대로 정렬된 장소 요약 목록, 없으면 빈 목록
 * @param placeCount 포함된 장소 수
 * @param sidoName 시·도 이름
 * @param sigunguName 시·군·구 이름
 * @param themes 테마/콘셉트 목록
 * @param likeCount 좋아요 수
 * @param startAt 코스 시작 일시
 * @param endAt 코스 종료 일시
 * @param createdAt 생성 일시
 * @param updatedAt 수정 일시
 */
@Schema(description = "내 코스·스크랩 코스 목록 카드 응답입니다.")
public record MyCourseCardResponse(
    @Schema(description = "코스 식별자입니다.", example = "1", requiredMode = Schema.RequiredMode.REQUIRED)
        int courseId,
    @Schema(
            description =
                """
                코스 제목입니다.

                - 저장된 제목이 없으면 `null`을 반환합니다.
                """,
            example = "성수동 감성 데이트 코스",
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
                """,
            example = "PUBLIC",
            requiredMode = Schema.RequiredMode.REQUIRED)
        CourseVisibility visibility,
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
            description = "코스에 포함된 총 방문 장소 수입니다.",
            example = "3",
            requiredMode = Schema.RequiredMode.REQUIRED)
        int placeCount,
    @Schema(
            description =
                """
                코스 행정 지역의 시·도 명칭입니다.

                - 설정된 지역이 없으면 `null`을 반환합니다.
                """,
            example = "서울특별시",
            nullable = true,
            requiredMode = Schema.RequiredMode.REQUIRED)
        String sidoName,
    @Schema(
            description =
                """
                코스 행정 지역의 시·군·구 명칭입니다.

                - 시·도 단위까지만 설정되었거나 지역이 없으면 `null`을 반환합니다.
                """,
            example = "종로구",
            nullable = true,
            requiredMode = Schema.RequiredMode.REQUIRED)
        String sigunguName,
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
            description = "코스의 전체 좋아요 수입니다.",
            example = "12",
            requiredMode = Schema.RequiredMode.REQUIRED)
        long likeCount,
    @Schema(
            description =
                """
                코스 방문 시작 일시입니다.

                - ISO 8601 형식(`yyyy-MM-dd'T'HH:mm:ss`)으로 반환합니다.
                - 미설정 시 `null`을 반환합니다.
                """,
            example = "2026-11-24T10:00:00",
            nullable = true,
            requiredMode = Schema.RequiredMode.REQUIRED)
        LocalDateTime startAt,
    @Schema(
            description =
                """
                코스 방문 종료 일시입니다.

                - ISO 8601 형식(`yyyy-MM-dd'T'HH:mm:ss`)으로 반환합니다.
                - 미설정 시 `null`을 반환합니다.
                """,
            example = "2026-11-24T18:00:00",
            nullable = true,
            requiredMode = Schema.RequiredMode.REQUIRED)
        LocalDateTime endAt,
    @Schema(
            description =
                """
                코스 생성 일시입니다.

                - ISO 8601 형식(`yyyy-MM-dd'T'HH:mm:ss`)으로 반환합니다.
                """,
            example = "2026-11-24T09:00:00",
            requiredMode = Schema.RequiredMode.REQUIRED)
        LocalDateTime createdAt,
    @Schema(
            description =
                """
                코스 최근 수정 일시입니다.

                - ISO 8601 형식(`yyyy-MM-dd'T'HH:mm:ss`)으로 반환합니다.
                - 수정된 적이 없으면 `null`을 반환합니다.
                """,
            example = "2026-11-24T12:00:00",
            nullable = true,
            requiredMode = Schema.RequiredMode.REQUIRED)
        LocalDateTime updatedAt) {

  /** 장소 요약 목록과 테마 목록을 방어적으로 복사합니다. */
  public MyCourseCardResponse {
    places = places == null ? List.of() : List.copyOf(places);
    themes = themes == null ? List.of() : List.copyOf(themes);
  }

  /**
   * 코스 카드 조회 결과를 회원 API 응답으로 변환한다.
   *
   * @param result 내 코스 카드 결과 모델
   * @return 내 코스 카드 응답 DTO
   */
  public static MyCourseCardResponse from(MyCourseCardResult result) {
    List<CourseCardPlaceResponse> placeResponses =
        result.places().stream().map(CourseCardPlaceResponse::from).toList();
    return new MyCourseCardResponse(
        result.courseId(),
        result.title(),
        result.status(),
        result.visibility(),
        placeResponses,
        result.placeCount(),
        result.sidoName(),
        result.sigunguName(),
        result.themes(),
        result.likeCount(),
        result.startAt(),
        result.endAt(),
        result.createdAt(),
        result.updatedAt());
  }
}
