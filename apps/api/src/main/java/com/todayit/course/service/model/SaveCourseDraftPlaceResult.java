package com.todayit.course.service.model;

/**
 * 임시저장된 코스 방문 장소 결과 모델입니다.
 *
 * @param placeId 장소 식별자
 * @param coursePlaceId 서버가 발급하거나 유지한 방문 식별자
 * @param order 방문 순서 (1부터 연속)
 * @param stayMinutes 체류 시간(분), 미입력 시 null
 */
public record SaveCourseDraftPlaceResult(
    int placeId, int coursePlaceId, int order, Integer stayMinutes) {}
