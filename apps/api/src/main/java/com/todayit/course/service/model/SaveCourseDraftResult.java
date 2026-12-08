package com.todayit.course.service.model;

import com.todayit.course.entity.CourseStatus;
import com.todayit.course.entity.CourseTransport;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 코스 임시저장 처리 결과 모델입니다.
 *
 * @param courseId 임시저장 코스 식별자
 * @param created 최초 생성 여부 (true이면 201 Created, false이면 200 OK)
 * @param status 코스 상태 (DRAFT)
 * @param version 저장된 편집 버전
 * @param transport 저장된 이동수단, 미입력 시 null
 * @param places 저장된 방문 장소 목록 (순서 오름차순)
 * @param savedAt 저장 시각
 */
public record SaveCourseDraftResult(
    int courseId,
    boolean created,
    CourseStatus status,
    long version,
    CourseTransport transport,
    List<SaveCourseDraftPlaceResult> places,
    LocalDateTime savedAt) {

  /**
   * 방문 장소 목록을 방어적으로 복사합니다.
   *
   * @param courseId 임시저장 코스 식별자
   * @param created 최초 생성 여부
   * @param status 코스 상태
   * @param version 저장된 편집 버전
   * @param transport 저장된 이동수단
   * @param places 저장된 방문 장소 목록
   * @param savedAt 저장 시각
   */
  public SaveCourseDraftResult {
    places = places == null ? List.of() : List.copyOf(places);
  }
}
