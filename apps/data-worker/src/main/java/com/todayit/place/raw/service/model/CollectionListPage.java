package com.todayit.place.raw.service.model;

import java.util.List;

/**
 * 검증한 목록 페이지의 재개 정보다.
 *
 * @param nextCursor 다음 페이지 커서, 마지막 페이지면 빈 문자열
 * @param totalCount 조회 시작 시 공급원이 보고한 전체 항목 수
 * @param sourceIds 이 페이지에서 확인한 공급원 장소 ID
 * @param coversLaterDates 요청일 이후에 수정된 항목이 있었는지 여부
 */
public record CollectionListPage(
    String nextCursor, long totalCount, List<String> sourceIds, boolean coversLaterDates) {

  /** 목록 검증에 사용할 장소 ID를 고정한다. */
  public CollectionListPage {
    sourceIds = List.copyOf(sourceIds);
  }
}
