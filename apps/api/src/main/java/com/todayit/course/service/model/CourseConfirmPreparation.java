package com.todayit.course.service.model;

import com.todayit.course.entity.CourseTransport;
import java.util.List;

/**
 * 코스 최종 확정 전 검증 및 잠금이 완료된 준비 정보입니다.
 *
 * @param courseId 확정 대상 코스 식별자
 * @param transport 저장된 이동수단
 * @param visits 방문 순서대로 정렬된 방문 스냅샷 목록
 * @param allowedThemes 서버에 등록된 허용 콘셉트 이름 목록
 */
public record CourseConfirmPreparation(
    int courseId,
    CourseTransport transport,
    List<VisitSnapshot> visits,
    List<String> allowedThemes) {

  /**
   * 방문 목록과 허용 콘셉트 목록을 방어적으로 복사합니다.
   *
   * @param courseId 확정 대상 코스 식별자
   * @param transport 저장된 이동수단
   * @param visits 방문 스냅샷 목록
   * @param allowedThemes 허용 콘셉트 이름 목록
   */
  public CourseConfirmPreparation {
    visits = visits == null ? List.of() : List.copyOf(visits);
    allowedThemes = allowedThemes == null ? List.of() : List.copyOf(allowedThemes);
  }

  /**
   * 확정 대상 코스의 개별 방문 항목 스냅샷입니다.
   *
   * @param coursePlaceId 코스 방문 항목 식별자
   * @param placeId 장소 식별자
   * @param order 방문 순서 (1부터 시작)
   * @param stayMinutes 체류시간(분), 미입력 시 null
   */
  public record VisitSnapshot(int coursePlaceId, int placeId, int order, Integer stayMinutes) {}
}
