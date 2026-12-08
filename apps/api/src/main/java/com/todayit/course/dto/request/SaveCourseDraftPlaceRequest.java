package com.todayit.course.dto.request;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonSetter;
import com.todayit.course.exception.CourseErrorCode;
import com.todayit.course.exception.CourseException;
import com.todayit.course.service.command.SaveCourseDraftPlaceCommand;
import io.swagger.v3.oas.annotations.media.Schema;

/** 코스 임시저장 요청의 방문 장소 항목 DTO입니다. */
@Schema(description = "임시저장할 코스의 방문 장소 항목입니다.")
public class SaveCourseDraftPlaceRequest {

  private static final int MIN_STAY_MINUTES = 1;
  private static final int MAX_STAY_MINUTES = 600;

  @Schema(
      description = "장소 식별자입니다. 1 이상의 정수로 입력합니다.",
      example = "12",
      requiredMode = Schema.RequiredMode.REQUIRED)
  private Integer placeId;

  @Schema(
      description =
          """
          기존 방문 항목의 코스 장소 식별자입니다.

          - 기존 방문을 유지·수정할 때 전달하며, 새로 추가하는 방문은 생략하거나 `null`로 전달합니다.
          """,
      example = "501",
      requiredMode = Schema.RequiredMode.NOT_REQUIRED,
      nullable = true)
  private Integer coursePlaceId;

  @Schema(
      description = "방문 순서입니다. 전체 목록 기준 1부터 연속된 정수로 입력합니다.",
      example = "1",
      requiredMode = Schema.RequiredMode.REQUIRED)
  private Integer order;

  @Schema(
      description =
          """
          방문 체류 시간(분)입니다.

          - 입력 시 1분 이상 600분 이하 정수로 입력합니다.
          - 새 방문에서 생략하면 기본 30분이 적용됩니다.
          - 복사된 기존 방문의 미입력(`null`) 상태는 그대로 유지할 수 있습니다.
          """,
      example = "30",
      requiredMode = Schema.RequiredMode.NOT_REQUIRED,
      nullable = true)
  private Integer stayMinutes;

  private boolean stayMinutesPresent;

  /** 역직렬화를 위한 기본 생성자입니다. */
  public SaveCourseDraftPlaceRequest() {}

  /**
   * 장소 식별자를 설정합니다.
   *
   * @param placeId 장소 식별자
   */
  @JsonSetter("placeId")
  public void setPlaceId(Integer placeId) {
    this.placeId = placeId;
  }

  /**
   * 기존 코스 장소 식별자를 설정합니다.
   *
   * @param coursePlaceId 기존 코스 장소 식별자
   */
  @JsonSetter("coursePlaceId")
  public void setCoursePlaceId(Integer coursePlaceId) {
    this.coursePlaceId = coursePlaceId;
  }

  /**
   * 방문 순서를 설정합니다.
   *
   * @param order 방문 순서
   */
  @JsonSetter("order")
  public void setOrder(Integer order) {
    this.order = order;
  }

  /**
   * 방문 체류 시간(분)을 설정합니다.
   *
   * @param stayMinutes 체류 시간(분), 미입력 시 null
   */
  @JsonSetter("stayMinutes")
  public void setStayMinutes(Integer stayMinutes) {
    this.stayMinutes = stayMinutes;
    this.stayMinutesPresent = true;
  }

  public Integer getPlaceId() {
    return placeId;
  }

  public Integer getCoursePlaceId() {
    return coursePlaceId;
  }

  public Integer getOrder() {
    return order;
  }

  public Integer getStayMinutes() {
    return stayMinutes;
  }

  @JsonIgnore
  public boolean isStayMinutesPresent() {
    return stayMinutesPresent;
  }

  /**
   * 방문 장소 항목의 필수 값과 범위를 검증합니다.
   *
   * @throws CourseException 장소 식별자, 코스 장소 식별자, 방문 순서, 또는 체류 시간이 유효하지 않은 경우
   */
  public void validate() {
    if (placeId == null || placeId < 1) {
      throw new CourseException(CourseErrorCode.INVALID_PLACE_ID);
    }
    if (coursePlaceId != null && coursePlaceId < 1) {
      throw new CourseException(CourseErrorCode.INVALID_COURSE_PLACE_ID);
    }
    if (order == null || order < 1) {
      throw new CourseException(CourseErrorCode.INVALID_ORDER);
    }
    if (stayMinutes != null && (stayMinutes < MIN_STAY_MINUTES || stayMinutes > MAX_STAY_MINUTES)) {
      throw new CourseException(CourseErrorCode.INVALID_DRAFT_STAY_MINUTE);
    }
  }

  /**
   * 서비스 방문 장소 명령 객체로 변환합니다.
   *
   * @return 코스 임시저장 방문 장소 명령
   */
  public SaveCourseDraftPlaceCommand toCommand() {
    return new SaveCourseDraftPlaceCommand(
        placeId, coursePlaceId, order, stayMinutesPresent, stayMinutes);
  }
}
