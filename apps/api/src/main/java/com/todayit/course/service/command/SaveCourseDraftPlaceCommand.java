package com.todayit.course.service.command;

/**
 * 코스 임시저장 요청의 방문 장소 항목 명령입니다.
 *
 * @param placeId 장소 식별자
 * @param coursePlaceId 기존 방문 식별자, 새 방문이면 null
 * @param order 방문 순서 (1부터 연속)
 * @param stayMinutesPresent 체류 시간 필드 전달 여부
 * @param stayMinutes 체류 시간(분), 미입력 또는 초기화 시 null
 */
public record SaveCourseDraftPlaceCommand(
    int placeId,
    Integer coursePlaceId,
    int order,
    boolean stayMinutesPresent,
    Integer stayMinutes) {}
