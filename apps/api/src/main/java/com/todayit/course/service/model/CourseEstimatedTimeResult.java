package com.todayit.course.service.model;

import java.time.LocalDateTime;

/**
 * 코스 예상시간 조회 결과 모델입니다.
 *
 * @param totalStayMinutes 저장된 방문별 체류시간 합계(분), 방문이 없거나 체류시간이 하나라도 미입력이면 null
 * @param totalTravelMinutes 저장된 장소 간 이동시간 합계(분), 미확인 시 null
 * @param estimatedTotalMinutes 총 예상시간(체류시간 합계 + 이동시간 합계, 분), 계산 불가 시 null
 * @param basedOnVersion 예상시간이 기준하는 코스 버전
 * @param calculatedAt 예상시간 계산 시각, 미계산 시 null
 * @param expiresAt 예상시간 만료 시각, 미계산 시 null
 */
public record CourseEstimatedTimeResult(
    Integer totalStayMinutes,
    Integer totalTravelMinutes,
    Integer estimatedTotalMinutes,
    long basedOnVersion,
    LocalDateTime calculatedAt,
    LocalDateTime expiresAt) {}
