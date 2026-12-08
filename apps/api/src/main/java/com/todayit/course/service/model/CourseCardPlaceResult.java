package com.todayit.course.service.model;

/**
 * 코스 카드에 포함되는 장소 요약 모델입니다.
 *
 * @param order 방문 순서 (1부터 시작)
 * @param placeId 장소 식별자
 * @param name 장소 이름
 * @param category 장소 카테고리 코드
 * @param imageUrl 장소 대표 이미지 URL, 없으면 null
 */
public record CourseCardPlaceResult(
    int order, int placeId, String name, String category, String imageUrl) {}
