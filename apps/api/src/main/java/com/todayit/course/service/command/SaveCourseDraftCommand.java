package com.todayit.course.service.command;

import com.todayit.course.entity.CourseTransport;
import java.util.List;

/**
 * 코스 임시저장 생성 및 갱신 명령입니다.
 *
 * @param courseId 기존 임시저장 코스 식별자, 최초 생성이면 null
 * @param conditionsPresent 조건 필드 전달 여부
 * @param conditions 조건 변경 명령, conditionsPresent가 true이고 null이면 조건 전체 초기화
 * @param placesPresent 방문 장소 목록 필드 전달 여부
 * @param places 교체할 방문 장소 목록, 생략 시 null
 * @param transportPresent 이동수단 필드 전달 여부
 * @param transport 이동수단, transportPresent가 true이고 null이면 초기화
 * @param timeEstimate 예상 이동시간 후보 명령, 생략 시 null
 */
public record SaveCourseDraftCommand(
    Integer courseId,
    boolean conditionsPresent,
    SaveCourseDraftConditionsCommand conditions,
    boolean placesPresent,
    List<SaveCourseDraftPlaceCommand> places,
    boolean transportPresent,
    CourseTransport transport,
    SaveCourseDraftTimeEstimateCommand timeEstimate) {

  /**
   * 방문 장소 목록을 방어적으로 복사합니다.
   *
   * @param courseId 기존 임시저장 코스 식별자
   * @param conditionsPresent 조건 필드 전달 여부
   * @param conditions 조건 변경 명령
   * @param placesPresent 방문 장소 목록 필드 전달 여부
   * @param places 교체할 방문 장소 목록
   * @param transportPresent 이동수단 필드 전달 여부
   * @param transport 이동수단
   * @param timeEstimate 예상 이동시간 후보 명령
   */
  public SaveCourseDraftCommand {
    places = places == null ? null : List.copyOf(places);
  }
}
