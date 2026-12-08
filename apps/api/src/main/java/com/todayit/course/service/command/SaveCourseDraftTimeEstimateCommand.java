package com.todayit.course.service.command;

import java.time.LocalDateTime;

/**
 * 코스 임시저장 요청의 예상 이동시간 후보 명령입니다.
 *
 * @param basedOnVersion 이동시간 계산 기준이 된 초안 편집 버전
 * @param totalTravelMinutes 장소 간 이동시간 합계(분)
 * @param calculatedAt 이동시간 계산 시각
 */
public record SaveCourseDraftTimeEstimateCommand(
    long basedOnVersion, int totalTravelMinutes, LocalDateTime calculatedAt) {}
