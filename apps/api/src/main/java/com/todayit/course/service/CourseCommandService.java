package com.todayit.course.service;

import com.todayit.course.ai.CourseSummaryGenerationResult;
import com.todayit.course.entity.Course;
import com.todayit.course.entity.CoursePlace;
import com.todayit.course.entity.CourseStatus;
import com.todayit.course.entity.CourseTheme;
import com.todayit.course.entity.CourseTransport;
import com.todayit.course.entity.CourseVisibility;
import com.todayit.course.entity.RegionCourse;
import com.todayit.course.entity.Theme;
import com.todayit.course.exception.CourseErrorCode;
import com.todayit.course.exception.CourseException;
import com.todayit.course.repository.CourseMemberLikeRepository;
import com.todayit.course.repository.CourseRepository;
import com.todayit.course.repository.CourseScrapRepository;
import com.todayit.course.service.command.AddCoursePlaceCommand;
import com.todayit.course.service.command.ConfirmCourseCommand;
import com.todayit.course.service.command.CreateCourseCommand;
import com.todayit.course.service.command.SaveCourseDraftCommand;
import com.todayit.course.service.command.SaveCourseDraftConditionsCommand;
import com.todayit.course.service.command.SaveCourseDraftPlaceCommand;
import com.todayit.course.service.command.SaveCourseDraftTimeEstimateCommand;
import com.todayit.course.service.command.UpdateCourseConditionsCommand;
import com.todayit.course.service.command.UpdateCoursePlaceOrdersCommand;
import com.todayit.course.service.model.AddCoursePlaceEntities;
import com.todayit.course.service.model.ConfirmCourseResult;
import com.todayit.course.service.model.CourseConfirmPreparation;
import com.todayit.course.service.model.CourseLikeResult;
import com.todayit.course.service.model.CourseScrapResult;
import com.todayit.course.service.model.CreateCourseResult;
import com.todayit.course.service.model.SaveCourseDraftPlaceResult;
import com.todayit.course.service.model.SaveCourseDraftResult;
import com.todayit.course.service.model.UpdateCourseTransportResult;
import com.todayit.course.service.model.UpdateCourseVisibilityResult;
import com.todayit.region.exception.RegionException;
import com.todayit.region.service.RegionQueryService;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 코스의 생성 조건과 분류 관계를 저장합니다. */
@Service
public class CourseCommandService {

  private static final Logger LOG = LoggerFactory.getLogger(CourseCommandService.class);

  /** 한 코스 내 동일한 장소의 최대 중복 허용 개수입니다. */
  public static final int MAX_PLACE_DUPLICATION_COUNT = 2;

  /** 임시저장 시 새 방문 항목에 기본으로 적용하는 체류 시간(분)입니다. */
  public static final int DEFAULT_DRAFT_STAY_MINUTES = 30;

  /** 저장된 예상 이동시간의 기본 유효 기간(시간)입니다. */
  public static final long TIME_ESTIMATE_TTL_HOURS = 24L;

  private static final int MIN_CONFIRM_PLACE_COUNT = 2;
  private static final int MAX_CONFIRM_TITLE_LENGTH = 40;
  private static final int MAX_CONFIRM_THEMES_COUNT = 2;
  private static final int MAX_CONFIRM_SUMMARY_LENGTH = 350;
  private static final int MAX_CONFIRM_BEFORE_VISIT_COUNT = 5;
  private static final int MAX_CONFIRM_BEFORE_VISIT_ITEM_LENGTH = 100;

  private final CourseRepository courseRepository;
  private final CourseMemberLikeRepository courseMemberLikeRepository;
  private final CourseScrapRepository courseScrapRepository;
  private final RegionQueryService regionQueryService;

  /**
   * 코스 저장소와 지역 조회 서비스를 받습니다.
   *
   * @param courseRepository 코스 저장소
   * @param courseMemberLikeRepository 코스 회원 좋아요 저장소
   * @param courseScrapRepository 코스 스크랩 저장소
   * @param regionQueryService 행정 지역 조회 서비스
   */
  public CourseCommandService(
      CourseRepository courseRepository,
      CourseMemberLikeRepository courseMemberLikeRepository,
      CourseScrapRepository courseScrapRepository,
      RegionQueryService regionQueryService) {
    this.courseRepository = courseRepository;
    this.courseMemberLikeRepository = courseMemberLikeRepository;
    this.courseScrapRepository = courseScrapRepository;
    this.regionQueryService = regionQueryService;
  }

  /**
   * 입력 조건과 분류 관계를 함께 저장합니다.
   *
   * @param memberId 인증된 작성자 식별자
   * @param command 검증된 생성 조건
   * @return 생성 결과
   * @throws CourseException 지원하지 않는 콘셉트가 포함된 경우
   */
  @Transactional
  public CreateCourseResult createCourse(String memberId, CreateCourseCommand command) {
    List<Theme> themes = courseRepository.findThemesByNames(command.themes());
    if (themes.size() != command.themes().size()) {
      throw new CourseException(CourseErrorCode.UNSUPPORTED_THEME);
    }
    Course course =
        Course.createDraft(
            memberId,
            command.title(),
            command.transport(),
            command.startAt(),
            command.endAt(),
            themes,
            LocalDateTime.now());
    Course savedCourse = courseRepository.save(course);
    LOG.info(
        "코스 DRAFT 저장: courseId={}, transport={}, themeCount={}",
        savedCourse.getCourseId(),
        savedCourse.getTransport(),
        themes.size());
    return CreateCourseResult.from(savedCourse);
  }

  /**
   * 코스 행을 잠근 뒤 새 장소를 추가하고 저장합니다.
   *
   * @param memberId 인증된 작성자 식별자
   * @param command 코스 장소 추가 조건
   * @return 추가된 장소 및 전체 장소 엔티티 묶음
   * @throws CourseException 코스가 없거나 작성자가 아닌 경우 / 이미 동일 장소가 최대 중복 개수(2개)만큼 존재하는 경우
   */
  @Transactional
  public AddCoursePlaceEntities addPlace(String memberId, AddCoursePlaceCommand command) {
    Course course =
        courseRepository
            .findByIdAndMemberIdForUpdate(command.courseId(), memberId)
            .orElseThrow(() -> new CourseException(CourseErrorCode.NOT_FOUND));
    if (!course.getMemberId().equals(memberId)
        || course.getDeletedAt() != null
        || course.getStatus() == CourseStatus.DELETED) {
      throw new CourseException(CourseErrorCode.NOT_FOUND);
    }

    if (command.order() != null) {
      List<CoursePlace> shiftedPlaces = shiftOrdersToNegative(course, command.order());
      if (!shiftedPlaces.isEmpty()) {
        courseRepository.flush();
        restoreShiftedOrders(shiftedPlaces);
      }
    }

    CoursePlace coursePlace =
        addPlace(course, command.placeId(), command.order(), command.stayMinutes());
    Course savedCourse = courseRepository.saveAndFlush(course);
    CoursePlace persistedPlace =
        savedCourse.getCoursePlaces().stream()
            .filter(
                cp ->
                    cp.getPlaceId() == coursePlace.getPlaceId()
                        && cp.getOrder() == coursePlace.getOrder())
            .findFirst()
            .orElse(coursePlace);
    List<CoursePlace> savedPlaces = List.copyOf(savedCourse.getCoursePlaces());
    courseRepository.invalidateTimeEstimate(command.courseId(), LocalDateTime.now());

    LOG.info(
        "코스 장소 추가 저장: courseId={}, coursePlaceId={}, placeId={}, order={}, stayMinutes={}",
        command.courseId(),
        persistedPlace.getCoursePlaceId(),
        persistedPlace.getPlaceId(),
        persistedPlace.getOrder(),
        persistedPlace.getStayMinute());
    return new AddCoursePlaceEntities(persistedPlace, savedPlaces);
  }

  /**
   * 코스 행을 잠근 뒤 장소들의 방문 순서를 일괄 변경합니다.
   *
   * @param memberId 인증된 작성자 식별자
   * @param command 순서 변경 조건
   * @return 변경된 전체 코스 장소 목록
   * @throws CourseException 코스가 없거나 작성자가 아닌 경우 / 전달된 장소 목록이 유효하지 않은 경우
   */
  @Transactional
  public List<CoursePlace> updatePlaceOrders(
      String memberId, UpdateCoursePlaceOrdersCommand command) {
    Course course =
        courseRepository
            .findByIdAndMemberIdForUpdate(command.courseId(), memberId)
            .orElseThrow(() -> new CourseException(CourseErrorCode.NOT_FOUND));
    if (!course.getMemberId().equals(memberId)
        || course.getDeletedAt() != null
        || course.getStatus() == CourseStatus.DELETED) {
      throw new CourseException(CourseErrorCode.NOT_FOUND);
    }
    reorderPlaces(course, command.coursePlaceIds());
    courseRepository.flush();
    confirmReorder(course);
    Course savedCourse = courseRepository.saveAndFlush(course);
    List<CoursePlace> savedPlaces = List.copyOf(savedCourse.getCoursePlaces());
    courseRepository.invalidateTimeEstimate(command.courseId(), LocalDateTime.now());
    LOG.info("코스 장소 순서 변경 저장: courseId={}, placeCount={}", command.courseId(), savedPlaces.size());
    return savedPlaces;
  }

  /**
   * 코스 행을 잠근 뒤 특정 장소를 삭제하고 남은 장소들의 순서를 재조정합니다.
   *
   * @param memberId 인증된 작성자 식별자
   * @param courseId 코스 식별자
   * @param coursePlaceId 삭제할 코스 장소 식별자
   * @return 삭제 후 재정렬된 남은 코스 장소 목록
   * @throws CourseException 코스가 없거나 작성자가 아닌 경우, 또는 이미 삭제된 코스인 경우 / 코스 내에 해당 장소가 없는 경우
   */
  @Transactional
  public List<CoursePlace> removePlace(String memberId, int courseId, int coursePlaceId) {
    Course course =
        courseRepository
            .findByIdAndMemberIdForUpdate(courseId, memberId)
            .orElseThrow(() -> new CourseException(CourseErrorCode.NOT_FOUND));
    if (!course.getMemberId().equals(memberId)
        || course.getDeletedAt() != null
        || course.getStatus() == CourseStatus.DELETED) {
      throw new CourseException(CourseErrorCode.NOT_FOUND);
    }
    CoursePlace targetPlace =
        course.getCoursePlaces().stream()
            .filter(cp -> cp.getCoursePlaceId() == coursePlaceId)
            .findFirst()
            .orElseThrow(() -> new CourseException(CourseErrorCode.COURSE_PLACE_NOT_FOUND));

    List<CoursePlace> subsequentPlaces = shiftOrdersToNegativeForRemoval(course, targetPlace);
    course.getCoursePlaces().remove(targetPlace);
    if (!subsequentPlaces.isEmpty()) {
      courseRepository.flush();
      restoreShiftedOrdersForRemoval(subsequentPlaces);
    }
    Course savedCourse = courseRepository.saveAndFlush(course);
    List<CoursePlace> remainingPlaces = List.copyOf(savedCourse.getCoursePlaces());
    courseRepository.invalidateTimeEstimate(courseId, LocalDateTime.now());
    LOG.info(
        "코스 장소 삭제 저장: courseId={}, coursePlaceId={}, remainingPlaceCount={}",
        courseId,
        coursePlaceId,
        remainingPlaces.size());
    return remainingPlaces;
  }

  /**
   * 코스 행을 잠근 뒤 작성자 확인 후 코스와 관련 연관 데이터를 데이터베이스에서 영구 삭제합니다.
   *
   * @param memberId 인증된 작성자 식별자
   * @param courseId 삭제할 코스 식별자
   * @throws CourseException 코스가 없거나 작성자가 아닌 경우, 또는 이미 삭제된 코스인 경우
   */
  @Transactional
  public void deleteCourse(String memberId, int courseId) {
    Course course =
        courseRepository
            .findByIdAndMemberIdForUpdate(courseId, memberId)
            .orElseThrow(() -> new CourseException(CourseErrorCode.NOT_FOUND));
    if (!course.getMemberId().equals(memberId)
        || course.getDeletedAt() != null
        || course.getStatus() == CourseStatus.DELETED) {
      throw new CourseException(CourseErrorCode.NOT_FOUND);
    }
    courseRepository.delete(course);
    courseRepository.flush();
    LOG.info("코스 영구 삭제 저장: courseId={}", courseId);
  }

  /**
   * 확정된 원본 코스를 복사하여 새로운 DRAFT 코스를 생성합니다.
   *
   * @param memberId 인증된 요청 회원 식별자
   * @param courseId 복사할 원본 코스 식별자
   * @return 생성된 DRAFT 코스 엔티티
   * @throws CourseException 코스가 없거나 삭제되었거나 타인의 비공개 코스인 경우 / DRAFT 상태의 코스를 복사하려는 경우
   */
  @Transactional
  public Course copyCourse(String memberId, int courseId) {
    Course sourceCourse =
        courseRepository
            .findByIdWithPlaces(courseId)
            .filter(c -> c.getDeletedAt() == null && c.getStatus() != CourseStatus.DELETED)
            .orElseThrow(() -> new CourseException(CourseErrorCode.NOT_FOUND));

    // 타인의 비공개 코스는 존재 여부를 노출하지 않기 위해 404 처리
    if (sourceCourse.getVisibility() == CourseVisibility.PRIVATE
        && !sourceCourse.getMemberId().equals(memberId)) {
      throw new CourseException(CourseErrorCode.NOT_FOUND);
    }

    // DRAFT 상태의 코스는 복사 대상에서 제외 (본인 DRAFT 포함)
    if (sourceCourse.getStatus() == CourseStatus.DRAFT) {
      throw new CourseException(CourseErrorCode.CANNOT_COPY_DRAFT);
    }

    if (!canCopy(sourceCourse, memberId)) {
      throw new CourseException(CourseErrorCode.NOT_FOUND);
    }

    Course copiedDraft = Course.createCopyDraft(memberId, sourceCourse, LocalDateTime.now());
    Course savedCourse = courseRepository.save(copiedDraft);
    LOG.info(
        "코스 복사 저장: originalCourseId={}, copiedCourseId={}, placeCount={}",
        courseId,
        savedCourse.getCourseId(),
        savedCourse.getCoursePlaces().size());
    return savedCourse;
  }

  /**
   * 특정 회원이 대상 코스를 복사할 수 있는지 검증합니다.
   *
   * @param course 검증할 코스
   * @param memberId 요청 회원 식별자
   * @return 복사 가능 여부
   */
  private boolean canCopy(Course course, String memberId) {
    if (course.getDeletedAt() != null || course.getStatus() != CourseStatus.ACTIVE) {
      return false;
    }
    if (course.getVisibility() == CourseVisibility.PUBLIC) {
      return true;
    }
    return course.getMemberId().equals(memberId);
  }

  /**
   * 코스에 새 장소를 검증 후 추가합니다.
   *
   * @param course 대상 코스 엔티티
   * @param placeId 추가할 장소 식별자
   * @param targetOrder 지정할 방문 순서, null이면 맨 뒤에 추가
   * @param stayMinute 체류 시간(분), null 허용
   * @return 생성된 CoursePlace 엔티티
   * @throws CourseException 동일 장소가 2개를 초과하는 경우
   */
  private CoursePlace addPlace(
      Course course, int placeId, Integer targetOrder, Integer stayMinute) {
    long placeCount =
        course.getCoursePlaces().stream().filter(cp -> cp.getPlaceId() == placeId).count();
    if (placeCount >= MAX_PLACE_DUPLICATION_COUNT) {
      throw new CourseException(CourseErrorCode.MAX_PLACE_DUPLICATION_EXCEEDED);
    }
    int maxOrder =
        course.getCoursePlaces().stream().mapToInt(CoursePlace::getOrder).max().orElse(0);
    int assignedOrder =
        (targetOrder == null || targetOrder > maxOrder) ? maxOrder + 1 : Math.max(1, targetOrder);
    CoursePlace newCoursePlace = CoursePlace.create(course, placeId, assignedOrder, stayMinute);
    course.getCoursePlaces().add(newCoursePlace);
    return newCoursePlace;
  }

  /**
   * 코스 장소들의 순서를 새로운 순서 목록대로 임시 음수 순서로 설정합니다.
   *
   * @param course 대상 코스 엔티티
   * @param newOrderPlaceIds 새로운 방문 순서대로 나열된 코스 장소 식별자 목록
   * @throws CourseException 목록이 비어 있거나 기존 장소 목록과 일치하지 않는 경우
   */
  private void reorderPlaces(Course course, List<Integer> newOrderPlaceIds) {
    List<CoursePlace> places = course.getCoursePlaces();
    if (newOrderPlaceIds == null
        || newOrderPlaceIds.size() != places.size()
        || new HashSet<>(newOrderPlaceIds).size() != places.size()) {
      throw new CourseException(CourseErrorCode.INVALID_ORDER);
    }
    Map<Integer, CoursePlace> placeMap =
        places.stream()
            .collect(Collectors.toMap(CoursePlace::getCoursePlaceId, Function.identity()));
    for (int i = 0; i < newOrderPlaceIds.size(); i++) {
      int coursePlaceId = newOrderPlaceIds.get(i);
      CoursePlace target = placeMap.get(coursePlaceId);
      if (target == null) {
        throw new CourseException(CourseErrorCode.INVALID_ORDER);
      }
      target.setOrder(-(i + 1));
    }
  }

  /**
   * 임시 음수 순서로 변경된 장소들의 순서를 확정 양수 순서로 전환합니다.
   *
   * @param course 대상 코스 엔티티
   */
  private void confirmReorder(Course course) {
    for (CoursePlace cp : course.getCoursePlaces()) {
      cp.setOrder(-cp.getOrder());
    }
  }

  /**
   * 특정 순서 이상의 장소들을 임시 음수 순서로 변경합니다.
   *
   * @param course 대상 코스 엔티티
   * @param targetOrder 기준 순서
   * @return 임시 음수 순서로 변경된 장소 목록
   */
  private List<CoursePlace> shiftOrdersToNegative(Course course, int targetOrder) {
    int assignedOrder = Math.max(1, targetOrder);
    List<CoursePlace> targets =
        course.getCoursePlaces().stream().filter(cp -> cp.getOrder() >= assignedOrder).toList();
    for (CoursePlace cp : targets) {
      cp.setOrder(-cp.getOrder());
    }
    return targets;
  }

  /**
   * 음수 임시 순서로 변경된 장소들의 순서를 1씩 뒤로 밀린 양수 순서로 복원합니다.
   *
   * @param shiftedPlaces 임시 음수 순서로 변경된 장소 목록
   */
  private void restoreShiftedOrders(List<CoursePlace> shiftedPlaces) {
    for (CoursePlace cp : shiftedPlaces) {
      cp.setOrder(-cp.getOrder() + 1);
    }
  }

  /**
   * 장소 삭제 시 삭제 대상 장소의 뒤에 위치한 장소들을 임시 음수 순서로 변경합니다.
   *
   * @param course 대상 코스 엔티티
   * @param targetPlace 삭제 대상 장소 엔티티
   * @return 임시 음수 순서로 변경된 장소 목록
   */
  private List<CoursePlace> shiftOrdersToNegativeForRemoval(
      Course course, CoursePlace targetPlace) {
    List<CoursePlace> subsequentPlaces =
        course.getCoursePlaces().stream()
            .filter(cp -> cp.getOrder() > targetPlace.getOrder())
            .toList();

    for (CoursePlace cp : subsequentPlaces) {
      cp.setOrder(-cp.getOrder());
    }
    return subsequentPlaces;
  }

  /**
   * 음수 임시 순서로 변경된 장소들의 순서를 1씩 앞당긴 양수 순서로 복원합니다.
   *
   * @param shiftedPlaces 임시 음수 순서로 변경된 장소 목록
   */
  private void restoreShiftedOrdersForRemoval(List<CoursePlace> shiftedPlaces) {
    for (CoursePlace cp : shiftedPlaces) {
      cp.setOrder(-cp.getOrder() - 1);
    }
  }

  /**
   * 코스에 좋아요를 등록하고 최신 좋아요 수를 반환합니다.
   *
   * @param courseId 코스 식별자
   * @param memberId 회원 식별자
   * @return 코스 좋아요 결과
   * @throws CourseException 코스가 존재하지 않거나, 삭제되었거나, 임시저장이거나, 타인의 비공개 코스인 경우 / 이미 좋아요를 누른 경우
   */
  @Transactional
  public CourseLikeResult likeCourse(int courseId, String memberId) {
    Course course =
        courseRepository
            .findById(courseId)
            .orElseThrow(() -> new CourseException(CourseErrorCode.NOT_FOUND));
    validateCourseForLike(course, memberId);

    int insertedCount;
    try {
      insertedCount = courseMemberLikeRepository.insertIfAbsent(memberId, courseId);
    } catch (DataIntegrityViolationException e) {
      if (isCourseForeignKeyViolation(e)) {
        throw new CourseException(CourseErrorCode.NOT_FOUND);
      }
      throw e;
    }
    if (insertedCount == 0) {
      throw new CourseException(CourseErrorCode.ALREADY_LIKED);
    }

    long likeCount = courseMemberLikeRepository.countByCourseId(courseId);
    LOG.info("코스 좋아요 저장: courseId={}, likeCount={}", courseId, likeCount);
    return new CourseLikeResult(courseId, true, likeCount);
  }

  /**
   * 코스를 스크랩하고 최신 활성 스크랩 수를 반환합니다.
   *
   * @param courseId 코스 식별자
   * @param memberId 회원 식별자
   * @return 코스 스크랩 결과
   * @throws CourseException 코스가 존재하지 않거나, 삭제되었거나, 임시저장이거나, 타인의 비공개 코스인 경우 / 이미 스크랩한 경우
   */
  @Transactional
  public CourseScrapResult scrapCourse(int courseId, String memberId) {
    Course course =
        courseRepository
            .findById(courseId)
            .orElseThrow(() -> new CourseException(CourseErrorCode.NOT_FOUND));
    validateCourseForLike(course, memberId);

    if (courseScrapRepository.existsByMemberIdAndCourseCourseIdAndActiveTrueAndDeletedFalse(
        memberId, courseId)) {
      throw new CourseException(CourseErrorCode.ALREADY_SCRAPPED);
    }

    int upsertedCount;
    try {
      upsertedCount = courseScrapRepository.upsertByMemberIdAndCourseId(memberId, courseId);
    } catch (DataIntegrityViolationException e) {
      if (isCourseForeignKeyViolation(e)) {
        throw new CourseException(CourseErrorCode.NOT_FOUND);
      }
      throw e;
    }
    if (upsertedCount == 0) {
      throw new CourseException(CourseErrorCode.ALREADY_SCRAPPED);
    }

    long scrapCount = courseScrapRepository.countActiveByCourseId(courseId);
    LOG.info("코스 스크랩 저장: courseId={}, scrapCount={}", courseId, scrapCount);
    return new CourseScrapResult(courseId, true, scrapCount);
  }

  /**
   * 코스의 스크랩을 취소하고 최신 활성 스크랩 수를 반환합니다.
   *
   * @param courseId 코스 식별자
   * @param memberId 회원 식별자
   * @return 코스 스크랩 취소 결과
   * @throws CourseException 코스가 존재하지 않거나, 삭제되었거나, 임시저장이거나, 타인의 비공개 코스인 경우
   */
  @Transactional
  public CourseScrapResult cancelCourseScrap(int courseId, String memberId) {
    Course course =
        courseRepository
            .findById(courseId)
            .orElseThrow(() -> new CourseException(CourseErrorCode.NOT_FOUND));
    validateCourseForLike(course, memberId);

    int cancelledCount = courseScrapRepository.cancelByMemberIdAndCourseId(memberId, courseId);
    long scrapCount = courseScrapRepository.countActiveByCourseId(courseId);
    LOG.info(
        "코스 스크랩 취소 저장: courseId={}, cancelledCount={}, scrapCount={}",
        courseId,
        cancelledCount,
        scrapCount);
    return new CourseScrapResult(courseId, false, scrapCount);
  }

  /**
   * 확정된 코스의 공개 범위를 변경합니다.
   *
   * @param memberId 인증된 작성자 식별자
   * @param courseId 코스 식별자
   * @param visibility 변경할 공개 범위
   * @return 변경된 공개 범위 결과
   * @throws CourseException 코스가 없거나 삭제되었거나 작성자가 아닌 경우 / 임시저장 코스인 경우
   */
  @Transactional
  public UpdateCourseVisibilityResult updateCourseVisibility(
      String memberId, int courseId, CourseVisibility visibility) {
    Course course =
        courseRepository
            .findByIdAndMemberIdForUpdate(courseId, memberId)
            .filter(c -> c.getDeletedAt() == null && c.getStatus() != CourseStatus.DELETED)
            .orElseThrow(() -> new CourseException(CourseErrorCode.NOT_FOUND));

    if (course.getStatus() == CourseStatus.DRAFT) {
      throw new CourseException(CourseErrorCode.CANNOT_CHANGE_DRAFT_VISIBILITY);
    }

    LocalDateTime now = LocalDateTime.now();
    courseRepository.updateVisibility(courseId, visibility, now);

    LOG.info("코스 공개 범위 변경 저장: courseId={}, visibility={}", courseId, visibility);
    return new UpdateCourseVisibilityResult(course.getCourseId(), visibility, now);
  }

  /**
   * 활성 코스의 좋아요 등록을 허용하며, 다른 회원의 비공개 코스에는 조회 실패와 같은 오류를 반환한다.
   *
   * @param course 좋아요 등록 대상 코스
   * @param memberId 좋아요를 등록하는 회원 식별자
   * @throws CourseException 코스가 삭제됐거나 비활성이거나 회원에게 공개되지 않았을 때
   */
  private void validateCourseForLike(Course course, String memberId) {
    if (course.getDeletedAt() != null || course.getStatus() != CourseStatus.ACTIVE) {
      throw new CourseException(CourseErrorCode.NOT_FOUND);
    }
    if (course.getVisibility() == CourseVisibility.PRIVATE
        && !course.getMemberId().equals(memberId)) {
      throw new CourseException(CourseErrorCode.NOT_FOUND);
    }
  }

  /**
   * 임시저장(DRAFT) 코스의 생성 조건을 수정합니다.
   *
   * @param memberId 인증된 작성자 식별자
   * @param command 코스 생성 조건 수정 명령
   * @return 수정된 코스 엔티티
   * @throws CourseException 코스가 없거나 작성자가 아닌 경우 / 코스가 DRAFT 상태가 아닌 경우 / 지역 코드 또는 일정 조건이 유효하지 않은 경우
   */
  @Transactional
  public Course updateCourseConditions(String memberId, UpdateCourseConditionsCommand command) {
    Course course =
        courseRepository
            .findByIdAndMemberIdForUpdate(command.courseId(), memberId)
            .filter(c -> c.getDeletedAt() == null && c.getStatus() != CourseStatus.DELETED)
            .orElseThrow(() -> new CourseException(CourseErrorCode.NOT_FOUND));

    if (course.getStatus() != CourseStatus.DRAFT) {
      throw new CourseException(CourseErrorCode.CANNOT_EDIT_ACTIVE_COURSE);
    }

    LocalDateTime startAt = command.startAt() != null ? command.startAt() : course.getStartAt();
    LocalDateTime endAt = command.endAt() != null ? command.endAt() : course.getEndAt();

    if (command.durationMinutes() != null) {
      if (startAt == null) {
        throw new CourseException(CourseErrorCode.START_AT_REQUIRED);
      }
      endAt = startAt.plusMinutes(command.durationMinutes());
    }

    if (startAt != null && endAt != null && !endAt.isAfter(startAt)) {
      throw new CourseException(CourseErrorCode.INVALID_END_AT);
    }

    if (command.region() != null && !command.region().isBlank()) {
      String regionCode = command.region().strip();
      List<Integer> regionIds;
      try {
        if (regionCode.length() == 2) {
          regionIds = regionQueryService.findRegionIds(regionCode, null);
        } else if (regionCode.length() == 5) {
          String sidoCode = regionCode.substring(0, 2);
          String sigunguCode = regionCode.substring(2);
          regionIds = regionQueryService.findRegionIds(sidoCode, sigunguCode);
        } else if (regionCode.length() == 3) {
          regionIds = regionQueryService.findRegionIds(null, regionCode);
          if (regionQueryService.hasMultipleSidos(regionIds)) {
            throw new CourseException(CourseErrorCode.INVALID_REGION);
          }
        } else {
          throw new CourseException(CourseErrorCode.INVALID_REGION);
        }
      } catch (RegionException e) {
        throw new CourseException(CourseErrorCode.INVALID_REGION);
      }
      course.getRegions().clear();
      for (Integer regionId : regionIds) {
        course.getRegions().add(RegionCourse.create(course, regionId));
      }
      courseRepository.saveAndFlush(course);
    }

    CourseTransport transport =
        command.transport() != null ? command.transport() : course.getTransport();
    LocalDateTime now = LocalDateTime.now();

    courseRepository.updateConditions(command.courseId(), startAt, endAt, transport, now);

    LOG.info(
        "코스 생성 조건 변경 저장: courseId={}, transport={}, regionCount={}",
        command.courseId(),
        transport,
        course.getRegions().size());
    return courseRepository
        .findByIdAndMemberIdForUpdate(command.courseId(), memberId)
        .orElseThrow(() -> new CourseException(CourseErrorCode.NOT_FOUND));
  }

  /**
   * 임시저장(DRAFT) 코스를 최초 생성하거나 기존 DRAFT 코스를 병합 규칙에 따라 갱신합니다.
   *
   * @param memberId 인증된 작성자 식별자
   * @param command 검증된 임시저장 명령
   * @return 임시저장 결과 (최초 생성 시 created=true, 갱신 시 created=false)
   * @throws CourseException 코스가 없거나 작성자가 아닌 경우 / 확정된 코스인 경우 / 조건 또는 방문 장소 목록이 유효하지 않은 경우
   */
  @Transactional
  public SaveCourseDraftResult saveDraft(String memberId, SaveCourseDraftCommand command) {
    if (command.timeEstimate() != null) {
      return saveDraftTimeEstimate(memberId, command);
    }
    if (command.courseId() == null) {
      return createDraftFromSave(memberId, command);
    }
    return updateExistingDraft(memberId, command);
  }

  private SaveCourseDraftResult saveDraftTimeEstimate(
      String memberId, SaveCourseDraftCommand command) {
    if (command.courseId() == null
        || command.conditionsPresent()
        || command.placesPresent()
        || command.transportPresent()) {
      throw new CourseException(CourseErrorCode.INVALID_TIME_ESTIMATE);
    }
    Course course =
        courseRepository
            .findByIdAndMemberIdForUpdate(command.courseId(), memberId)
            .filter(c -> c.getDeletedAt() == null && c.getStatus() != CourseStatus.DELETED)
            .orElseThrow(() -> new CourseException(CourseErrorCode.NOT_FOUND));

    if (course.getStatus() != CourseStatus.DRAFT) {
      throw new CourseException(CourseErrorCode.CANNOT_EDIT_ACTIVE_COURSE);
    }

    List<SaveCourseDraftPlaceResult> savedPlaces =
        toSavedDraftPlaceResults(course.getCoursePlaces());
    SaveCourseDraftTimeEstimateCommand estimate = command.timeEstimate();

    if (estimate.basedOnVersion() != course.getVersion()) {
      LocalDateTime savedAt =
          course.getUpdatedAt() != null ? course.getUpdatedAt() : course.getCreatedAt();
      LOG.info(
          "코스 임시저장 예상 이동시간 폐기 (버전 불일치): courseId={}, currentVersion={}, basedOnVersion={}",
          course.getCourseId(),
          course.getVersion(),
          estimate.basedOnVersion());
      return new SaveCourseDraftResult(
          course.getCourseId(),
          false,
          CourseStatus.DRAFT,
          course.getVersion(),
          course.getTransport(),
          savedPlaces,
          savedAt);
    }

    Integer estimatedTotalMinutes =
        calculateEstimatedTotalMinutes(course.getCoursePlaces(), estimate.totalTravelMinutes());
    LocalDateTime expiresAt = estimate.calculatedAt().plusHours(TIME_ESTIMATE_TTL_HOURS);
    LocalDateTime now = LocalDateTime.now();

    courseRepository.updateTimeEstimate(
        course.getCourseId(),
        estimate.totalTravelMinutes(),
        estimatedTotalMinutes,
        course.getVersion(),
        estimate.calculatedAt(),
        expiresAt,
        now);

    LOG.info(
        "코스 임시저장 예상 이동시간 저장 완료: courseId={}, version={}, totalTravelMinutes={}, estimatedTotalMinutes={}",
        course.getCourseId(),
        course.getVersion(),
        estimate.totalTravelMinutes(),
        estimatedTotalMinutes);
    return new SaveCourseDraftResult(
        course.getCourseId(),
        false,
        CourseStatus.DRAFT,
        course.getVersion(),
        course.getTransport(),
        savedPlaces,
        now);
  }

  private SaveCourseDraftResult createDraftFromSave(
      String memberId, SaveCourseDraftCommand command) {
    if (!command.placesPresent() || command.places() == null || command.places().isEmpty()) {
      throw new CourseException(CourseErrorCode.INVALID_DRAFT_PLACES);
    }
    LocalDateTime startAt = null;
    LocalDateTime endAt = null;
    List<Integer> regionIds = List.of();

    if (command.conditionsPresent() && command.conditions() != null) {
      SaveCourseDraftConditionsCommand conditions = command.conditions();
      if (conditions.startAtPresent()) {
        startAt = conditions.startAt();
      }
      if (conditions.endAtPresent()) {
        endAt = conditions.endAt();
      }
      if (conditions.durationMinutesPresent() && conditions.durationMinutes() != null) {
        if (startAt == null) {
          throw new CourseException(CourseErrorCode.START_AT_REQUIRED);
        }
        endAt = startAt.plusMinutes(conditions.durationMinutes());
      }
      if (conditions.regionPresent() && conditions.region() != null) {
        regionIds = resolveRegionIds(conditions.region());
      }
    }
    if (startAt != null && endAt != null && !endAt.isAfter(startAt)) {
      throw new CourseException(CourseErrorCode.INVALID_END_AT);
    }

    CourseTransport transport = command.transportPresent() ? command.transport() : null;
    LocalDateTime now = LocalDateTime.now();
    Course course = Course.createDraftForSave(memberId, transport, startAt, endAt, now);

    for (Integer regionId : regionIds) {
      course.getRegions().add(RegionCourse.create(course, regionId));
    }
    for (SaveCourseDraftPlaceCommand placeCommand : command.places()) {
      if (placeCommand.coursePlaceId() != null) {
        throw new CourseException(CourseErrorCode.INVALID_COURSE_PLACE_ID);
      }
      int stayMinute =
          placeCommand.stayMinutes() != null
              ? placeCommand.stayMinutes()
              : DEFAULT_DRAFT_STAY_MINUTES;
      course
          .getCoursePlaces()
          .add(
              CoursePlace.create(course, placeCommand.placeId(), placeCommand.order(), stayMinute));
    }

    Course savedCourse = courseRepository.saveAndFlush(course);
    List<SaveCourseDraftPlaceResult> savedPlaces =
        toSavedDraftPlaceResults(savedCourse.getCoursePlaces());

    LOG.info(
        "코스 임시저장 최초 생성 완료: courseId={}, version={}, transport={}, placeCount={}",
        savedCourse.getCourseId(),
        savedCourse.getVersion(),
        savedCourse.getTransport(),
        savedPlaces.size());
    return new SaveCourseDraftResult(
        savedCourse.getCourseId(),
        true,
        savedCourse.getStatus(),
        savedCourse.getVersion(),
        savedCourse.getTransport(),
        savedPlaces,
        now);
  }

  private SaveCourseDraftResult updateExistingDraft(
      String memberId, SaveCourseDraftCommand command) {
    Course course =
        courseRepository
            .findByIdAndMemberIdForUpdate(command.courseId(), memberId)
            .filter(c -> c.getDeletedAt() == null && c.getStatus() != CourseStatus.DELETED)
            .orElseThrow(() -> new CourseException(CourseErrorCode.NOT_FOUND));

    if (course.getStatus() != CourseStatus.DRAFT) {
      throw new CourseException(CourseErrorCode.CANNOT_EDIT_ACTIVE_COURSE);
    }
    if (command.placesPresent() && command.places() == null) {
      throw new CourseException(CourseErrorCode.INVALID_DRAFT_PLACES);
    }

    LocalDateTime startAt = course.getStartAt();
    LocalDateTime endAt = course.getEndAt();
    boolean shouldUpdateRegions = false;
    List<Integer> resolvedRegionIds = List.of();

    if (command.conditionsPresent()) {
      SaveCourseDraftConditionsCommand conditions = command.conditions();
      if (conditions == null) {
        startAt = null;
        endAt = null;
        shouldUpdateRegions = true;
      } else {
        if (conditions.startAtPresent()) {
          startAt = conditions.startAt();
        }
        if (conditions.endAtPresent()) {
          endAt = conditions.endAt();
        }
        if (conditions.durationMinutesPresent() && conditions.durationMinutes() != null) {
          if (startAt == null) {
            throw new CourseException(CourseErrorCode.START_AT_REQUIRED);
          }
          endAt = startAt.plusMinutes(conditions.durationMinutes());
        }
        if (conditions.regionPresent()) {
          shouldUpdateRegions = true;
          resolvedRegionIds =
              conditions.region() == null ? List.of() : resolveRegionIds(conditions.region());
        }
      }
    }
    if (startAt != null && endAt != null && !endAt.isAfter(startAt)) {
      throw new CourseException(CourseErrorCode.INVALID_END_AT);
    }

    CourseTransport transport =
        command.transportPresent() ? command.transport() : course.getTransport();
    boolean transportChanged = !Objects.equals(course.getTransport(), transport);
    boolean placesRouteChanged =
        command.placesPresent() && hasRouteChanged(course.getCoursePlaces(), command.places());
    boolean shouldInvalidateTimeEstimate = transportChanged || placesRouteChanged;

    if (command.placesPresent()) {
      Map<Integer, CoursePlace> existingById =
          course.getCoursePlaces().stream()
              .collect(Collectors.toMap(CoursePlace::getCoursePlaceId, Function.identity()));
      Set<Integer> retainedIds = new HashSet<>();
      for (SaveCourseDraftPlaceCommand placeCommand : command.places()) {
        if (placeCommand.coursePlaceId() != null) {
          CoursePlace existingPlace = existingById.get(placeCommand.coursePlaceId());
          if (existingPlace == null
              || existingPlace.getPlaceId() != placeCommand.placeId()
              || !retainedIds.add(placeCommand.coursePlaceId())) {
            throw new CourseException(CourseErrorCode.INVALID_COURSE_PLACE_ID);
          }
        }
      }

      if (shouldUpdateRegions) {
        replaceCourseRegions(course, resolvedRegionIds);
      }

      course.getCoursePlaces().removeIf(cp -> !retainedIds.contains(cp.getCoursePlaceId()));
      for (CoursePlace remainingPlace : course.getCoursePlaces()) {
        remainingPlace.setOrder(-remainingPlace.getOrder());
      }
      courseRepository.saveAndFlush(course);

      for (SaveCourseDraftPlaceCommand placeCommand : command.places()) {
        if (placeCommand.coursePlaceId() != null) {
          CoursePlace existingPlace = existingById.get(placeCommand.coursePlaceId());
          existingPlace.setOrder(placeCommand.order());
          if (placeCommand.stayMinutesPresent()) {
            existingPlace.setStayMinute(placeCommand.stayMinutes());
          }
        } else {
          int stayMinute =
              placeCommand.stayMinutes() != null
                  ? placeCommand.stayMinutes()
                  : DEFAULT_DRAFT_STAY_MINUTES;
          course
              .getCoursePlaces()
              .add(
                  CoursePlace.create(
                      course, placeCommand.placeId(), placeCommand.order(), stayMinute));
        }
      }
      courseRepository.saveAndFlush(course);
    } else if (shouldUpdateRegions) {
      replaceCourseRegions(course, resolvedRegionIds);
      courseRepository.saveAndFlush(course);
    }

    List<SaveCourseDraftPlaceResult> savedPlaces =
        toSavedDraftPlaceResults(course.getCoursePlaces());
    long nextVersion = course.getVersion() + 1L;
    Integer nextTotalTravelMinutes = null;
    Integer nextEstimatedTotalMinutes = null;
    Long nextTimeEstimateVersion = null;
    LocalDateTime nextTimeCalculatedAt = null;
    LocalDateTime nextTimeExpiresAt = null;
    if (!shouldInvalidateTimeEstimate && course.getTotalTravelMinutes() != null) {
      nextTotalTravelMinutes = course.getTotalTravelMinutes();
      nextEstimatedTotalMinutes =
          calculateEstimatedTotalMinutes(course.getCoursePlaces(), course.getTotalTravelMinutes());
      nextTimeEstimateVersion = course.getTimeEstimateVersion();
      nextTimeCalculatedAt = course.getTimeCalculatedAt();
      nextTimeExpiresAt = course.getTimeExpiresAt();
    }
    LocalDateTime now = LocalDateTime.now();
    courseRepository.updateDraft(
        course.getCourseId(),
        startAt,
        endAt,
        transport,
        nextVersion,
        nextTotalTravelMinutes,
        nextEstimatedTotalMinutes,
        nextTimeEstimateVersion,
        nextTimeCalculatedAt,
        nextTimeExpiresAt,
        now);

    LOG.info(
        "코스 임시저장 갱신 완료: courseId={}, version={}, transport={}, placeCount={}",
        course.getCourseId(),
        nextVersion,
        transport,
        savedPlaces.size());
    return new SaveCourseDraftResult(
        course.getCourseId(), false, CourseStatus.DRAFT, nextVersion, transport, savedPlaces, now);
  }

  private boolean hasRouteChanged(
      List<CoursePlace> existingPlaces, List<SaveCourseDraftPlaceCommand> incomingPlaces) {
    if (existingPlaces.size() != incomingPlaces.size()) {
      return true;
    }
    List<CoursePlace> sortedExisting =
        existingPlaces.stream().sorted(Comparator.comparingInt(CoursePlace::getOrder)).toList();
    List<SaveCourseDraftPlaceCommand> sortedIncoming =
        incomingPlaces.stream()
            .sorted(Comparator.comparingInt(SaveCourseDraftPlaceCommand::order))
            .toList();
    for (int index = 0; index < sortedExisting.size(); index++) {
      CoursePlace existing = sortedExisting.get(index);
      SaveCourseDraftPlaceCommand incoming = sortedIncoming.get(index);
      if (incoming.coursePlaceId() == null
          || existing.getCoursePlaceId() != incoming.coursePlaceId()
          || existing.getPlaceId() != incoming.placeId()
          || existing.getOrder() != incoming.order()) {
        return true;
      }
    }
    return false;
  }

  private Integer calculateEstimatedTotalMinutes(
      List<CoursePlace> coursePlaces, int totalTravelMinutes) {
    if (coursePlaces.isEmpty()) {
      return null;
    }
    long totalStayMinutes = 0L;
    for (CoursePlace coursePlace : coursePlaces) {
      if (coursePlace.getStayMinute() == null) {
        return null;
      }
      totalStayMinutes += coursePlace.getStayMinute();
    }
    long estimatedTotal = totalStayMinutes + totalTravelMinutes;
    if (estimatedTotal > Integer.MAX_VALUE) {
      throw new CourseException(CourseErrorCode.INVALID_TIME_ESTIMATE);
    }
    return (int) estimatedTotal;
  }

  private List<Integer> resolveRegionIds(String regionCode) {
    String strippedRegion = regionCode.strip();
    try {
      if (strippedRegion.length() == 2) {
        return regionQueryService.findRegionIds(strippedRegion, null);
      }
      if (strippedRegion.length() == 5) {
        String sidoCode = strippedRegion.substring(0, 2);
        String sigunguCode = strippedRegion.substring(2);
        return regionQueryService.findRegionIds(sidoCode, sigunguCode);
      }
      if (strippedRegion.length() == 3) {
        List<Integer> regionIds = regionQueryService.findRegionIds(null, strippedRegion);
        if (regionQueryService.hasMultipleSidos(regionIds)) {
          throw new CourseException(CourseErrorCode.INVALID_REGION);
        }
        return regionIds;
      }
      throw new CourseException(CourseErrorCode.INVALID_REGION);
    } catch (RegionException e) {
      throw new CourseException(CourseErrorCode.INVALID_REGION);
    }
  }

  private void replaceCourseRegions(Course course, List<Integer> regionIds) {
    course.getRegions().clear();
    for (Integer regionId : regionIds) {
      course.getRegions().add(RegionCourse.create(course, regionId));
    }
  }

  private List<SaveCourseDraftPlaceResult> toSavedDraftPlaceResults(
      List<CoursePlace> coursePlaces) {
    return coursePlaces.stream()
        .sorted(Comparator.comparingInt(CoursePlace::getOrder))
        .map(
            cp ->
                new SaveCourseDraftPlaceResult(
                    cp.getPlaceId(), cp.getCoursePlaceId(), cp.getOrder(), cp.getStayMinute()))
        .toList();
  }

  /**
   * 임시저장(DRAFT) 코스의 이동수단을 변경합니다.
   *
   * @param memberId 인증된 작성자 식별자
   * @param courseId 코스 식별자
   * @param transport 변경할 이동수단
   * @return 변경된 이동수단 결과
   * @throws CourseException 코스가 없거나 삭제되었거나 작성자가 아닌 경우 / 확정(ACTIVE) 상태의 코스인 경우
   */
  @Transactional
  public UpdateCourseTransportResult updateCourseTransport(
      String memberId, int courseId, CourseTransport transport) {
    Course course =
        courseRepository
            .findByIdAndMemberIdForUpdate(courseId, memberId)
            .filter(c -> c.getDeletedAt() == null && c.getStatus() != CourseStatus.DELETED)
            .orElseThrow(() -> new CourseException(CourseErrorCode.NOT_FOUND));

    if (course.getStatus() != CourseStatus.DRAFT) {
      throw new CourseException(CourseErrorCode.CANNOT_EDIT_ACTIVE_COURSE);
    }

    LocalDateTime now = LocalDateTime.now();
    courseRepository.updateTransport(courseId, transport, now);

    LOG.info("코스 이동수단 변경 저장: courseId={}, transport={}", courseId, transport);
    return new UpdateCourseTransportResult(course.getCourseId(), transport);
  }

  /**
   * 코스 최종 확정 전에 작성자 소유 DRAFT 코스를 잠그고 저장된 방문 순서와 이동수단을 대조합니다.
   *
   * @param memberId 인증된 작성자 식별자
   * @param command 코스 최종 확정 명령
   * @return 검증 및 잠금이 완료된 확정 준비 정보
   * @throws CourseException 코스가 없거나 작성자가 아닌 경우, 이미 확정된 경우, 또는 저장된 DRAFT 정보와 불일치하는 경우
   */
  @Transactional
  public CourseConfirmPreparation prepareConfirmation(
      String memberId, ConfirmCourseCommand command) {
    Course course = loadDraftForConfirm(command.courseId(), memberId);

    if (course.getTransport() == null || course.getTransport() != command.transport()) {
      throw new CourseException(CourseErrorCode.INVALID_CONFIRM_TRANSPORT);
    }

    List<CoursePlace> sortedPlaces =
        course.getCoursePlaces().stream()
            .sorted(Comparator.comparingInt(CoursePlace::getOrder))
            .toList();
    if (sortedPlaces.size() < MIN_CONFIRM_PLACE_COUNT
        || sortedPlaces.size() != command.coursePlaceIds().size()) {
      throw new CourseException(CourseErrorCode.INVALID_CONFIRM_PLACES);
    }

    Map<Integer, Integer> placeCounts = new HashMap<>();
    List<CourseConfirmPreparation.VisitSnapshot> visits = new ArrayList<>();
    for (int index = 0; index < sortedPlaces.size(); index++) {
      CoursePlace stored = sortedPlaces.get(index);
      int requestedCoursePlaceId = command.coursePlaceIds().get(index);
      if (stored.getCoursePlaceId() != requestedCoursePlaceId) {
        throw new CourseException(CourseErrorCode.INVALID_CONFIRM_PLACES);
      }
      int nextCount = placeCounts.getOrDefault(stored.getPlaceId(), 0) + 1;
      if (nextCount > MAX_PLACE_DUPLICATION_COUNT) {
        throw new CourseException(CourseErrorCode.MAX_PLACE_DUPLICATION_EXCEEDED);
      }
      placeCounts.put(stored.getPlaceId(), nextCount);
      visits.add(
          new CourseConfirmPreparation.VisitSnapshot(
              stored.getCoursePlaceId(),
              stored.getPlaceId(),
              stored.getOrder(),
              stored.getStayMinute()));
    }

    List<String> allowedThemes =
        courseRepository.findAllThemes().stream().map(Theme::getName).toList();

    LOG.info(
        "코스 최종 확정 사전 검증 완료: courseId={}, visitCount={}, transport={}",
        course.getCourseId(),
        visits.size(),
        course.getTransport());
    return new CourseConfirmPreparation(
        course.getCourseId(), course.getTransport(), visits, allowedThemes);
  }

  /**
   * 생성된 제목·콘셉트·소개글·방문 전 유의사항을 검증한 뒤 코스를 ACTIVE 상태로 확정 저장합니다.
   *
   * @param memberId 인증된 작성자 식별자
   * @param command 코스 최종 확정 명령
   * @param generated 생성된 코스 소개 결과
   * @return 최종 확정 결과
   * @throws CourseException 생성 결과가 정책 범위를 벗어나거나 대상 코스가 확정 불가능한 경우
   */
  @Transactional
  public ConfirmCourseResult completeConfirmation(
      String memberId, ConfirmCourseCommand command, CourseSummaryGenerationResult generated) {
    if (generated == null) {
      throw new CourseException(CourseErrorCode.AI_GENERATION_FAILED);
    }
    String normalizedTitle = normalizeGeneratedText(generated.title(), MAX_CONFIRM_TITLE_LENGTH);
    String normalizedSummary =
        normalizeGeneratedText(generated.courseSummary(), MAX_CONFIRM_SUMMARY_LENGTH);
    List<String> normalizedThemeNames = normalizeGeneratedThemes(generated.themes());
    List<String> normalizedBeforeVisit = normalizeGeneratedBeforeVisit(generated.beforeVisit());

    Course course = loadDraftForConfirm(command.courseId(), memberId);
    List<Theme> resolvedThemes = resolveGeneratedThemes(normalizedThemeNames);

    course.getThemes().clear();
    for (Theme theme : resolvedThemes) {
      course.getThemes().add(CourseTheme.create(course, theme));
    }
    courseRepository.saveAndFlush(course);

    LocalDateTime confirmedAt = LocalDateTime.now();
    courseRepository.confirmCourse(
        course.getCourseId(),
        normalizedTitle,
        normalizedSummary,
        normalizedBeforeVisit,
        CourseStatus.ACTIVE,
        command.visibility(),
        confirmedAt);

    LOG.info(
        "코스 최종 확정 저장 완료: courseId={}, visibility={}, themeCount={}, beforeVisitCount={}",
        course.getCourseId(),
        command.visibility(),
        normalizedThemeNames.size(),
        normalizedBeforeVisit.size());
    return new ConfirmCourseResult(
        course.getCourseId(),
        normalizedTitle,
        normalizedThemeNames,
        normalizedSummary,
        CourseStatus.ACTIVE,
        command.visibility(),
        confirmedAt,
        normalizedBeforeVisit);
  }

  private Course loadDraftForConfirm(int courseId, String memberId) {
    Course course =
        courseRepository
            .findByIdAndMemberIdForUpdate(courseId, memberId)
            .filter(c -> c.getDeletedAt() == null && c.getStatus() != CourseStatus.DELETED)
            .orElseThrow(() -> new CourseException(CourseErrorCode.NOT_FOUND));
    if (course.getStatus() != CourseStatus.DRAFT) {
      throw new CourseException(CourseErrorCode.ALREADY_CONFIRMED);
    }
    return course;
  }

  private String normalizeGeneratedText(String text, int maxLength) {
    if (text == null) {
      throw new CourseException(CourseErrorCode.AI_GENERATION_FAILED);
    }
    String stripped = text.strip();
    if (stripped.isEmpty() || stripped.length() > maxLength) {
      throw new CourseException(CourseErrorCode.AI_GENERATION_FAILED);
    }
    return stripped;
  }

  private List<String> normalizeGeneratedThemes(List<String> themes) {
    if (themes == null || themes.isEmpty()) {
      return List.of();
    }
    if (themes.size() > MAX_CONFIRM_THEMES_COUNT) {
      throw new CourseException(CourseErrorCode.AI_GENERATION_FAILED);
    }
    List<String> normalized = new ArrayList<>();
    Set<String> unique = new HashSet<>();
    for (String theme : themes) {
      if (theme == null || theme.isBlank()) {
        throw new CourseException(CourseErrorCode.AI_GENERATION_FAILED);
      }
      String stripped = theme.strip();
      if (!unique.add(stripped)) {
        throw new CourseException(CourseErrorCode.AI_GENERATION_FAILED);
      }
      normalized.add(stripped);
    }
    return normalized;
  }

  private List<Theme> resolveGeneratedThemes(List<String> themeNames) {
    if (themeNames.isEmpty()) {
      return List.of();
    }
    List<Theme> foundThemes = courseRepository.findThemesByNames(themeNames);
    Map<String, Theme> themeMap =
        foundThemes.stream().collect(Collectors.toMap(Theme::getName, Function.identity()));
    if (themeMap.size() != themeNames.size()) {
      throw new CourseException(CourseErrorCode.AI_GENERATION_FAILED);
    }
    List<Theme> ordered = new ArrayList<>();
    for (String themeName : themeNames) {
      Theme theme = themeMap.get(themeName);
      if (theme == null) {
        throw new CourseException(CourseErrorCode.AI_GENERATION_FAILED);
      }
      ordered.add(theme);
    }
    return ordered;
  }

  private List<String> normalizeGeneratedBeforeVisit(List<String> beforeVisit) {
    if (beforeVisit == null || beforeVisit.isEmpty()) {
      return List.of();
    }
    if (beforeVisit.size() > MAX_CONFIRM_BEFORE_VISIT_COUNT) {
      throw new CourseException(CourseErrorCode.AI_GENERATION_FAILED);
    }
    List<String> normalized = new ArrayList<>();
    for (String item : beforeVisit) {
      normalized.add(normalizeGeneratedText(item, MAX_CONFIRM_BEFORE_VISIT_ITEM_LENGTH));
    }
    return normalized;
  }

  /**
   * 좋아요·스크랩 저장에서 코스 참조가 사라진 경우를 다른 무결성 위반과 구분한다.
   *
   * @param e 반응 저장에서 발생한 무결성 위반 예외
   * @return 원인 예외의 메시지에 코스 외래 키 제약 이름이 있으면 true
   */
  private boolean isCourseForeignKeyViolation(DataIntegrityViolationException e) {
    Throwable current = e;
    while (current != null) {
      String message = current.getMessage();
      if (message != null) {
        String lower = message.toLowerCase();
        if (lower.contains("fk_course_member_like_course")
            || lower.contains("fk_course_scrap_course")) {
          return true;
        }
      }
      current = current.getCause();
    }
    return false;
  }
}
