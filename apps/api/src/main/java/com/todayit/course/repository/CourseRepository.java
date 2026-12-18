package com.todayit.course.repository;

import com.todayit.course.entity.Course;
import com.todayit.course.entity.CourseStatus;
import com.todayit.course.entity.CourseTransport;
import com.todayit.course.entity.CourseVisibility;
import com.todayit.course.entity.Theme;
import jakarta.persistence.LockModeType;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** 코스 정보를 조회하고 저장하는 JPA Repository입니다. */
public interface CourseRepository extends JpaRepository<Course, Integer> {
  /**
   * 작성자의 장소 변경 요청을 직렬화하기 위해 작성자가 일치하는 코스 행만 잠그고 조회합니다.
   *
   * @param courseId 코스 식별자
   * @param memberId 인증된 작성자 식별자
   * @return 코스, 존재하지 않거나 작성자가 아니면 빈 Optional
   */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query(
      "select course from Course course "
          + "where course.courseId = :courseId and course.memberId = :memberId")
  Optional<Course> findByIdAndMemberIdForUpdate(
      @Param("courseId") int courseId, @Param("memberId") String memberId);

  /**
   * 원본 코스와 포함된 장소 목록을 한 번에 즉시 적재하여 상태 확인과 장소 조회가 동일한 스냅샷을 사용하도록 조회합니다.
   *
   * @param courseId 코스 식별자
   * @return 장소가 함께 적재된 코스, 존재하지 않으면 빈 Optional
   */
  @Query(
      "select distinct course from Course course "
          + "left join fetch course.coursePlaces "
          + "where course.courseId = :courseId")
  Optional<Course> findByIdWithPlaces(@Param("courseId") int courseId);

  /**
   * 선택한 콘셉트를 조회합니다.
   *
   * @param names 콘셉트 이름 목록
   * @return 존재하는 콘셉트 목록
   */
  @Query("select theme from Theme theme where theme.name in :names")
  List<Theme> findThemesByNames(@Param("names") List<String> names);

  /**
   * 등록된 모든 콘셉트를 식별자 오름차순으로 조회합니다.
   *
   * @return 등록된 전체 콘셉트 목록
   */
  @Query("select theme from Theme theme order by theme.themeId asc")
  List<Theme> findAllThemes();

  /**
   * 공개·확정·미삭제 코스를 지역, 콘셉트, 이동수단 필터 조건으로 페이지 단위 조회합니다.
   *
   * @param regionIds 지역 필터에 해당하는 지역 식별자 목록
   * @param regionFiltered 지역 필터 적용 여부
   * @param themeNames 콘셉트 이름 필터 목록
   * @param themeFiltered 콘셉트 필터 적용 여부
   * @param transport 이동수단 필터, 생략 시 null
   * @param pageable 페이징 및 정렬 조건
   * @return 조건에 맞는 공개 확정 코스 페이지
   */
  @Query(
      value =
          "select course from Course course "
              + "where course.status = com.todayit.course.entity.CourseStatus.ACTIVE "
              + "and course.visibility = com.todayit.course.entity.CourseVisibility.PUBLIC "
              + "and course.deletedAt is null "
              + "and (:transport is null or course.transport = :transport) "
              + "and (:regionFiltered = false or exists ("
              + "  select rc from RegionCourse rc "
              + "  where rc.course = course and rc.regionId in :regionIds)) "
              + "and (:themeFiltered = false or exists ("
              + "  select ct from CourseTheme ct "
              + "  where ct.course = course and ct.theme.name in :themeNames))",
      countQuery =
          "select count(course) from Course course "
              + "where course.status = com.todayit.course.entity.CourseStatus.ACTIVE "
              + "and course.visibility = com.todayit.course.entity.CourseVisibility.PUBLIC "
              + "and course.deletedAt is null "
              + "and (:transport is null or course.transport = :transport) "
              + "and (:regionFiltered = false or exists ("
              + "  select rc from RegionCourse rc "
              + "  where rc.course = course and rc.regionId in :regionIds)) "
              + "and (:themeFiltered = false or exists ("
              + "  select ct from CourseTheme ct "
              + "  where ct.course = course and ct.theme.name in :themeNames))")
  Page<Course> findPublicActiveCourses(
      @Param("regionIds") List<Integer> regionIds,
      @Param("regionFiltered") boolean regionFiltered,
      @Param("themeNames") List<String> themeNames,
      @Param("themeFiltered") boolean themeFiltered,
      @Param("transport") CourseTransport transport,
      Pageable pageable);

  /**
   * 공개·확정·미삭제 코스를 지역, 콘셉트, 이동수단 및 미만료 예상시간 구간 조건으로 페이지 단위 조회합니다.
   *
   * @param regionIds 지역 필터에 해당하는 지역 식별자 목록
   * @param regionFiltered 지역 필터 적용 여부
   * @param themeNames 콘셉트 이름 필터 목록
   * @param themeFiltered 콘셉트 필터 적용 여부
   * @param transport 이동수단 필터, 생략 시 null
   * @param minMinutes 하한(분, 초과), 생략 시 null
   * @param maxMinutes 상한(분, 이하), 생략 시 null
   * @param now 만료 여부 판단 기준 시각
   * @param pageable 페이징 및 정렬 조건
   * @return 조건에 맞는 공개 확정 코스 페이지
   */
  @Query(
      value =
          "select course from Course course "
              + "where course.status = com.todayit.course.entity.CourseStatus.ACTIVE "
              + "and course.visibility = com.todayit.course.entity.CourseVisibility.PUBLIC "
              + "and course.deletedAt is null "
              + "and course.estimatedTotalMinutes is not null "
              + "and course.timeExpiresAt is not null "
              + "and course.timeExpiresAt >= :now "
              + "and (:minMinutes is null or course.estimatedTotalMinutes > :minMinutes) "
              + "and (:maxMinutes is null or course.estimatedTotalMinutes <= :maxMinutes) "
              + "and (:transport is null or course.transport = :transport) "
              + "and (:regionFiltered = false or exists ("
              + "  select rc from RegionCourse rc "
              + "  where rc.course = course and rc.regionId in :regionIds)) "
              + "and (:themeFiltered = false or exists ("
              + "  select ct from CourseTheme ct "
              + "  where ct.course = course and ct.theme.name in :themeNames))",
      countQuery =
          "select count(course) from Course course "
              + "where course.status = com.todayit.course.entity.CourseStatus.ACTIVE "
              + "and course.visibility = com.todayit.course.entity.CourseVisibility.PUBLIC "
              + "and course.deletedAt is null "
              + "and course.estimatedTotalMinutes is not null "
              + "and course.timeExpiresAt is not null "
              + "and course.timeExpiresAt >= :now "
              + "and (:minMinutes is null or course.estimatedTotalMinutes > :minMinutes) "
              + "and (:maxMinutes is null or course.estimatedTotalMinutes <= :maxMinutes) "
              + "and (:transport is null or course.transport = :transport) "
              + "and (:regionFiltered = false or exists ("
              + "  select rc from RegionCourse rc "
              + "  where rc.course = course and rc.regionId in :regionIds)) "
              + "and (:themeFiltered = false or exists ("
              + "  select ct from CourseTheme ct "
              + "  where ct.course = course and ct.theme.name in :themeNames))")
  Page<Course> findPublicActiveCoursesInDuration(
      @Param("regionIds") List<Integer> regionIds,
      @Param("regionFiltered") boolean regionFiltered,
      @Param("themeNames") List<String> themeNames,
      @Param("themeFiltered") boolean themeFiltered,
      @Param("transport") CourseTransport transport,
      @Param("minMinutes") Integer minMinutes,
      @Param("maxMinutes") Integer maxMinutes,
      @Param("now") LocalDateTime now,
      Pageable pageable);

  /**
   * 공개 여부와 관계없이 해당 장소가 포함된 활성 코스에서 0분을 제외한 체류 시간 평균을 조회합니다.
   *
   * @param placeId 장소 식별자
   * @return 평균 체류 시간(분), 0분을 제외한 데이터가 없으면 null
   */
  @Query(
      "select avg(cp.stayMinute) from CoursePlace cp "
          + "where cp.placeId = :placeId and cp.stayMinute <> 0 "
          + "and cp.course.status = com.todayit.course.entity.CourseStatus.ACTIVE")
  Double findAverageStayMinutes(@Param("placeId") int placeId);

  /**
   * 특정 장소를 포함한 공개 활성 코스를 페이지 단위로 조회합니다.
   *
   * @param placeId 장소 식별자
   * @param pageable 페이지와 정렬 조건
   * @return 장소를 포함한 코스 페이지
   */
  @Query(
      value =
          "select distinct course from Course course "
              + "join course.coursePlaces coursePlace "
              + "where coursePlace.placeId = :placeId "
              + "and course.status = com.todayit.course.entity.CourseStatus.ACTIVE "
              + "and course.visibility = com.todayit.course.entity.CourseVisibility.PUBLIC",
      countQuery =
          "select count(distinct course) from Course course "
              + "join course.coursePlaces coursePlace "
              + "where coursePlace.placeId = :placeId "
              + "and course.status = com.todayit.course.entity.CourseStatus.ACTIVE "
              + "and course.visibility = com.todayit.course.entity.CourseVisibility.PUBLIC")
  Page<Course> findPublicActiveByPlaceId(@Param("placeId") int placeId, Pageable pageable);

  /**
   * 회원이 작성한 삭제되지 않은 확정·공개 코스를 페이징에 맞게 조회합니다.
   *
   * @param memberId 회원 식별자
   * @param pageable 페이징 및 정렬 조건
   * @return 코스 페이지
   */
  @Query(
      value =
          "select course from Course course "
              + "where course.memberId = :memberId "
              + "and course.status = com.todayit.course.entity.CourseStatus.ACTIVE "
              + "and course.visibility = com.todayit.course.entity.CourseVisibility.PUBLIC "
              + "and course.deletedAt is null",
      countQuery =
          "select count(course) from Course course "
              + "where course.memberId = :memberId "
              + "and course.status = com.todayit.course.entity.CourseStatus.ACTIVE "
              + "and course.visibility = com.todayit.course.entity.CourseVisibility.PUBLIC "
              + "and course.deletedAt is null")
  Page<Course> findPublicActiveByMemberId(@Param("memberId") String memberId, Pageable pageable);

  /**
   * 회원이 작성한 삭제되지 않은 임시저장(DRAFT) 코스를 최근 수정·생성순으로 페이지 조회합니다.
   *
   * @param memberId 회원 식별자
   * @param pageable 페이징 조건
   * @return 임시저장 코스 페이지
   */
  @Query(
      value =
          "select course from Course course "
              + "where course.memberId = :memberId "
              + "and course.status = com.todayit.course.entity.CourseStatus.DRAFT "
              + "and course.deletedAt is null "
              + "order by coalesce(course.updatedAt, course.createdAt) desc, course.courseId desc",
      countQuery =
          "select count(course) from Course course "
              + "where course.memberId = :memberId "
              + "and course.status = com.todayit.course.entity.CourseStatus.DRAFT "
              + "and course.deletedAt is null")
  Page<Course> findDraftsByMemberIdLatest(@Param("memberId") String memberId, Pageable pageable);

  /**
   * 회원이 작성한 삭제되지 않은 임시저장(DRAFT) 코스를 오래된 수정·생성순으로 페이지 조회합니다.
   *
   * @param memberId 회원 식별자
   * @param pageable 페이징 조건
   * @return 임시저장 코스 페이지
   */
  @Query(
      value =
          "select course from Course course "
              + "where course.memberId = :memberId "
              + "and course.status = com.todayit.course.entity.CourseStatus.DRAFT "
              + "and course.deletedAt is null "
              + "order by coalesce(course.updatedAt, course.createdAt) asc, course.courseId asc",
      countQuery =
          "select count(course) from Course course "
              + "where course.memberId = :memberId "
              + "and course.status = com.todayit.course.entity.CourseStatus.DRAFT "
              + "and course.deletedAt is null")
  Page<Course> findDraftsByMemberIdOldest(@Param("memberId") String memberId, Pageable pageable);

  /**
   * 코스의 공개 범위를 변경합니다.
   *
   * @param courseId 코스 식별자
   * @param visibility 변경할 공개 범위
   * @param updatedAt 수정 시각
   * @return 변경된 행 수
   */
  @Modifying(flushAutomatically = true, clearAutomatically = true)
  @Query(
      """
      update Course c
      set c.visibility = :visibility,
          c.updatedAt = :updatedAt
      where c.courseId = :courseId
      """)
  int updateVisibility(
      @Param("courseId") int courseId,
      @Param("visibility") CourseVisibility visibility,
      @Param("updatedAt") LocalDateTime updatedAt);

  /**
   * 코스의 상태를 변경합니다.
   *
   * @param courseId 코스 식별자
   * @param status 변경할 상태
   * @param updatedAt 수정 시각
   * @return 변경된 행 수
   */
  @Modifying(flushAutomatically = true, clearAutomatically = true)
  @Query(
      """
      update Course c
      set c.status = :status,
          c.updatedAt = :updatedAt
      where c.courseId = :courseId
      """)
  int updateStatus(
      @Param("courseId") int courseId,
      @Param("status") CourseStatus status,
      @Param("updatedAt") LocalDateTime updatedAt);

  /**
   * 코스 조회수를 1 증가시킵니다.
   *
   * @param courseId 코스 식별자
   * @return 변경된 행 수
   */
  @Modifying(flushAutomatically = true, clearAutomatically = true)
  @Query(
      """
      update Course c
      set c.viewCount = c.viewCount + 1
      where c.courseId = :courseId
      """)
  int increaseViewCount(@Param("courseId") int courseId);

  /**
   * 임시저장 코스의 생성 조건을 수정하고 기존 예상시간 스냅샷을 무효화하며 편집 버전을 1 증가시킵니다.
   *
   * @param courseId 코스 식별자
   * @param startAt 방문 시작 일시
   * @param endAt 방문 종료 일시
   * @param transport 이동수단
   * @param updatedAt 수정 시각
   * @return 변경된 행 수
   */
  @Modifying(flushAutomatically = true, clearAutomatically = true)
  @Query(
      """
      update Course c
      set c.startAt = :startAt,
          c.endAt = :endAt,
          c.transport = :transport,
          c.version = c.version + 1,
          c.totalTravelMinutes = null,
          c.estimatedTotalMinutes = null,
          c.timeEstimateVersion = null,
          c.timeCalculatedAt = null,
          c.timeExpiresAt = null,
          c.updatedAt = :updatedAt
      where c.courseId = :courseId
      """)
  int updateConditions(
      @Param("courseId") int courseId,
      @Param("startAt") LocalDateTime startAt,
      @Param("endAt") LocalDateTime endAt,
      @Param("transport") CourseTransport transport,
      @Param("updatedAt") LocalDateTime updatedAt);

  /**
   * 임시저장 코스의 이동수단, 편집 버전, 예상시간 스냅샷 및 수정 시각을 갱신합니다.
   *
   * @param courseId 코스 식별자
   * @param transport 이동수단, 미입력 시 null
   * @param version 갱신할 편집 버전
   * @param totalTravelMinutes 저장할 이동시간 합계(분), 무효화 시 null
   * @param estimatedTotalMinutes 저장할 총 예상시간(분), 미확인·무효화 시 null
   * @param timeEstimateVersion 이동시간 계산 기준 편집 버전, 무효화 시 null
   * @param timeCalculatedAt 이동시간 계산 시각, 무효화 시 null
   * @param timeExpiresAt 이동시간 만료 시각, 무효화 시 null
   * @param updatedAt 수정 시각
   * @return 변경된 행 수
   */
  @Modifying(flushAutomatically = true, clearAutomatically = true)
  @Query(
      """
      update Course c
      set c.transport = :transport,
          c.version = :version,
          c.totalTravelMinutes = :totalTravelMinutes,
          c.estimatedTotalMinutes = :estimatedTotalMinutes,
          c.timeEstimateVersion = :timeEstimateVersion,
          c.timeCalculatedAt = :timeCalculatedAt,
          c.timeExpiresAt = :timeExpiresAt,
          c.updatedAt = :updatedAt
      where c.courseId = :courseId
      """)
  int updateDraft(
      @Param("courseId") int courseId,
      @Param("transport") CourseTransport transport,
      @Param("version") long version,
      @Param("totalTravelMinutes") Integer totalTravelMinutes,
      @Param("estimatedTotalMinutes") Integer estimatedTotalMinutes,
      @Param("timeEstimateVersion") Long timeEstimateVersion,
      @Param("timeCalculatedAt") LocalDateTime timeCalculatedAt,
      @Param("timeExpiresAt") LocalDateTime timeExpiresAt,
      @Param("updatedAt") LocalDateTime updatedAt);

  /**
   * 편집 버전을 변경하지 않고 임시저장 코스의 예상 이동시간 스냅샷을 갱신합니다.
   *
   * @param courseId 코스 식별자
   * @param totalTravelMinutes 장소 간 이동시간 합계(분)
   * @param estimatedTotalMinutes 총 예상시간(분, 체류시간 미입력 시 null)
   * @param timeEstimateVersion 이동시간 계산 기준 편집 버전
   * @param timeCalculatedAt 이동시간 계산 시각
   * @param timeExpiresAt 이동시간 만료 시각
   * @param updatedAt 수정 시각
   * @return 변경된 행 수
   */
  @Modifying(flushAutomatically = true, clearAutomatically = true)
  @Query(
      """
      update Course c
      set c.totalTravelMinutes = :totalTravelMinutes,
          c.estimatedTotalMinutes = :estimatedTotalMinutes,
          c.timeEstimateVersion = :timeEstimateVersion,
          c.timeCalculatedAt = :timeCalculatedAt,
          c.timeExpiresAt = :timeExpiresAt,
          c.updatedAt = :updatedAt
      where c.courseId = :courseId
      """)
  int updateTimeEstimate(
      @Param("courseId") int courseId,
      @Param("totalTravelMinutes") int totalTravelMinutes,
      @Param("estimatedTotalMinutes") Integer estimatedTotalMinutes,
      @Param("timeEstimateVersion") long timeEstimateVersion,
      @Param("timeCalculatedAt") LocalDateTime timeCalculatedAt,
      @Param("timeExpiresAt") LocalDateTime timeExpiresAt,
      @Param("updatedAt") LocalDateTime updatedAt);

  /**
   * 코스 편집으로 기존 예상시간 스냅샷을 무효화하고 편집 버전을 1 증가시킵니다.
   *
   * @param courseId 코스 식별자
   * @param updatedAt 수정 시각
   * @return 변경된 행 수
   */
  @Modifying(flushAutomatically = true, clearAutomatically = true)
  @Query(
      """
      update Course c
      set c.version = c.version + 1,
          c.totalTravelMinutes = null,
          c.estimatedTotalMinutes = null,
          c.timeEstimateVersion = null,
          c.timeCalculatedAt = null,
          c.timeExpiresAt = null,
          c.updatedAt = :updatedAt
      where c.courseId = :courseId
      """)
  int invalidateTimeEstimate(
      @Param("courseId") int courseId, @Param("updatedAt") LocalDateTime updatedAt);

  /**
   * 코스의 이동수단을 변경하고 기존 예상시간 스냅샷을 무효화하며 편집 버전을 1 증가시킵니다.
   *
   * @param courseId 코스 식별자
   * @param transport 변경할 이동수단
   * @param updatedAt 수정 시각
   * @return 변경된 행 수
   */
  @Modifying(flushAutomatically = true, clearAutomatically = true)
  @Query(
      """
      update Course c
      set c.transport = :transport,
          c.version = c.version + 1,
          c.totalTravelMinutes = null,
          c.estimatedTotalMinutes = null,
          c.timeEstimateVersion = null,
          c.timeCalculatedAt = null,
          c.timeExpiresAt = null,
          c.updatedAt = :updatedAt
      where c.courseId = :courseId
      """)
  int updateTransport(
      @Param("courseId") int courseId,
      @Param("transport") CourseTransport transport,
      @Param("updatedAt") LocalDateTime updatedAt);

  /**
   * 임시저장 코스를 확정 상태(ACTIVE)로 전환하고 생성된 제목·소개글·방문 전 유의사항과 공개 범위를 저장합니다.
   *
   * @param courseId 코스 식별자
   * @param title 생성된 코스 제목
   * @param courseSummary 생성된 코스 소개글
   * @param beforeVisit 방문 전 유의사항 목록
   * @param status 확정 후 코스 상태 (ACTIVE)
   * @param visibility 설정할 공개 범위
   * @param updatedAt 확정 시각
   * @return 변경된 행 수
   */
  @Modifying(flushAutomatically = true, clearAutomatically = true)
  @Query(
      """
      update Course c
      set c.title = :title,
          c.courseSummary = :courseSummary,
          c.beforeVisit = :beforeVisit,
          c.confirmationRequestId = null,
          c.confirmationExpiresAt = null,
          c.status = :status,
          c.visibility = :visibility,
          c.updatedAt = :updatedAt
      where c.courseId = :courseId
      """)
  int confirmCourse(
      @Param("courseId") int courseId,
      @Param("title") String title,
      @Param("courseSummary") String courseSummary,
      @Param("beforeVisit") List<String> beforeVisit,
      @Param("status") CourseStatus status,
      @Param("visibility") CourseVisibility visibility,
      @Param("updatedAt") LocalDateTime updatedAt);

  /**
   * 현재 요청과 일치하는 확정 처리 정보만 해제합니다.
   *
   * @param courseId 코스 식별자
   * @param requestId 확정 요청 식별자
   * @return 변경된 행 수
   */
  @Modifying(clearAutomatically = true, flushAutomatically = true)
  @Query(
      """
      update Course c
      set c.confirmationRequestId = null, c.confirmationExpiresAt = null
      where c.courseId = :courseId and c.confirmationRequestId = :requestId
      """)
  int releaseConfirmation(@Param("courseId") int courseId, @Param("requestId") UUID requestId);
}
