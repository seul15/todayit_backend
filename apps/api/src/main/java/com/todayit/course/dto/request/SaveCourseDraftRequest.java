package com.todayit.course.dto.request;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonSetter;
import com.todayit.course.entity.CourseTransport;
import com.todayit.course.exception.CourseErrorCode;
import com.todayit.course.exception.CourseException;
import com.todayit.course.service.command.SaveCourseDraftCommand;
import com.todayit.course.service.command.SaveCourseDraftConditionsCommand;
import com.todayit.course.service.command.SaveCourseDraftPlaceCommand;
import com.todayit.course.service.command.SaveCourseDraftTimeEstimateCommand;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 코스 임시저장 생성 및 갱신 요청 DTO입니다. */
@Schema(
    description =
        """
        코스 임시저장(`DRAFT`) 생성 또는 갱신 요청입니다.

        - 최초 저장 시 `courseId`를 생략하고 첫 방문을 포함한 `places`를 전달합니다 (`201 Created`).
        - 기존 `DRAFT` 갱신 시 발급받은 `courseId`를 전달하며, 생략한 필드는 유지됩니다 (`200 OK`).
        - `places`는 전달 시 전체 방문 목록을 교체하며, 생략 시 유지, `[]`는 전체 삭제, `null`은 오류입니다.
        - AI 생성 필드(`title`, `themes`, `courseSummary`, `beforeVisit`)와 확정 전 `visibility`는 전달할 수 없습니다.
        """)
public class SaveCourseDraftRequest {

  private static final int MAX_PLACE_DUPLICATION_COUNT = 2;

  @Schema(
      description =
          """
          기존 임시저장 코스 식별자입니다.

          - 최초 저장 시 생략하거나 `null`로 전달하여 새 ID를 발급받습니다.
          - 기존 `DRAFT` 갱신 시 발급받은 `courseId`를 전달합니다.
          """,
      example = "101",
      requiredMode = Schema.RequiredMode.NOT_REQUIRED,
      nullable = true)
  private Integer courseId;

  @Schema(
      description = "코스 조건(지역·방문 일시·예상 소요 시간) 정보입니다. 생략 시 유지, `null` 전달 시 조건을 초기화합니다.",
      requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  private SaveCourseDraftConditionsRequest conditions;

  private boolean conditionsPresent;

  @Schema(
      description =
          """
          코스 방문 장소 목록입니다.

          - 최초 저장 시 최소 1개 이상의 방문 항목이 필수입니다.
          - 갱신 시 전달하면 전체 방문 목록을 교체합니다 (기존 `coursePlaceId` 유지, 새 방문은 서버가 발급).
          - 생략 시 기존 방문 목록 유지, `[]` 전달 시 전체 삭제, `null` 전달 시 오류를 반환합니다.
          """,
      requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  private List<SaveCourseDraftPlaceRequest> places;

  private boolean placesPresent;

  @Schema(
      description =
          """
          코스 이동수단입니다.

          - `CAR`: 자동차
          - `WALKING`: 도보
          - `PUBLIC_TRANSPORT`: 대중교통
          - 생략 시 기존 이동수단을 유지하며, `null` 전달 시 초기화합니다.
          """,
      example = "WALKING",
      requiredMode = Schema.RequiredMode.NOT_REQUIRED,
      nullable = true)
  private CourseTransport transport;

  private boolean transportPresent;

  @Schema(
      description =
          """
          FE에서 계산한 장소 간 예상 이동시간 후보 정보입니다.

          - 최신 임시저장 완료 후 `courseId`와 함께 별도 전송하며 `conditions`, `places`, `transport` 수정과 혼합할 수 없습니다.
          - `basedOnVersion`이 서버의 현재 초안 `version`과 일치할 때만 저장하며, 편집 `version`은 증가시키지 않습니다.
          """,
      requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  private SaveCourseDraftTimeEstimateRequest timeEstimate;

  private boolean timeEstimatePresent;

  private boolean forbiddenFieldPresent;

  /** 역직렬화를 위한 기본 생성자입니다. */
  public SaveCourseDraftRequest() {}

  /**
   * 기존 임시저장 코스 식별자를 설정합니다.
   *
   * @param courseId 코스 식별자
   */
  @JsonSetter("courseId")
  public void setCourseId(Integer courseId) {
    this.courseId = courseId;
  }

  /**
   * 코스 조건 정보를 설정합니다.
   *
   * @param conditions 코스 조건 정보, 초기화 시 null
   */
  @JsonSetter("conditions")
  public void setConditions(SaveCourseDraftConditionsRequest conditions) {
    this.conditions = conditions;
    this.conditionsPresent = true;
  }

  /**
   * 방문 장소 목록을 설정합니다.
   *
   * @param places 방문 장소 목록
   */
  @JsonSetter("places")
  public void setPlaces(List<SaveCourseDraftPlaceRequest> places) {
    this.places = places;
    this.placesPresent = true;
  }

  /**
   * 이동수단을 설정합니다.
   *
   * @param transport 이동수단, 초기화 시 null
   */
  @JsonSetter("transport")
  public void setTransport(CourseTransport transport) {
    this.transport = transport;
    this.transportPresent = true;
  }

  /**
   * 예상 이동시간 후보 정보를 설정합니다.
   *
   * @param timeEstimate 예상 이동시간 후보 정보
   */
  @JsonSetter("timeEstimate")
  public void setTimeEstimate(SaveCourseDraftTimeEstimateRequest timeEstimate) {
    this.timeEstimate = timeEstimate;
    this.timeEstimatePresent = true;
  }

  /**
   * 임시저장 요청에서 금지된 제목 필드 입력을 감지합니다.
   *
   * @param ignoredTitle 무시되는 제목 값
   */
  @Schema(hidden = true)
  @JsonSetter("title")
  public void rejectTitle(Object ignoredTitle) {
    this.forbiddenFieldPresent = true;
  }

  /**
   * 임시저장 요청에서 금지된 콘셉트 필드 입력을 감지합니다.
   *
   * @param ignoredThemes 무시되는 콘셉트 값
   */
  @Schema(hidden = true)
  @JsonSetter("themes")
  public void rejectThemes(Object ignoredThemes) {
    this.forbiddenFieldPresent = true;
  }

  /**
   * 임시저장 요청에서 금지된 소개글 필드 입력을 감지합니다.
   *
   * @param ignoredCourseSummary 무시되는 소개글 값
   */
  @Schema(hidden = true)
  @JsonSetter("courseSummary")
  public void rejectCourseSummary(Object ignoredCourseSummary) {
    this.forbiddenFieldPresent = true;
  }

  /**
   * 임시저장 요청에서 금지된 방문 전 유의사항 필드 입력을 감지합니다.
   *
   * @param ignoredBeforeVisit 무시되는 방문 전 유의사항 값
   */
  @Schema(hidden = true)
  @JsonSetter("beforeVisit")
  public void rejectBeforeVisit(Object ignoredBeforeVisit) {
    this.forbiddenFieldPresent = true;
  }

  /**
   * 임시저장 요청에서 금지된 공개 범위 필드 입력을 감지합니다.
   *
   * @param ignoredVisibility 무시되는 공개 범위 값
   */
  @Schema(hidden = true)
  @JsonSetter("visibility")
  public void rejectVisibility(Object ignoredVisibility) {
    this.forbiddenFieldPresent = true;
  }

  public Integer getCourseId() {
    return courseId;
  }

  public SaveCourseDraftConditionsRequest getConditions() {
    return conditions;
  }

  @JsonIgnore
  public boolean isConditionsPresent() {
    return conditionsPresent;
  }

  public List<SaveCourseDraftPlaceRequest> getPlaces() {
    return places;
  }

  @JsonIgnore
  public boolean isPlacesPresent() {
    return placesPresent;
  }

  public CourseTransport getTransport() {
    return transport;
  }

  @JsonIgnore
  public boolean isTransportPresent() {
    return transportPresent;
  }

  public SaveCourseDraftTimeEstimateRequest getTimeEstimate() {
    return timeEstimate;
  }

  @JsonIgnore
  public boolean isTimeEstimatePresent() {
    return timeEstimatePresent;
  }

  /**
   * 임시저장 요청의 허용 필드, 필수 조건, 방문 목록 순서 및 중복 규칙을 검증합니다.
   *
   * @throws CourseException 허용되지 않은 필드 포함, 필수 값 누락, 형식·범위·순서·중복 규칙 위반 시
   */
  public void validate() {
    if (forbiddenFieldPresent) {
      throw new CourseException(CourseErrorCode.UNSUPPORTED_DRAFT_FIELD);
    }
    if (courseId != null && courseId < 1) {
      throw new CourseException(CourseErrorCode.INVALID_COURSE_ID);
    }
    if (timeEstimatePresent) {
      if (timeEstimate == null
          || courseId == null
          || conditionsPresent
          || placesPresent
          || transportPresent) {
        throw new CourseException(CourseErrorCode.INVALID_TIME_ESTIMATE);
      }
      timeEstimate.validate();
      return;
    }
    if (conditionsPresent && conditions != null) {
      conditions.validate();
    }
    if (placesPresent && places == null) {
      throw new CourseException(CourseErrorCode.INVALID_DRAFT_PLACES);
    }
    if (courseId == null && (!placesPresent || places == null || places.isEmpty())) {
      throw new CourseException(CourseErrorCode.INVALID_DRAFT_PLACES);
    }
    if (placesPresent && places != null && !places.isEmpty()) {
      validatePlaces(places);
    }
  }

  private void validatePlaces(List<SaveCourseDraftPlaceRequest> targetPlaces) {
    Set<Integer> orders = new HashSet<>();
    Set<Integer> coursePlaceIds = new HashSet<>();
    Map<Integer, Integer> placeCounts = new HashMap<>();

    for (SaveCourseDraftPlaceRequest item : targetPlaces) {
      if (item == null) {
        throw new CourseException(CourseErrorCode.INVALID_DRAFT_PLACES);
      }
      item.validate();
      if (courseId == null && item.getCoursePlaceId() != null) {
        throw new CourseException(CourseErrorCode.INVALID_COURSE_PLACE_ID);
      }
      if (item.getCoursePlaceId() != null && !coursePlaceIds.add(item.getCoursePlaceId())) {
        throw new CourseException(CourseErrorCode.INVALID_COURSE_PLACE_ID);
      }
      if (item.getOrder() > targetPlaces.size() || !orders.add(item.getOrder())) {
        throw new CourseException(CourseErrorCode.INVALID_ORDER);
      }
      int nextCount = placeCounts.getOrDefault(item.getPlaceId(), 0) + 1;
      if (nextCount > MAX_PLACE_DUPLICATION_COUNT) {
        throw new CourseException(CourseErrorCode.MAX_PLACE_DUPLICATION_EXCEEDED);
      }
      placeCounts.put(item.getPlaceId(), nextCount);
    }

    if (orders.size() != targetPlaces.size()) {
      throw new CourseException(CourseErrorCode.INVALID_ORDER);
    }
  }

  /**
   * 서비스 임시저장 명령 객체로 변환합니다.
   *
   * @return 코스 임시저장 명령
   */
  public SaveCourseDraftCommand toCommand() {
    SaveCourseDraftConditionsCommand conditionsCommand =
        conditions != null ? conditions.toCommand() : null;
    List<SaveCourseDraftPlaceCommand> placeCommands =
        places == null
            ? null
            : places.stream()
                .map(SaveCourseDraftPlaceRequest::toCommand)
                .sorted(Comparator.comparingInt(SaveCourseDraftPlaceCommand::order))
                .toList();
    SaveCourseDraftTimeEstimateCommand timeEstimateCommand =
        timeEstimate != null ? timeEstimate.toCommand() : null;
    return new SaveCourseDraftCommand(
        courseId,
        conditionsPresent,
        conditionsCommand,
        placesPresent,
        placeCommands,
        transportPresent,
        transport,
        timeEstimateCommand);
  }
}
