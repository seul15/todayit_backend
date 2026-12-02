package com.todayit.course.service;

/** 코스 변경 요청에서 회원의 활성 상태를 확인하기 위한 서비스 계약입니다. */
public interface CourseMemberQueryService {

  /**
   * 회원 행을 잠그고 코스 변경이 가능한 활성 회원인지 확인합니다.
   *
   * <p>코스 변경 트랜잭션이 종료될 때까지 회원 탈퇴와 동시에 진행되지 않도록 합니다.
   *
   * @param memberId 요청 회원 식별자
   */
  void validateActiveMemberForUpdate(String memberId);
}
