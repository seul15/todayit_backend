package com.todayit.course.service.command;

import java.time.LocalDateTime;

/**
 * 코스 임시저장 요청의 조건 변경 명령입니다.
 *
 * @param regionPresent 지역 코드 필드 전달 여부
 * @param region 변경할 지역 코드, null이면 초기화
 * @param startAtPresent 시작 시각 필드 전달 여부
 * @param startAt 방문 시작 일시, null이면 초기화
 * @param endAtPresent 종료 시각 필드 전달 여부
 * @param endAt 방문 종료 일시, null이면 초기화
 * @param durationMinutesPresent 예상 소요 시간 필드 전달 여부
 * @param durationMinutes 예상 소요 시간(분)
 */
public record SaveCourseDraftConditionsCommand(
    boolean regionPresent,
    String region,
    boolean startAtPresent,
    LocalDateTime startAt,
    boolean endAtPresent,
    LocalDateTime endAt,
    boolean durationMinutesPresent,
    Integer durationMinutes) {}
