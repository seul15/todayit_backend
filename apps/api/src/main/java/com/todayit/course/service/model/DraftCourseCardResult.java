package com.todayit.course.service.model;

import com.todayit.course.entity.CourseStatus;
import com.todayit.course.entity.CourseTransport;
import com.todayit.region.service.model.RegionSummaryResult;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 임시저장 코스 목록 조회의 단일 코스 카드 결과 모델입니다.
 *
 * @param courseId 코스 식별자
 * @param status 코스 상태 (DRAFT)
 * @param version 저장된 초안 버전
 * @param region 코스 지역 요약 정보, 없으면 null
 * @param transport 저장된 이동수단, 미입력 시 null
 * @param startAt 방문 시작 일시, 미입력 시 null
 * @param endAt 방문 종료 일시, 미입력 시 null
 * @param placeCount 포함된 방문 장소 수
 * @param places 방문 순서 오름차순으로 정렬된 장소 목록
 * @param createdAt 최초 생성 일시
 * @param updatedAt 최근 임시저장 일시, 미수정 시 null
 */
public record DraftCourseCardResult(
    int courseId,
    CourseStatus status,
    long version,
    RegionSummaryResult region,
    CourseTransport transport,
    LocalDateTime startAt,
    LocalDateTime endAt,
    int placeCount,
    List<CoursePlaceDetailResult> places,
    LocalDateTime createdAt,
    LocalDateTime updatedAt) {

  /**
   * 장소 목록을 방어적으로 복사합니다.
   *
   * @param courseId 코스 식별자
   * @param status 코스 상태
   * @param version 저장된 초안 버전
   * @param region 코스 지역 요약 정보
   * @param transport 저장된 이동수단
   * @param startAt 방문 시작 일시
   * @param endAt 방문 종료 일시
   * @param placeCount 포함된 방문 장소 수
   * @param places 방문 순서 오름차순으로 정렬된 장소 목록
   * @param createdAt 최초 생성 일시
   * @param updatedAt 최근 임시저장 일시
   */
  public DraftCourseCardResult {
    places = places == null ? List.of() : List.copyOf(places);
  }
}
