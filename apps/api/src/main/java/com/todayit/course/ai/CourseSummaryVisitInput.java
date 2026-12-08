package com.todayit.course.ai;

/**
 * 코스 소개 AI 생성에 전달되는 개별 방문 장소 정보입니다.
 *
 * @param coursePlaceId 코스 방문 항목 식별자
 * @param placeId 장소 식별자
 * @param name 장소명
 * @param category 장소 카테고리
 * @param address 장소 주소
 * @param order 방문 순서 (1부터 시작)
 * @param stayMinutes 계획된 체류시간(분), 미입력 시 null
 */
public record CourseSummaryVisitInput(
    int coursePlaceId,
    int placeId,
    String name,
    String category,
    String address,
    int order,
    Integer stayMinutes) {}
