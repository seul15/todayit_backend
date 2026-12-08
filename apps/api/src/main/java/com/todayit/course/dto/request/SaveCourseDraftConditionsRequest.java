package com.todayit.course.dto.request;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonSetter;
import com.todayit.course.exception.CourseErrorCode;
import com.todayit.course.exception.CourseException;
import com.todayit.course.service.command.SaveCourseDraftConditionsCommand;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;

/** 코스 임시저장 요청의 조건(지역·방문 일시·예상 소요 시간) 정보입니다. */
@Schema(
    description =
        """
        임시저장(`DRAFT`) 코스의 조건 정보입니다.

        - 생략한 필드는 기존 값을 유지합니다.
        - `null`로 전달한 필드는 해당 값을 초기화합니다.
        """)
public class SaveCourseDraftConditionsRequest {

  @Schema(
      description =
          """
          행정 지역 코드입니다.

          - 시·도 2자리(예: `11`), 시·도+시·군·구 5자리(예: `11110`), 또는 유일한 시·군·구 3자리(예: `110`)로 입력합니다.
          - `null`로 전달하면 저장된 지역을 초기화합니다.
          """,
      example = "11110",
      nullable = true)
  private String region;

  private boolean regionPresent;

  @Schema(
      description =
          """
          코스 방문 시작 일시입니다.

          - `2026-12-01T10:00:00` 형식(ISO 8601)으로 입력합니다.
          - `null`로 전달하면 시작 일시를 초기화합니다.
          """,
      example = "2026-12-01T10:00:00",
      nullable = true)
  private LocalDateTime startAt;

  private boolean startAtPresent;

  @Schema(
      description =
          """
          코스 방문 종료 일시입니다.

          - 시작 일시(`startAt`) 이후이어야 합니다.
          - `null`로 전달하면 종료 일시를 초기화합니다.
          """,
      example = "2026-12-01T14:00:00",
      nullable = true)
  private LocalDateTime endAt;

  private boolean endAtPresent;

  @Schema(
      description =
          """
          예상 소요 시간(분)입니다.

          - 1 이상의 양수로 입력하며, 시작 시각(`startAt`) 기준으로 종료 시각을 계산합니다.
          """,
      example = "240",
      nullable = true)
  private Integer durationMinutes;

  private boolean durationMinutesPresent;

  /** 역직렬화를 위한 기본 생성자입니다. */
  public SaveCourseDraftConditionsRequest() {}

  /**
   * 행정 지역 코드를 설정합니다.
   *
   * @param region 행정 지역 코드, 초기화 시 null
   */
  @JsonSetter("region")
  public void setRegion(String region) {
    this.region = region;
    this.regionPresent = true;
  }

  /**
   * 방문 시작 일시를 설정합니다.
   *
   * @param startAt 방문 시작 일시, 초기화 시 null
   */
  @JsonSetter("startAt")
  public void setStartAt(LocalDateTime startAt) {
    this.startAt = startAt;
    this.startAtPresent = true;
  }

  /**
   * 방문 종료 일시를 설정합니다.
   *
   * @param endAt 방문 종료 일시, 초기화 시 null
   */
  @JsonSetter("endAt")
  public void setEndAt(LocalDateTime endAt) {
    this.endAt = endAt;
    this.endAtPresent = true;
  }

  /**
   * 예상 소요 시간(분)을 설정합니다.
   *
   * @param durationMinutes 예상 소요 시간(분)
   */
  @JsonSetter("durationMinutes")
  public void setDurationMinutes(Integer durationMinutes) {
    this.durationMinutes = durationMinutes;
    this.durationMinutesPresent = true;
  }

  public String getRegion() {
    return region;
  }

  @JsonIgnore
  public boolean isRegionPresent() {
    return regionPresent;
  }

  public LocalDateTime getStartAt() {
    return startAt;
  }

  @JsonIgnore
  public boolean isStartAtPresent() {
    return startAtPresent;
  }

  public LocalDateTime getEndAt() {
    return endAt;
  }

  @JsonIgnore
  public boolean isEndAtPresent() {
    return endAtPresent;
  }

  public Integer getDurationMinutes() {
    return durationMinutes;
  }

  @JsonIgnore
  public boolean isDurationMinutesPresent() {
    return durationMinutesPresent;
  }

  /**
   * 조건 필드의 형식과 범위를 검증합니다.
   *
   * @throws CourseException 지역 코드 형식 오류, 일시 순서 오류, 또는 소요 시간 오류 시
   */
  public void validate() {
    if (regionPresent && region != null) {
      String strippedRegion = region.strip();
      if (strippedRegion.isEmpty()
          || (!strippedRegion.matches("^[0-9]{2}$")
              && !strippedRegion.matches("^[0-9]{3}$")
              && !strippedRegion.matches("^[0-9]{5}$"))) {
        throw new CourseException(CourseErrorCode.INVALID_REGION);
      }
    }
    if (durationMinutesPresent && durationMinutes != null && durationMinutes <= 0) {
      throw new CourseException(CourseErrorCode.INVALID_END_AT);
    }
    if ((!durationMinutesPresent || durationMinutes == null)
        && startAt != null
        && endAt != null
        && !endAt.isAfter(startAt)) {
      throw new CourseException(CourseErrorCode.INVALID_END_AT);
    }
  }

  /**
   * 서비스 조건 변경 명령 객체로 변환합니다.
   *
   * @return 코스 임시저장 조건 변경 명령
   */
  public SaveCourseDraftConditionsCommand toCommand() {
    String normalizedRegion = region != null ? region.strip() : null;
    return new SaveCourseDraftConditionsCommand(
        regionPresent,
        normalizedRegion,
        startAtPresent,
        startAt,
        endAtPresent,
        endAt,
        durationMinutesPresent,
        durationMinutes);
  }
}
