package com.todayit.course.service.command;

import com.todayit.course.entity.CourseTransport;
import com.todayit.course.entity.CourseVisibility;
import java.util.List;

/**
 * 코스 최종 확정 요청을 서비스로 전달하는 명령 객체입니다.
 *
 * @param courseId 확정할 DRAFT 코스 식별자
 * @param coursePlaceIds 방문 순서대로 정렬된 코스 장소 식별자 목록 (최소 2개)
 * @param transport 저장된 이동수단 대조 값
 * @param visibility 확정 후 설정할 공개 범위
 */
public record ConfirmCourseCommand(
    int courseId,
    List<Integer> coursePlaceIds,
    CourseTransport transport,
    CourseVisibility visibility) {

  /**
   * 코스 장소 식별자 목록을 방어적으로 복사합니다.
   *
   * @param courseId 확정할 DRAFT 코스 식별자
   * @param coursePlaceIds 방문 순서대로 정렬된 코스 장소 식별자 목록
   * @param transport 저장된 이동수단 대조 값
   * @param visibility 확정 후 설정할 공개 범위
   */
  public ConfirmCourseCommand {
    coursePlaceIds = coursePlaceIds == null ? List.of() : List.copyOf(coursePlaceIds);
  }
}
