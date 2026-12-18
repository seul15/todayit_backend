package com.todayit.course.controller.docs;

import com.todayit.common.openapi.OpenApiConfig;
import com.todayit.common.pagination.PageResponse;
import com.todayit.common.response.CommonResponse;
import com.todayit.common.response.ErrorResponse;
import com.todayit.course.dto.request.AddCoursePlaceRequest;
import com.todayit.course.dto.request.ConfirmCourseRequest;
import com.todayit.course.dto.request.CourseRecommendationRequest;
import com.todayit.course.dto.request.CourseSearchRequest;
import com.todayit.course.dto.request.CreateCourseRequest;
import com.todayit.course.dto.request.SaveCourseDraftRequest;
import com.todayit.course.dto.request.UpdateCourseConditionsRequest;
import com.todayit.course.dto.request.UpdateCoursePlaceOrdersRequest;
import com.todayit.course.dto.request.UpdateCourseTransportRequest;
import com.todayit.course.dto.request.UpdateCourseVisibilityRequest;
import com.todayit.course.dto.response.AddCoursePlaceResponse;
import com.todayit.course.dto.response.CancelCourseScrapResponse;
import com.todayit.course.dto.response.ConfirmCourseResponse;
import com.todayit.course.dto.response.CopyCourseResponse;
import com.todayit.course.dto.response.CourseCardResponse;
import com.todayit.course.dto.response.CourseDetailResponse;
import com.todayit.course.dto.response.CourseEstimatedTimeResponse;
import com.todayit.course.dto.response.CourseLikeResponse;
import com.todayit.course.dto.response.CourseScrapResponse;
import com.todayit.course.dto.response.CreateCourseResponse;
import com.todayit.course.dto.response.DraftCourseCardResponse;
import com.todayit.course.dto.response.RecommendedCoursesResponse;
import com.todayit.course.dto.response.RemoveCoursePlaceResponse;
import com.todayit.course.dto.response.SaveCourseDraftResponse;
import com.todayit.course.dto.response.UpdateCourseConditionsResponse;
import com.todayit.course.dto.response.UpdateCoursePlaceOrdersResponse;
import com.todayit.course.dto.response.UpdateCourseTransportResponse;
import com.todayit.course.dto.response.UpdateCourseVisibilityResponse;
import com.todayit.course.service.model.MyCourseSort;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;

/** 코스 생성, 조회 및 관리 API 문서입니다. */
@Tag(name = "코스", description = "코스 생성, 조회 및 관리 API")
public interface CourseApiDocs {

  /**
   * 공개·확정 코스 목록을 필터, 정렬 및 페이징 조건에 맞게 조회합니다.
   *
   * @param request 코스 목록 및 필터 조회 조건
   * @param authentication 선택 인증 정보
   * @return 공개 코스 카드 페이지 응답
   */
  @Operation(
      summary = "코스 목록 및 필터 조회",
      description =
          """
          공개·확정·미삭제 코스를 지역, 콘셉트, 소요 시간, 이동수단, 정렬 및 페이징 조건에 맞게 조회합니다.

          - `regions`: 시도 및 시군구 목록을 담은 JSON 배열 문자열입니다. 생략하면 지역 필터를 적용하지 않습니다.
          - `regions`에 빈 배열(`[]`), 빈 문자열 또는 공백 문자열을 전달하면 `400 INVALID_REGION_PATH`를 반환합니다.
          - 각 시도 항목의 `sigunguCodes`를 생략하거나 빈 배열로 전달하면 해당 시도 전체를 조회합니다.
          - 끝자리가 `0`인 시군구 코드만 시도당 최대 3개로 제한하며, 나머지 코드는 개수 제한에서 제외합니다.
          - `themes`: 등록된 콘셉트 이름을 중복 없이 최대 2개까지 선택할 수 있습니다. 생략하면 전체 콘셉트를 조회합니다.
          - `duration`: 단일 선택 구간(`ALL`: 전체, `UNDER_2_HOURS`: 2시간 이하, `TWO_TO_FOUR_HOURS`: 2~4시간, `OVER_4_HOURS`: 4시간 초과)이며 생략 시 `ALL`을 조회합니다.
          - 시간 구간은 저장된 총 예상시간(`estimatedTotalMinutes`, 미만료) 기준이며, 미확인 또는 만료된 코스는 시간 필터에서 제외합니다.
          - `transport`: `CAR`(자동차), `WALKING`(도보), `PUBLIC_TRANSPORT`(대중교통) 중 선택하며 생략 시 전체 이동수단을 조회합니다.
          - `sort`: `LATEST`(최신순, 기본값) 또는 `POPULAR`(인기순) 중 선택합니다.
          - `page`: 페이지 번호 (0부터 시작, 기본값 0)
          - `size`: 페이지당 결과 개수 (1~100, 기본값 20)
          - 인증은 선택사항이며, 로그인한 회원이 조회하면 각 코스의 좋아요 여부(`liked`)를 반환하고 비회원이면 `false`를 반환합니다.
          """,
      security = {
        @SecurityRequirement(name = ""),
        @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
      })
  @ApiResponses({
    @ApiResponse(
        responseCode = "200",
        description = "코스 목록 조회 성공",
        useReturnTypeSchema = true,
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                examples =
                    @ExampleObject(
                        value =
                            """
                    {
                      "success": true,
                      "data": {
                        "content": [
                          {
                            "courseId": 1,
                            "title": "행궁동 로맨틱 산책 코스",
                            "courseSummary": "행궁동 일대를 여유롭게 산책하는 데이트 코스입니다.",
                            "places": [
                              {
                                "order": 1,
                                "placeId": 10,
                                "name": "블루엘리펀트 스페이스 성수",
                                "category": "EXHIBITION_MUSEUM",
                                "imageUrl": "https://example.com/place-1.jpg"
                              },
                              {
                                "order": 2,
                                "placeId": 20,
                                "name": "어니언 성수",
                                "category": "CAFE_DESSERT",
                                "imageUrl": "https://example.com/place-2.jpg"
                              }
                            ],
                            "region": {
                              "sidoCode": "41",
                              "sidoName": "경기도",
                              "sigunguCode": "111",
                              "sigunguName": "수원시 장안구"
                            },
                            "themes": ["로맨틱", "아늑함"],
                            "durationMinutes": 180,
                            "transport": "WALKING",
                            "status": "ACTIVE",
                            "visibility": "PUBLIC",
                            "placeCount": 3,
                            "likeCount": 128,
                            "liked": false,
                            "createdAt": "2026-10-12T10:00:00",
                            "updatedAt": "2026-10-12T12:00:00"
                          }
                        ],
                        "page": 0,
                        "size": 20,
                        "totalElements": 1,
                        "totalPages": 1
                      }
                    }
                    """))),
    @ApiResponse(
        responseCode = "400",
        description = "지역, 콘셉트, 소요 시간, 이동수단, 정렬 또는 페이지 조회 조건 오류",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples = {
                  @ExampleObject(
                      name = "잘못된 지역 코드",
                      value =
                          """
                          {"success":false,"code":"INVALID_REGION_PATH","message":"지역 필터 값이 올바르지 않습니다."}
                          """),
                  @ExampleObject(
                      name = "시군구 제한 초과",
                      value =
                          """
                          {"success":false,"code":"EXCEEDED_SIGUNGU_LIMIT","message":"끝자리가 0인 시군구 코드는 시도당 최대 3개까지 선택할 수 있습니다."}
                          """),
                  @ExampleObject(
                      name = "콘셉트 개수 또는 중복 오류",
                      value =
                          """
                          {"success":false,"code":"INVALID_REQUEST","message":"콘셉트는 중복 없이 최대 2개까지 입력할 수 있습니다."}
                          """),
                  @ExampleObject(
                      name = "지원하지 않는 소요 시간 필터",
                      value =
                          """
                          {"success":false,"code":"INVALID_REQUEST","message":"지원하지 않는 소요 시간 필터입니다."}
                          """)
                })),
    @ApiResponse(
        responseCode = "500",
        description = "서버 내부 오류",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            "{\"success\":false,\"code\":\"INTERNAL_SERVER_ERROR\",\"message\":\"서버 내부 오류가 발생했습니다.\"}")))
  })
  ResponseEntity<CommonResponse<PageResponse<CourseCardResponse>>> findCourses(
      @ParameterObject CourseSearchRequest request,
      @Parameter(hidden = true) Authentication authentication);

  /**
   * 새로운 코스를 DRAFT 상태로 생성합니다.
   *
   * @param request 코스 생성 요청 본문
   * @param authentication 인증된 회원 정보
   * @return 생성된 코스 식별자
   * @deprecated 코스 임시저장({@code POST /api/v1/courses/drafts})으로 대체되었습니다.
   */
  @Deprecated
  @Operation(
      summary = "코스 생성",
      deprecated = true,
      description =
          """
          > **Deprecated**: 코스 임시저장(`POST /api/v1/courses/drafts`)으로 대체되었습니다.

          코스명, 콘셉트, 방문 시간, 이동수단을 입력받아 새로운 코스를 임시저장(`DRAFT`) 상태로 생성합니다.

          - `title`: 앞뒤 공백 제거 후 1~100자로 입력합니다.
          - `themes`: 등록된 콘셉트 이름을 중복 없이 1~2개 입력합니다.
          - `startAt`: 방문 시작 일시 (필수, ISO 8601 형식)
          - `endAt`: 방문 종료 일시 (선택, 입력 시 `startAt` 이후여야 합니다.)
          - `transport`: `CAR`(자동차), `WALKING`(도보), `PUBLIC_TRANSPORT`(대중교통) 중 하나를 입력합니다.
          """,
      security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH))
  @ApiResponses({
    @ApiResponse(
        responseCode = "201",
        description = "코스 생성 성공",
        useReturnTypeSchema = true,
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                examples =
                    @ExampleObject(
                        value =
                            """
                    {"success":true,"data":{"courseId":1}}
                    """))),
    @ApiResponse(
        responseCode = "400",
        description = "요청 유효성 검증 실패",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples = {
                  @ExampleObject(
                      name = "코스명 누락 또는 길이 오류",
                      value =
                          """
                      {"success":false,"code":"INVALID_COURSE_TITLE","message":"코스명은 1자 이상 100자 이하이어야 합니다."}
                      """),
                  @ExampleObject(
                      name = "콘셉트 개수 오류",
                      value =
                          """
                      {"success":false,"code":"INVALID_COURSE_THEMES","message":"콘셉트는 중복 없이 1개 이상 2개 이하로 입력해야 합니다."}
                      """),
                  @ExampleObject(
                      name = "지원하지 않는 콘셉트",
                      value =
                          """
                      {"success":false,"code":"UNSUPPORTED_COURSE_THEME","message":"지원하지 않는 콘셉트가 포함되어 있습니다."}
                      """),
                  @ExampleObject(
                      name = "시작 시각 누락",
                      value =
                          """
                      {"success":false,"code":"COURSE_START_AT_REQUIRED","message":"시작 시각은 필수입니다."}
                      """),
                  @ExampleObject(
                      name = "종료 시각 순서 오류",
                      value =
                          """
                      {"success":false,"code":"INVALID_COURSE_END_AT","message":"종료 시각은 시작 시각 이후이어야 합니다."}
                      """),
                  @ExampleObject(
                      name = "이동수단 누락",
                      value =
                          """
                      {"success":false,"code":"COURSE_TRANSPORT_REQUIRED","message":"이동수단은 필수입니다."}
                      """)
                })),
    @ApiResponse(
        responseCode = "401",
        description = "인증 실패",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
                    {"success":false,"code":"UNAUTHORIZED","message":"인증이 필요합니다."}
                    """))),
    @ApiResponse(
        responseCode = "500",
        description = "서버 내부 오류",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
                    {"success":false,"code":"INTERNAL_SERVER_ERROR","message":"서버 내부 오류가 발생했습니다."}
                    """)))
  })
  ResponseEntity<CommonResponse<CreateCourseResponse>> createCourse(
      CreateCourseRequest request, @Parameter(hidden = true) Authentication authentication);

  /**
   * 코스 식별자로 코스 상세 정보를 조회합니다.
   *
   * @param courseId 코스 식별자
   * @param authentication 선택 인증 정보
   * @return 코스 상세 정보
   */
  @Operation(
      summary = "코스 상세 조회",
      description =
          """
          코스 식별자로 코스의 상세 정보, 연관된 장소 목록 및 방문 순서를 조회합니다.

          - 공개(`PUBLIC`) 확정 코스는 비회원과 모든 회원이 조회할 수 있습니다.
          - 비공개(`PRIVATE`) 또는 임시저장(`DRAFT`) 코스는 작성자 본인만 조회할 수 있습니다.
          - 로그인한 회원이 조회하면 본인의 작성자 여부(`isWriter`), 좋아요 여부(`liked`), 스크랩 여부(`scrapped`)를 함께 반환합니다.
          - 비회원이 조회하면 `isWriter`, `liked`, `scrapped`는 모두 `false`로 반환합니다.
          """,
      security = {
        @SecurityRequirement(name = ""),
        @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
      })
  @ApiResponses({
    @ApiResponse(
        responseCode = "200",
        description = "코스 상세 조회 성공",
        useReturnTypeSchema = true,
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                examples =
                    @ExampleObject(
                        value =
                            """
                    {
                      "success": true,
                      "data": {
                        "courseId": 1,
                        "title": "데이트 코스",
                        "courseSummary": "종로구 일대를 둘러보는 여유로운 코스입니다.",
                        "authorDisplayName": "오잇러버",
                        "authorProfileImageUrl": "https://example.com/profile.jpg",
                        "transport": "CAR",
                        "startAt": "2026-11-20T10:00:00",
                        "endAt": "2026-11-20T18:00:00",
                        "status": "ACTIVE",
                        "visibility": "PUBLIC",
                        "viewCount": 10,
                        "region": {
                          "sidoCode": "11",
                          "sidoName": "서울특별시",
                          "sigunguCode": "110",
                          "sigunguName": "종로구"
                        },
                        "themes": ["카페·디저트"],
                        "isWriter": true,
                        "places": [
                          {
                            "coursePlaceId": 1,
                            "placeId": 10,
                            "name": "블루보틀 삼청",
                            "category": "카페·디저트",
                            "address": "서울특별시 종로구 북촌로 5길",
                            "latitude": 37.58123400,
                            "longitude": 126.98123400,
                            "imageUrl": "https://example.com/place.jpg",
                            "order": 1,
                            "stayMinutes": 60
                          }
                        ],
                        "createdAt": "2026-11-19T09:00:00",
                        "updatedAt": "2026-11-19T09:00:00",
                        "liked": false,
                        "scrapped": false,
                        "beforeVisit": []
                      }
                    }
                    """))),
    @ApiResponse(
        responseCode = "404",
        description = "코스가 존재하지 않거나 비공개 코스에 접근할 권한이 없음",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
                    {"success":false,"code":"COURSE_NOT_FOUND","message":"코스를 찾을 수 없습니다."}
                    """))),
    @ApiResponse(
        responseCode = "500",
        description = "서버 내부 오류",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
                    {"success":false,"code":"INTERNAL_SERVER_ERROR","message":"서버 내부 오류가 발생했습니다."}
                    """)))
  })
  ResponseEntity<CommonResponse<CourseDetailResponse>> getCourseDetail(
      @Parameter(description = "코스 식별자입니다.", example = "1", required = true) int courseId,
      @Parameter(hidden = true) Authentication authentication);

  /**
   * 코스에 새 장소를 추가합니다.
   *
   * @param courseId 코스 식별자
   * @param request 장소 추가 요청 본문
   * @param authentication 인증된 작성자 정보
   * @return 추가된 장소 상세 및 최신 전체 장소 목록
   */
  @Operation(
      summary = "코스 장소 추가",
      description =
          """
          코스에 새로운 장소를 추가합니다.

          - 작성자 본인만 코스에 장소를 추가할 수 있습니다.
          - 동일한 장소는 한 코스에 최대 2회까지만 추가할 수 있습니다.
          - `order`를 생략하면 코스의 마지막 순서 다음으로 자동 배치됩니다.
          - `stayMinutes`는 0~1440분 범위로 입력하며 생략하면 `0`으로 저장됩니다.
          """,
      deprecated = true,
      security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH))
  @ApiResponses({
    @ApiResponse(
        responseCode = "201",
        description = "코스 장소 추가 성공",
        useReturnTypeSchema = true,
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                examples =
                    @ExampleObject(
                        value =
                            """
                    {
                      "success": true,
                      "data": {
                        "addedPlace": {
                          "coursePlaceId": 3,
                          "placeId": 10,
                          "name": "블루보틀 삼청",
                          "category": "카페·디저트",
                          "address": "서울특별시 종로구 북촌로 5길",
                          "latitude": 37.58123400,
                          "longitude": 126.98123400,
                          "imageUrl": "https://example.com/place.jpg",
                          "order": 3,
                          "stayMinutes": 60
                        },
                        "places": [
                          {
                            "coursePlaceId": 1,
                            "placeId": 1,
                            "name": "경복궁",
                            "category": "명소·전망",
                            "address": "서울특별시 종로구 사직로 161",
                            "latitude": 37.57961700,
                            "longitude": 126.97704100,
                            "imageUrl": "https://example.com/place1.jpg",
                            "order": 1,
                            "stayMinutes": 120
                          },
                          {
                            "coursePlaceId": 2,
                            "placeId": 2,
                            "name": "삼청동 수제비",
                            "category": "음식점",
                            "address": "서울특별시 종로구 삼청로 101-1",
                            "latitude": 37.58620000,
                            "longitude": 126.98220000,
                            "imageUrl": "https://example.com/place2.jpg",
                            "order": 2,
                            "stayMinutes": 60
                          },
                          {
                            "coursePlaceId": 3,
                            "placeId": 10,
                            "name": "블루보틀 삼청",
                            "category": "카페·디저트",
                            "address": "서울특별시 종로구 북촌로 5길",
                            "latitude": 37.58123400,
                            "longitude": 126.98123400,
                            "imageUrl": "https://example.com/place.jpg",
                            "order": 3,
                            "stayMinutes": 60
                          }
                        ]
                      }
                    }
                    """))),
    @ApiResponse(
        responseCode = "400",
        description = "장소 식별자 또는 순서/체류시간 형식 오류, 혹은 동일 장소 중복 초과",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples = {
                  @ExampleObject(
                      name = "장소 식별자 오류",
                      value =
                          """
                      {"success":false,"code":"INVALID_PLACE_ID","message":"장소 식별자는 1 이상이어야 합니다."}
                      """),
                  @ExampleObject(
                      name = "방문 순서 오류",
                      value =
                          """
                      {"success":false,"code":"INVALID_COURSE_PLACE_ORDER","message":"방문 순서는 1 이상이어야 합니다."}
                      """),
                  @ExampleObject(
                      name = "체류 시간 오류",
                      value =
                          """
                      {"success":false,"code":"INVALID_STAY_MINUTE","message":"체류 시간은 0분 이상 1440분 이하이어야 합니다."}
                      """),
                  @ExampleObject(
                      name = "장소 중복 횟수 초과",
                      value =
                          """
                      {"success":false,"code":"MAX_PLACE_DUPLICATION_EXCEEDED","message":"동일한 장소는 코스에 최대 2회까지만 추가할 수 있습니다."}
                      """)
                })),
    @ApiResponse(
        responseCode = "401",
        description = "인증 실패",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
                    {"success":false,"code":"UNAUTHORIZED","message":"인증이 필요합니다."}
                    """))),
    @ApiResponse(
        responseCode = "404",
        description = "코스가 없거나 작성자가 아닌 경우, 또는 추가할 장소가 존재하지 않는 경우",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples = {
                  @ExampleObject(
                      name = "코스 없음 또는 작성자 불일치",
                      value =
                          """
                      {"success":false,"code":"COURSE_NOT_FOUND","message":"코스를 찾을 수 없습니다."}
                      """),
                  @ExampleObject(
                      name = "장소 없음",
                      value =
                          """
                      {"success":false,"code":"PLACE_NOT_FOUND","message":"장소를 찾을 수 없습니다."}
                      """)
                })),
    @ApiResponse(
        responseCode = "500",
        description = "서버 내부 오류",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
                    {"success":false,"code":"INTERNAL_SERVER_ERROR","message":"서버 내부 오류가 발생했습니다."}
                    """))),
    @ApiResponse(
        responseCode = "409",
        description = "코스 확정 처리 중",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
                            {"success":false,"code":"COURSE_CONFIRMATION_IN_PROGRESS","message":"코스 확정 요청을 다시 시도해 주세요."}
                            """)))
  })
  ResponseEntity<CommonResponse<AddCoursePlaceResponse>> addPlaceToCourse(
      @Parameter(description = "코스 식별자입니다.", example = "1", required = true) int courseId,
      AddCoursePlaceRequest request,
      @Parameter(hidden = true) Authentication authentication);

  /**
   * 코스 장소들의 방문 순서를 일괄 변경합니다.
   *
   * @param courseId 코스 식별자
   * @param request 새로운 코스 장소 식별자 순서 목록
   * @param authentication 인증된 작성자 정보
   * @return 순서 변경 후 정렬된 전체 장소 목록
   */
  @Operation(
      summary = "코스 장소 순서 일괄 변경",
      description =
          """
          코스 내 장소들의 방문 순서를 전달받은 식별자 순서대로 일괄 변경합니다.

          - 작성자 본인만 변경할 수 있습니다.
          - `coursePlaceIds`에는 현재 코스에 포함된 모든 코스 장소 식별자를 빠짐없이 중복 없이 전달해야 합니다.
          """,
      deprecated = true,
      security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH))
  @ApiResponses({
    @ApiResponse(
        responseCode = "200",
        description = "코스 장소 순서 일괄 변경 성공",
        useReturnTypeSchema = true,
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                examples =
                    @ExampleObject(
                        value =
                            """
                    {
                      "success": true,
                      "data": {
                        "places": [
                          {
                            "coursePlaceId": 2,
                            "placeId": 2,
                            "name": "삼청동 수제비",
                            "category": "음식점",
                            "address": "서울특별시 종로구 삼청로 101-1",
                            "latitude": 37.58620000,
                            "longitude": 126.98220000,
                            "imageUrl": "https://example.com/place2.jpg",
                            "order": 1,
                            "stayMinutes": 60
                          },
                          {
                            "coursePlaceId": 1,
                            "placeId": 1,
                            "name": "경복궁",
                            "category": "명소·전망",
                            "address": "서울특별시 종로구 사직로 161",
                            "latitude": 37.57961700,
                            "longitude": 126.97704100,
                            "imageUrl": "https://example.com/place1.jpg",
                            "order": 2,
                            "stayMinutes": 120
                          }
                        ]
                      }
                    }
                    """))),
    @ApiResponse(
        responseCode = "400",
        description = "전달된 순서 목록이 비어 있거나 기존 장소 목록과 일치하지 않는 경우",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
                    {"success":false,"code":"INVALID_COURSE_PLACE_ORDER","message":"방문 순서는 1 이상이어야 합니다."}
                    """))),
    @ApiResponse(
        responseCode = "401",
        description = "인증 실패",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
                    {"success":false,"code":"UNAUTHORIZED","message":"인증이 필요합니다."}
                    """))),
    @ApiResponse(
        responseCode = "404",
        description = "코스가 없거나 작성자가 아닌 경우",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
                    {"success":false,"code":"COURSE_NOT_FOUND","message":"코스를 찾을 수 없습니다."}
                    """))),
    @ApiResponse(
        responseCode = "500",
        description = "서버 내부 오류",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
                    {"success":false,"code":"INTERNAL_SERVER_ERROR","message":"서버 내부 오류가 발생했습니다."}
                    """))),
    @ApiResponse(
        responseCode = "409",
        description = "코스 확정 처리 중",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
                            {"success":false,"code":"COURSE_CONFIRMATION_IN_PROGRESS","message":"코스 확정 요청을 다시 시도해 주세요."}
                            """)))
  })
  ResponseEntity<CommonResponse<UpdateCoursePlaceOrdersResponse>> updateCoursePlaceOrders(
      @Parameter(description = "코스 식별자입니다.", example = "1", required = true) int courseId,
      UpdateCoursePlaceOrdersRequest request,
      @Parameter(hidden = true) Authentication authentication);

  /**
   * 코스에서 특정 장소를 삭제합니다.
   *
   * @param courseId 코스 식별자
   * @param coursePlaceId 삭제할 코스 장소 식별자
   * @param authentication 인증된 작성자 정보
   * @return 삭제된 장소 식별자 및 재조정된 남은 장소 목록
   */
  @Operation(
      summary = "코스 장소 삭제",
      description =
          """
          코스 내 특정 장소를 삭제하고 남은 장소들의 방문 순서를 1부터 연속되도록 재조정합니다.

          - 작성자 본인만 삭제할 수 있습니다.
          - 삭제 후 재정렬된 남은 장소 목록을 반환합니다.
          """,
      deprecated = true,
      security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH))
  @ApiResponses({
    @ApiResponse(
        responseCode = "200",
        description = "코스 장소 삭제 성공",
        useReturnTypeSchema = true,
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                examples =
                    @ExampleObject(
                        value =
                            """
                    {
                      "success": true,
                      "data": {
                        "deletedCoursePlaceId": 2,
                        "places": [
                          {
                            "coursePlaceId": 1,
                            "placeId": 1,
                            "name": "경복궁",
                            "category": "명소·전망",
                            "address": "서울특별시 종로구 사직로 161",
                            "latitude": 37.57961700,
                            "longitude": 126.97704100,
                            "imageUrl": "https://example.com/place1.jpg",
                            "order": 1,
                            "stayMinutes": 120
                          }
                        ]
                      }
                    }
                    """))),
    @ApiResponse(
        responseCode = "401",
        description = "인증 실패",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
                    {"success":false,"code":"UNAUTHORIZED","message":"인증이 필요합니다."}
                    """))),
    @ApiResponse(
        responseCode = "404",
        description = "코스가 없거나 작성자가 아닌 경우, 또는 삭제할 장소가 코스 내에 존재하지 않는 경우",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples = {
                  @ExampleObject(
                      name = "코스 없음 또는 작성자 불일치",
                      value =
                          """
                      {"success":false,"code":"COURSE_NOT_FOUND","message":"코스를 찾을 수 없습니다."}
                      """),
                  @ExampleObject(
                      name = "코스 내 장소 없음",
                      value =
                          """
                      {"success":false,"code":"COURSE_PLACE_NOT_FOUND","message":"코스 내 장소를 찾을 수 없습니다."}
                      """)
                })),
    @ApiResponse(
        responseCode = "500",
        description = "서버 내부 오류",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
                    {"success":false,"code":"INTERNAL_SERVER_ERROR","message":"서버 내부 오류가 발생했습니다."}
                    """))),
    @ApiResponse(
        responseCode = "409",
        description = "코스 확정 처리 중",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
                            {"success":false,"code":"COURSE_CONFIRMATION_IN_PROGRESS","message":"코스 확정 요청을 다시 시도해 주세요."}
                            """)))
  })
  ResponseEntity<CommonResponse<RemoveCoursePlaceResponse>> deleteCoursePlace(
      @Parameter(description = "코스 식별자입니다.", example = "1", required = true) int courseId,
      @Parameter(description = "삭제할 코스 장소 식별자입니다.", example = "2", required = true)
          int coursePlaceId,
      @Parameter(hidden = true) Authentication authentication);

  /**
   * 코스를 영구 삭제합니다.
   *
   * @param courseId 삭제할 코스 식별자
   * @param authentication 인증된 작성자 정보
   * @return 204 No Content
   */
  @Operation(
      summary = "코스 삭제",
      description =
          """
          코스를 영구 삭제합니다.

          - 작성자 본인만 삭제할 수 있습니다.
          - 연관된 코스 장소, 지역 매핑, 콘셉트 매핑 등의 데이터도 함께 삭제됩니다.
          """,
      security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH))
  @ApiResponses({
    @ApiResponse(responseCode = "204", description = "코스 영구 삭제 성공"),
    @ApiResponse(
        responseCode = "401",
        description = "인증 실패",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
                    {"success":false,"code":"UNAUTHORIZED","message":"인증이 필요합니다."}
                    """))),
    @ApiResponse(
        responseCode = "404",
        description = "코스가 없거나 작성자가 아닌 경우",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
                    {"success":false,"code":"COURSE_NOT_FOUND","message":"코스를 찾을 수 없습니다."}
                    """))),
    @ApiResponse(
        responseCode = "500",
        description = "서버 내부 오류",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
                    {"success":false,"code":"INTERNAL_SERVER_ERROR","message":"서버 내부 오류가 발생했습니다."}
                    """))),
    @ApiResponse(
        responseCode = "409",
        description = "코스 확정 처리 중",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
                            {"success":false,"code":"COURSE_CONFIRMATION_IN_PROGRESS","message":"코스 확정 요청을 다시 시도해 주세요."}
                            """)))
  })
  ResponseEntity<Void> deleteCourse(
      @Parameter(description = "코스 식별자입니다.", example = "1", required = true) int courseId,
      @Parameter(hidden = true) Authentication authentication);

  /**
   * 확정된 원본 코스를 바탕으로 새로운 DRAFT 코스를 생성합니다.
   *
   * @param courseId 복사할 원본 코스 식별자
   * @param authentication 인증된 회원 정보
   * @return 복제된 DRAFT 코스 정보
   */
  @Operation(
      summary = "코스 복사",
      description =
          """
          확정된 코스의 장소 목록과 방문 순서만을 복제하여 새로운 임시저장(`DRAFT`) 코스를 생성합니다.

          - 다른 회원의 공개(`PUBLIC`) 확정 코스이거나 본인이 작성한 확정 코스만 복사할 수 있습니다.
          - 임시저장(`DRAFT`) 상태의 코스는 복사할 수 없습니다 (`400 CANNOT_COPY_DRAFT`).
          - 복사 직후 새 코스의 제목(`title`)과 각 장소의 체류시간(`stayMinutes`)은 `null`로 초기화됩니다.
          """,
      security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH))
  @ApiResponses({
    @ApiResponse(
        responseCode = "201",
        description = "코스 복사 성공",
        useReturnTypeSchema = true,
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                examples =
                    @ExampleObject(
                        value =
                            """
                    {
                      "success": true,
                      "data": {
                        "courseId": 2,
                        "originalCourseId": 1,
                        "title": null,
                        "status": "DRAFT",
                        "version": 1,
                        "places": [
                          {
                            "coursePlaceId": 3,
                            "placeId": 10,
                            "name": "블루보틀 삼청",
                            "category": "카페·디저트",
                            "address": "서울특별시 종로구 북촌로 5길",
                            "latitude": 37.58123400,
                            "longitude": 126.98123400,
                            "imageUrl": "https://example.com/place.jpg",
                            "order": 1,
                            "stayMinutes": null
                          }
                        ],
                        "createdAt": "2026-11-24T12:00:00"
                      }
                    }
                    """))),
    @ApiResponse(
        responseCode = "400",
        description = "임시저장(DRAFT) 상태의 코스를 복사하려는 경우",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
                    {"success":false,"code":"CANNOT_COPY_DRAFT","message":"임시저장 코스는 복사할 수 없습니다."}
                    """))),
    @ApiResponse(
        responseCode = "401",
        description = "인증 실패",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
                    {"success":false,"code":"UNAUTHORIZED","message":"인증이 필요합니다."}
                    """))),
    @ApiResponse(
        responseCode = "404",
        description = "원본 코스가 없거나 삭제되었거나 타인의 비공개 코스인 경우",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
                    {"success":false,"code":"COURSE_NOT_FOUND","message":"코스를 찾을 수 없습니다."}
                    """))),
    @ApiResponse(
        responseCode = "500",
        description = "서버 내부 오류",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
                    {"success":false,"code":"INTERNAL_SERVER_ERROR","message":"서버 내부 오류가 발생했습니다."}
                    """)))
  })
  ResponseEntity<CommonResponse<CopyCourseResponse>> copyCourse(
      @Parameter(description = "복사할 원본 코스 식별자입니다.", example = "1", required = true) int courseId,
      @Parameter(hidden = true) Authentication authentication);

  /**
   * 인증된 회원이 코스에 좋아요를 등록합니다.
   *
   * @param courseId 코스 식별자
   * @param authentication 인증된 회원 정보
   * @return 코스 좋아요 결과
   */
  @Operation(
      summary = "코스 좋아요 등록",
      description =
          """
          인증된 회원이 코스에 좋아요를 등록합니다.

          - 공개(`PUBLIC`) 확정 코스이거나 본인이 작성한 확정 코스에 좋아요를 누를 수 있습니다.
          - 이미 좋아요를 누른 코스인 경우 `409 COURSE_ALREADY_LIKED`를 반환합니다.
          """,
      security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH))
  @ApiResponses({
    @ApiResponse(
        responseCode = "201",
        description = "코스 좋아요 등록 성공",
        useReturnTypeSchema = true,
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                examples =
                    @ExampleObject(
                        value =
                            """
                    {
                      "success": true,
                      "data": {
                        "courseId": 1,
                        "liked": true,
                        "likeCount": 10
                      }
                    }
                    """))),
    @ApiResponse(
        responseCode = "401",
        description = "인증 실패",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
                    {"success":false,"code":"UNAUTHORIZED","message":"인증이 필요합니다."}
                    """))),
    @ApiResponse(
        responseCode = "404",
        description = "코스가 없거나 비활성·삭제 상태이거나 접근 권한이 없음",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
                    {"success":false,"code":"COURSE_NOT_FOUND","message":"코스를 찾을 수 없습니다."}
                    """))),
    @ApiResponse(
        responseCode = "409",
        description = "이미 좋아요를 누른 코스",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
                    {"success":false,"code":"COURSE_ALREADY_LIKED","message":"이미 좋아요를 눌렀습니다."}
                    """))),
    @ApiResponse(
        responseCode = "500",
        description = "서버 내부 오류",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            "{\"success\":false,\"code\":\"INTERNAL_SERVER_ERROR\",\"message\":\"서버 내부 오류가 발생했습니다.\"}")))
  })
  ResponseEntity<CommonResponse<CourseLikeResponse>> likeCourse(
      @Parameter(description = "코스 식별자입니다.", example = "1", required = true) int courseId,
      @Parameter(hidden = true) Authentication authentication);

  /**
   * 인증된 회원이 코스를 스크랩합니다.
   *
   * @param courseId 코스 식별자
   * @param authentication 인증된 회원 정보
   * @return 코스 스크랩 결과
   */
  @Operation(
      summary = "코스 스크랩",
      description =
          """
          인증된 회원이 코스를 스크랩합니다.

          - 공개(`PUBLIC`) 확정 코스이거나 본인이 작성한 확정 코스를 스크랩할 수 있습니다.
          - 이미 활성 상태로 스크랩한 코스인 경우 `409 COURSE_ALREADY_SCRAPPED`를 반환합니다.
          - 이전에 스크랩을 취소했던 코스를 다시 스크랩하면 재활성화됩니다.
          """,
      security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH))
  @ApiResponses({
    @ApiResponse(
        responseCode = "201",
        description = "코스 스크랩 성공",
        useReturnTypeSchema = true,
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                examples =
                    @ExampleObject(
                        value =
                            """
                    {
                      "success": true,
                      "data": {
                        "courseId": 1,
                        "scrapped": true,
                        "scrapCount": 5
                      }
                    }
                    """))),
    @ApiResponse(
        responseCode = "401",
        description = "인증 실패",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
                    {"success":false,"code":"UNAUTHORIZED","message":"인증이 필요합니다."}
                    """))),
    @ApiResponse(
        responseCode = "404",
        description = "코스가 없거나 비활성·삭제 상태이거나 접근 권한이 없음",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
                    {"success":false,"code":"COURSE_NOT_FOUND","message":"코스를 찾을 수 없습니다."}
                    """))),
    @ApiResponse(
        responseCode = "409",
        description = "이미 스크랩한 코스",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
                    {"success":false,"code":"COURSE_ALREADY_SCRAPPED","message":"이미 스크랩한 코스입니다."}
                    """))),
    @ApiResponse(
        responseCode = "500",
        description = "서버 내부 오류",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            "{\"success\":false,\"code\":\"INTERNAL_SERVER_ERROR\",\"message\":\"서버 내부 오류가 발생했습니다.\"}")))
  })
  ResponseEntity<CommonResponse<CourseScrapResponse>> scrapCourse(
      @Parameter(description = "코스 식별자입니다.", example = "1", required = true) int courseId,
      @Parameter(hidden = true) Authentication authentication);

  /**
   * 인증된 회원이 코스 스크랩을 취소합니다.
   *
   * @param courseId 코스 식별자
   * @param authentication 인증된 회원 정보
   * @return 코스 스크랩 취소 결과
   */
  @Operation(
      summary = "코스 스크랩 취소",
      description =
          """
          인증된 회원이 스크랩한 코스를 취소합니다.

          - 스크랩하지 않은 상태이거나 이미 취소한 상태여도 멱등하게 `200 OK`(`scrapped: false`)를 반환합니다.
          - 대상 코스가 존재하지 않거나 접근 권한이 없으면 `404 COURSE_NOT_FOUND`를 반환합니다.
          """,
      security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH))
  @ApiResponses({
    @ApiResponse(
        responseCode = "200",
        description = "코스 스크랩 취소 성공",
        useReturnTypeSchema = true,
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                examples =
                    @ExampleObject(
                        value =
                            """
                    {
                      "success": true,
                      "data": {
                        "courseId": 1,
                        "scrapped": false
                      }
                    }
                    """))),
    @ApiResponse(
        responseCode = "401",
        description = "인증 실패",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
                    {"success":false,"code":"UNAUTHORIZED","message":"인증이 필요합니다."}
                    """))),
    @ApiResponse(
        responseCode = "404",
        description = "코스가 없거나 비활성·삭제 상태이거나 접근 권한이 없음",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
                    {"success":false,"code":"COURSE_NOT_FOUND","message":"코스를 찾을 수 없습니다."}
                    """))),
    @ApiResponse(
        responseCode = "500",
        description = "서버 내부 오류",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            "{\"success\":false,\"code\":\"INTERNAL_SERVER_ERROR\",\"message\":\"서버 내부 오류가 발생했습니다.\"}")))
  })
  ResponseEntity<CommonResponse<CancelCourseScrapResponse>> cancelCourseScrap(
      @Parameter(description = "코스 식별자입니다.", example = "1", required = true) int courseId,
      @Parameter(hidden = true) Authentication authentication);

  /**
   * 확정된 코스의 공개 범위를 변경합니다.
   *
   * @param courseId 코스 식별자
   * @param request 공개 범위 변경 요청
   * @param authentication 인증된 작성자 정보
   * @return 변경된 공개 범위 정보
   */
  @Operation(
      summary = "코스 공개 범위 설정",
      description =
          """
          확정된 코스의 공개 범위(`PUBLIC`, `PRIVATE`)를 변경합니다.

          - 작성자 본인만 변경할 수 있습니다.
          - 임시저장(`DRAFT`) 코스는 공개 범위를 변경할 수 없습니다 (`400 CANNOT_CHANGE_DRAFT_VISIBILITY`).
          """,
      security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH))
  @ApiResponses({
    @ApiResponse(
        responseCode = "200",
        description = "코스 공개 범위 변경 성공",
        useReturnTypeSchema = true,
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                examples =
                    @ExampleObject(
                        value =
                            """
                    {
                      "success": true,
                      "data": {
                        "courseId": 1,
                        "visibility": "PUBLIC",
                        "updatedAt": "2026-11-24T12:00:00"
                      }
                    }
                    """))),
    @ApiResponse(
        responseCode = "400",
        description = "입력값 누락 또는 임시저장(DRAFT) 코스의 공개 범위 변경 시도",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples = {
                  @ExampleObject(
                      name = "공개 범위 누락",
                      value =
                          """
                      {"success":false,"code":"INVALID_REQUEST","message":"공개 범위는 필수입니다."}
                      """),
                  @ExampleObject(
                      name = "임시저장 코스 변경 불가",
                      value =
                          """
                      {"success":false,"code":"CANNOT_CHANGE_DRAFT_VISIBILITY","message":"임시저장 코스는 공개 범위를 변경할 수 없습니다."}
                      """)
                })),
    @ApiResponse(
        responseCode = "401",
        description = "인증 실패",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
                    {"success":false,"code":"UNAUTHORIZED","message":"인증이 필요합니다."}
                    """))),
    @ApiResponse(
        responseCode = "404",
        description = "코스가 없거나 삭제되었거나 작성자가 아닌 경우",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
                    {"success":false,"code":"COURSE_NOT_FOUND","message":"코스를 찾을 수 없습니다."}
                    """))),
    @ApiResponse(
        responseCode = "500",
        description = "서버 내부 오류",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            "{\"success\":false,\"code\":\"INTERNAL_SERVER_ERROR\",\"message\":\"서버 내부 오류가 발생했습니다.\"}")))
  })
  ResponseEntity<CommonResponse<UpdateCourseVisibilityResponse>> updateCourseVisibility(
      @Parameter(description = "코스 식별자입니다.", example = "1", required = true) int courseId,
      UpdateCourseVisibilityRequest request,
      @Parameter(hidden = true) Authentication authentication);

  /**
   * 임시저장(DRAFT) 코스의 생성 조건을 수정합니다.
   *
   * @param courseId 코스 식별자
   * @param request 생성 조건 수정 요청 본문
   * @param authentication 인증된 회원 정보
   * @return 수정된 코스 생성 조건 및 장소 목록
   */
  @Operation(
      summary = "코스 생성 조건 수정",
      description =
          """
          임시저장(`DRAFT`) 코스의 생성 조건(행정 지역, 방문 시간, 소요 시간, 이동수단)을 수정합니다.

          - 작성자 본인만 수정할 수 있으며, 확정(`ACTIVE`) 코스는 생성 조건을 수정할 수 없습니다 (`400 CANNOT_EDIT_ACTIVE_COURSE`).
          - 요청에서 생략하거나 `null`로 전달한 항목은 기존 값을 유지합니다.
          - `region`: 시·도 2자리, 시·도+시·군·구 5자리 또는 유일한 시·군·구 3자리 코드로 입력합니다.
          - `startAt` / `endAt`: 방문 시작 및 종료 일시 (ISO 8601 형식, 종료 시각은 시작 시각 이후여야 합니다.)
          - `durationMinutes`: 예상 소요 시간(분, 1 이상의 양수)
          - `transport`: `CAR`, `WALKING`, `PUBLIC_TRANSPORT` 중 하나를 입력합니다.
          """,
      security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH))
  @ApiResponses({
    @ApiResponse(
        responseCode = "200",
        description = "코스 생성 조건 수정 성공",
        useReturnTypeSchema = true,
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                examples =
                    @ExampleObject(
                        value =
                            """
                    {
                      "success": true,
                      "data": {
                        "courseId": 1,
                        "conditions": {
                          "region": {
                            "sidoCode": "11",
                            "sidoName": "서울특별시",
                            "sigunguCode": "110",
                            "sigunguName": "종로구"
                          },
                          "startAt": "2026-12-01T10:00:00",
                          "endAt": "2026-12-01T14:00:00",
                          "durationMinutes": 240,
                          "transport": "CAR"
                        },
                        "places": [],
                        "updatedAt": "2026-11-24T18:30:00",
                        "scrapCount": 0
                      }
                    }
                    """))),
    @ApiResponse(
        responseCode = "400",
        description = "요청 유효성 검증 실패 또는 수정 불가 상태",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples = {
                  @ExampleObject(
                      name = "지역 코드 형식 오류",
                      value =
                          """
                      {"success":false,"code":"INVALID_COURSE_REGION","message":"시도 코드는 2자리, 시군구 코드는 3자리이어야 합니다."}
                      """),
                  @ExampleObject(
                      name = "종료 시각 순서 오류",
                      value =
                          """
                      {"success":false,"code":"INVALID_COURSE_END_AT","message":"종료 시각은 시작 시각 이후이어야 합니다."}
                      """),
                  @ExampleObject(
                      name = "확정 코스 수정 불가",
                      value =
                          """
                      {"success":false,"code":"CANNOT_EDIT_ACTIVE_COURSE","message":"확정된 코스는 생성 조건을 수정할 수 없습니다."}
                      """)
                })),
    @ApiResponse(
        responseCode = "401",
        description = "인증 실패",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
                    {"success":false,"code":"UNAUTHORIZED","message":"인증이 필요합니다."}
                    """))),
    @ApiResponse(
        responseCode = "404",
        description = "코스가 없거나 삭제되었거나 작성자가 아닌 경우",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
                    {"success":false,"code":"COURSE_NOT_FOUND","message":"코스를 찾을 수 없습니다."}
                    """))),
    @ApiResponse(
        responseCode = "500",
        description = "서버 내부 오류",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            "{\"success\":false,\"code\":\"INTERNAL_SERVER_ERROR\",\"message\":\"서버 내부 오류가 발생했습니다.\"}"))),
    @ApiResponse(
        responseCode = "409",
        description = "코스 확정 처리 중",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
                            {"success":false,"code":"COURSE_CONFIRMATION_IN_PROGRESS","message":"코스 확정 요청을 다시 시도해 주세요."}
                            """)))
  })
  ResponseEntity<CommonResponse<UpdateCourseConditionsResponse>> updateCourseConditions(
      @Parameter(description = "코스 식별자입니다.", example = "1", required = true) int courseId,
      UpdateCourseConditionsRequest request,
      @Parameter(hidden = true) Authentication authentication);

  /**
   * 임시저장(DRAFT) 코스의 이동수단을 변경합니다.
   *
   * @param courseId 코스 식별자
   * @param request 이동수단 변경 요청 본문
   * @param authentication 인증된 작성자 정보
   * @return 변경된 이동수단 정보
   */
  @Operation(
      summary = "코스 이동수단 변경",
      description =
          """
          임시저장(`DRAFT`) 코스의 이동수단을 변경합니다.

          - 작성자 본인만 변경할 수 있습니다.
          - 확정(`ACTIVE`) 코스는 이동수단을 변경할 수 없습니다 (`400 CANNOT_EDIT_ACTIVE_COURSE`).
          - `transport`: `CAR`, `WALKING`, `PUBLIC_TRANSPORT` 중 하나를 입력합니다.
          """,
      deprecated = true,
      security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH))
  @ApiResponses({
    @ApiResponse(
        responseCode = "200",
        description = "이동수단 변경 성공",
        useReturnTypeSchema = true,
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                examples =
                    @ExampleObject(
                        value =
                            """
                    {
                      "success": true,
                      "data": {
                        "courseId": 1,
                        "transport": "CAR"
                      }
                    }
                    """))),
    @ApiResponse(
        responseCode = "400",
        description = "요청 유효성 검증 실패 또는 수정 불가 상태",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples = {
                  @ExampleObject(
                      name = "이동수단 누락",
                      value =
                          """
                      {"success":false,"code":"COURSE_TRANSPORT_REQUIRED","message":"이동수단은 필수입니다."}
                      """),
                  @ExampleObject(
                      name = "확정 코스 수정 불가",
                      value =
                          """
                      {"success":false,"code":"CANNOT_EDIT_ACTIVE_COURSE","message":"확정된 코스는 생성 조건을 수정할 수 없습니다."}
                      """)
                })),
    @ApiResponse(
        responseCode = "401",
        description = "인증 실패",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
                    {"success":false,"code":"UNAUTHORIZED","message":"인증이 필요합니다."}
                    """))),
    @ApiResponse(
        responseCode = "404",
        description = "코스가 없거나 삭제되었거나 작성자가 아닌 경우",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
                    {"success":false,"code":"COURSE_NOT_FOUND","message":"코스를 찾을 수 없습니다."}
                    """))),
    @ApiResponse(
        responseCode = "500",
        description = "서버 내부 오류",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            "{\"success\":false,\"code\":\"INTERNAL_SERVER_ERROR\",\"message\":\"서버 내부 오류가 발생했습니다.\"}"))),
    @ApiResponse(
        responseCode = "409",
        description = "코스 확정 처리 중",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
                            {"success":false,"code":"COURSE_CONFIRMATION_IN_PROGRESS","message":"코스 확정 요청을 다시 시도해 주세요."}
                            """)))
  })
  ResponseEntity<CommonResponse<UpdateCourseTransportResponse>> updateCourseTransport(
      @Parameter(description = "코스 식별자입니다.", example = "1", required = true) int courseId,
      UpdateCourseTransportRequest request,
      @Parameter(hidden = true) Authentication authentication);

  /**
   * 인증된 회원의 추천 코스를 조회합니다.
   *
   * @param request 선택 조회 필터
   * @param authentication 인증된 회원 정보
   * @return 추천 순서의 코스 목록
   */
  @Operation(
      summary = "추천 코스 조회",
      description =
          """
          공개·확정·미삭제 코스를 추천 알고리즘으로 정렬하여 조회합니다.

          - `region`: 시·도 2자리(예: `11`) 또는 시·도+시·군·구 5자리(예: `11110`) 코드로 입력하며 생략 시 전체 지역을 대상으로 합니다.
          - `themes`: 등록된 콘셉트 이름을 같은 키로 반복하여 중복 없이 최대 2개까지 전달합니다.
          - `durationMinutes`: 저장된 총 예상시간(분, 미만료)의 상한이며, 입력 시 미확인 또는 만료된 코스는 제외됩니다.
          - `transport`: `CAR`(자동차), `WALKING`(도보), `PUBLIC_TRANSPORT`(대중교통) 중 선택합니다.
          - 선호정보 이용 미동의 또는 개인화 신호가 없으면 최근 인기순으로 대체합니다.
          - 조회 중 외부 AI를 호출하거나 추천 이유를 생성하지 않습니다.
          """,
      security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH))
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "추천 코스 조회 성공", useReturnTypeSchema = true),
    @ApiResponse(
        responseCode = "400",
        description = "지역, 콘셉트, 예상시간 또는 이동수단 조회 조건 오류",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples = {
                  @ExampleObject(
                      name = "잘못된 예상시간",
                      value =
                          """
                          {"success":false,"code":"INVALID_REQUEST","message":"예상시간 상한은 양수이어야 합니다."}
                          """),
                  @ExampleObject(
                      name = "잘못된 입력 형식",
                      value =
                          """
                          {"success":false,"code":"INVALID_REQUEST","message":"요청값이 올바르지 않습니다."}
                          """)
                })),
    @ApiResponse(
        responseCode = "401",
        description = "인증 정보가 없거나 유효하지 않은 경우",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
                            {"success":false,"code":"AUTHENTICATION_REQUIRED","message":"인증이 필요합니다."}
                            """))),
    @ApiResponse(
        responseCode = "404",
        description = "인증된 회원이 없거나 비활성 상태인 경우",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
                            {"success":false,"code":"MEMBER_NOT_FOUND","message":"회원을 찾을 수 없습니다."}
                            """))),
    @ApiResponse(
        responseCode = "403",
        description = "접근 권한이 없는 경우",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
                {"success":false,"code":"ACCESS_DENIED","message":"접근 권한이 없습니다."}
                """)))
  })
  CommonResponse<RecommendedCoursesResponse> recommend(
      @ParameterObject CourseRecommendationRequest request,
      @Parameter(hidden = true) Authentication authentication);

  /**
   * 인증된 회원이 작성한 임시저장(DRAFT) 코스 목록을 조회합니다.
   *
   * @param page 페이지 번호 (0부터 시작, 기본값 0)
   * @param size 페이지 크기 (1 이상, 기본값 20)
   * @param sort 정렬 기준 (LATEST 또는 OLDEST, 기본값 LATEST)
   * @param authentication 인증된 회원 정보
   * @return 임시저장 코스 카드 페이지 응답
   */
  @Operation(
      summary = "임시저장 코스 목록 조회",
      description =
          """
          로그인한 회원이 작성한 삭제되지 않은 임시저장(`DRAFT`) 코스 목록을 페이지 단위로 조회합니다.

          - 작성자 본인의 임시저장(`DRAFT`) 코스만 조회하며, 확정(`ACTIVE`)·삭제된 코스는 제외합니다.
          - 확정 전 AI 생성 결과(`title`, `themes`, `courseSummary`, `beforeVisit`)와 공개 범위(`visibility`)는 응답에 포함하지 않습니다.
          - `sort`는 최근 수정·생성 시각 기준 `LATEST`(최신순, 기본값) 또는 `OLDEST`(오래된순)를 지원합니다.
          - `page`는 0부터 시작하며, `size`는 1 이상의 정수를 입력합니다(기본값 20).
          """,
      security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH))
  @ApiResponses({
    @ApiResponse(
        responseCode = "200",
        description = "임시저장 코스 목록 조회 성공",
        useReturnTypeSchema = true,
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                examples =
                    @ExampleObject(
                        value =
                            """
                            {
                              "success": true,
                              "data": {
                                "content": [
                                  {
                                    "courseId": 10,
                                    "status": "DRAFT",
                                    "version": 2,
                                    "region": {
                                      "sidoCode": "11",
                                      "sidoName": "서울특별시",
                                      "sigunguCode": "110",
                                      "sigunguName": "종로구"
                                    },
                                    "transport": "WALKING",
                                    "startAt": "2026-12-01T10:00:00",
                                    "endAt": "2026-12-01T14:00:00",
                                    "placeCount": 1,
                                    "places": [
                                      {
                                        "coursePlaceId": 101,
                                        "placeId": 10,
                                        "name": "블루보틀 삼청",
                                        "category": "CAFE_DESSERT",
                                        "address": "서울특별시 종로구 북촌로 5길",
                                        "latitude": 37.58123400,
                                        "longitude": 126.98123400,
                                        "imageUrl": "https://example.com/images/place-1.jpg",
                                        "order": 1,
                                        "stayMinutes": 30
                                      }
                                    ],
                                    "createdAt": "2026-12-01T09:00:00",
                                    "updatedAt": "2026-12-01T09:30:00"
                                  }
                                ],
                                "page": 0,
                                "size": 20,
                                "totalElements": 1,
                                "totalPages": 1
                              }
                            }
                            """))),
    @ApiResponse(
        responseCode = "400",
        description = "페이지 또는 정렬 조회 조건 오류",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples = {
                  @ExampleObject(
                      name = "잘못된 페이지 조건",
                      value =
                          """
                          {"success":false,"code":"INVALID_PAGINATION","message":"페이지 요청값이 올바르지 않습니다."}
                          """),
                  @ExampleObject(
                      name = "잘못된 정렬 기준",
                      value =
                          """
                          {"success":false,"code":"INVALID_REQUEST","message":"요청값이 올바르지 않습니다."}
                          """)
                })),
    @ApiResponse(
        responseCode = "401",
        description = "인증 정보가 없거나 유효하지 않은 경우",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
                            {"success":false,"code":"AUTHENTICATION_REQUIRED","message":"인증이 필요합니다."}
                            """))),
    @ApiResponse(
        responseCode = "500",
        description = "서버 내부 오류",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
                            {"success":false,"code":"INTERNAL_SERVER_ERROR","message":"서버 내부 오류가 발생했습니다."}
                            """)))
  })
  ResponseEntity<CommonResponse<PageResponse<DraftCourseCardResponse>>> findDraftCourses(
      @Parameter(description = "페이지 번호 (0부터 시작)", example = "0") int page,
      @Parameter(description = "페이지 크기 (1 이상)", example = "20") int size,
      @Parameter(description = "정렬 기준 (LATEST: 최신순, OLDEST: 오래된순)", example = "LATEST")
          MyCourseSort sort,
      @Parameter(hidden = true) Authentication authentication);

  /**
   * 코스 임시저장(DRAFT)을 최초 생성하거나 기존 DRAFT를 갱신합니다.
   *
   * @param request 임시저장 요청 본문
   * @param authentication 인증된 회원 정보
   * @return 임시저장 결과 (최초 생성 201 Created, 갱신 200 OK)
   */
  @Operation(
      summary = "코스 임시저장",
      description =
          """
          임시저장(`DRAFT`) 코스를 최초 생성하거나 기존 `DRAFT` 코스를 갱신합니다.

          - 최초 저장 시 `courseId`를 생략하고 첫 방문을 포함한 `places`를 전달하면 새 `DRAFT`를 생성합니다 (`201 Created`, `version = 1`).
          - 기존 `DRAFT` 갱신 시 발급받은 `courseId`를 전달하며, 변경 내용을 반영하고 `version`을 1 증가시킵니다 (`200 OK`).
          - 병합 규칙: 생략한 필드는 기존 값을 유지하고, 허용된 `null`(`transport`)은 초기화합니다.
          - `places`는 전달 시 전체 방문 목록을 교체하며(기존 `coursePlaceId` 유지, 새 방문은 서버가 발급), 생략 시 유지, `[]`는 전체 삭제, `null`은 오류입니다.
          - 새 방문의 `stayMinutes` 생략 시 기본 30분이 적용되며, 입력 시 1~600분 정수만 허용합니다. 같은 장소는 최대 2회까지 추가할 수 있습니다.
          - AI 생성 필드(`title`, `themes`, `courseSummary`, `beforeVisit`)와 확정 전 `visibility`는 전달할 수 없습니다.
          - `timeEstimate`는 최신 저장 완료 후 `courseId`와 함께 별도 전송하며, `basedOnVersion`이 현재 `version`과 일치할 때만 저장합니다(편집 `version` 미증가, 불일치 시 폐기).
          """,
      security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH))
  @ApiResponses({
    @ApiResponse(
        responseCode = "200",
        description = "기존 임시저장 코스 갱신 성공",
        useReturnTypeSchema = true,
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                examples =
                    @ExampleObject(
                        value =
                            """
                            {
                              "success": true,
                              "data": {
                                "courseId": 101,
                                "status": "DRAFT",
                                "version": 2,
                                "transport": "WALKING",
                                "places": [
                                  {
                                    "placeId": 12,
                                    "coursePlaceId": 501,
                                    "order": 1,
                                    "stayMinutes": 45
                                  },
                                  {
                                    "placeId": 34,
                                    "coursePlaceId": 502,
                                    "order": 2,
                                    "stayMinutes": 30
                                  }
                                ],
                                "savedAt": "2026-11-15T10:05:00"
                              }
                            }
                            """))),
    @ApiResponse(
        responseCode = "201",
        description = "임시저장 코스 최초 생성 성공",
        useReturnTypeSchema = true,
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                examples =
                    @ExampleObject(
                        value =
                            """
                            {
                              "success": true,
                              "data": {
                                "courseId": 101,
                                "status": "DRAFT",
                                "version": 1,
                                "transport": null,
                                "places": [
                                  {
                                    "placeId": 12,
                                    "coursePlaceId": 501,
                                    "order": 1,
                                    "stayMinutes": 30
                                  }
                                ],
                                "savedAt": "2026-11-15T10:00:00"
                              }
                            }
                            """))),
    @ApiResponse(
        responseCode = "400",
        description = "요청 유효성 검증 실패, 금지 필드 포함 또는 확정 코스 수정 시도",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples = {
                  @ExampleObject(
                      name = "코스 식별자 오류",
                      value =
                          """
                          {"success":false,"code":"INVALID_COURSE_ID","message":"코스 식별자는 1 이상이어야 합니다."}
                          """),
                  @ExampleObject(
                      name = "방문 목록 오류",
                      value =
                          """
                          {"success":false,"code":"INVALID_DRAFT_PLACES","message":"임시저장 방문 장소 목록이 올바르지 않습니다."}
                          """),
                  @ExampleObject(
                      name = "장소 식별자 오류",
                      value =
                          """
                          {"success":false,"code":"INVALID_PLACE_ID","message":"장소 식별자는 1 이상이어야 합니다."}
                          """),
                  @ExampleObject(
                      name = "코스 장소 식별자 오류",
                      value =
                          """
                          {"success":false,"code":"INVALID_COURSE_PLACE_ID","message":"코스 장소 식별자가 올바르지 않습니다."}
                          """),
                  @ExampleObject(
                      name = "방문 순서 오류",
                      value =
                          """
                          {"success":false,"code":"INVALID_COURSE_PLACE_ORDER","message":"방문 순서는 1 이상이어야 합니다."}
                          """),
                  @ExampleObject(
                      name = "임시저장 체류 시간 범위 오류",
                      value =
                          """
                          {"success":false,"code":"INVALID_DRAFT_STAY_MINUTE","message":"체류 시간은 1분 이상 600분 이하이어야 합니다."}
                          """),
                  @ExampleObject(
                      name = "동일 장소 중복 추가 초과",
                      value =
                          """
                          {"success":false,"code":"MAX_PLACE_DUPLICATION_EXCEEDED","message":"동일한 장소는 코스에 최대 2회까지만 추가할 수 있습니다."}
                          """),
                  @ExampleObject(
                      name = "허용되지 않은 필드 포함",
                      value =
                          """
                          {"success":false,"code":"UNSUPPORTED_DRAFT_FIELD","message":"임시저장 요청에 허용되지 않은 필드가 포함되어 있습니다."}
                          """),
                  @ExampleObject(
                      name = "예상 이동시간 요청 오류",
                      value =
                          """
                          {"success":false,"code":"INVALID_DRAFT_TIME_ESTIMATE","message":"예상 이동시간 요청이 올바르지 않습니다."}
                          """),
                  @ExampleObject(
                      name = "확정 코스 수정 불가",
                      value =
                          """
                          {"success":false,"code":"CANNOT_EDIT_ACTIVE_COURSE","message":"확정된 코스는 생성 조건을 수정할 수 없습니다."}
                          """)
                })),
    @ApiResponse(
        responseCode = "401",
        description = "인증 실패",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
                            {"success":false,"code":"AUTHENTICATION_REQUIRED","message":"인증이 필요합니다."}
                            """))),
    @ApiResponse(
        responseCode = "404",
        description = "코스가 없거나 작성자가 아닌 경우, 또는 추가하려는 장소가 없는 경우",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples = {
                  @ExampleObject(
                      name = "코스 없음 또는 작성자 불일치",
                      value =
                          """
                          {"success":false,"code":"COURSE_NOT_FOUND","message":"코스를 찾을 수 없습니다."}
                          """),
                  @ExampleObject(
                      name = "장소 없음",
                      value =
                          """
                          {"success":false,"code":"PLACE_NOT_FOUND","message":"장소를 찾을 수 없습니다."}
                          """)
                })),
    @ApiResponse(
        responseCode = "500",
        description = "서버 내부 오류",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
                            {"success":false,"code":"INTERNAL_SERVER_ERROR","message":"서버 내부 오류가 발생했습니다."}
                            """))),
    @ApiResponse(
        responseCode = "409",
        description = "코스 확정 처리 중",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
                            {"success":false,"code":"COURSE_CONFIRMATION_IN_PROGRESS","message":"코스 확정 요청을 다시 시도해 주세요."}
                            """)))
  })
  ResponseEntity<CommonResponse<SaveCourseDraftResponse>> saveDraft(
      SaveCourseDraftRequest request, @Parameter(hidden = true) Authentication authentication);

  /**
   * 코스 식별자로 저장된 예상시간 스냅샷을 조회합니다.
   *
   * @param courseId 코스 식별자
   * @param authentication 선택 인증 정보
   * @return 저장된 예상시간 스냅샷 응답
   */
  @Operation(
      summary = "코스 예상시간 조회",
      description =
          """
          코스에 저장된 체류시간 합계, 장소 간 이동시간 합계, 총 예상시간 스냅샷을 조회합니다.

          - 인증은 선택이며, 공개·확정 코스는 비회원도 조회할 수 있습니다.
          - 비공개(`PRIVATE`) 코스와 임시저장(`DRAFT`) 코스는 작성자 본인만 조회할 수 있으며, 권한이 없으면 `404 COURSE_NOT_FOUND`를 반환합니다.
          - `estimatedTotalMinutes`는 `totalStayMinutes + totalTravelMinutes`이며, 체류시간 또는 이동시간이 미입력·미확인 상태이면 `null`입니다.
          - 이동시간이 저장되지 않았으면 `totalTravelMinutes`는 `null`이며 `0`분으로 대체하지 않습니다.
          - 유효기간(24시간)이 만료된 경우 기존 저장 값을 참고용으로 반환하며, 공개 시간 필터 대상에서는 제외됩니다.
          """)
  @ApiResponses({
    @ApiResponse(
        responseCode = "200",
        description = "코스 예상시간 조회 성공",
        useReturnTypeSchema = true,
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                examples = {
                  @ExampleObject(
                      name = "예상시간 저장 완료",
                      value =
                          """
                          {
                            "success": true,
                            "data": {
                              "totalStayMinutes": 120,
                              "totalTravelMinutes": 25,
                              "estimatedTotalMinutes": 145,
                              "basedOnVersion": 2,
                              "calculatedAt": "2026-11-15T10:05:00",
                              "expiresAt": "2026-11-16T10:05:00"
                            }
                          }
                          """),
                  @ExampleObject(
                      name = "이동시간 미저장",
                      value =
                          """
                          {
                            "success": true,
                            "data": {
                              "totalStayMinutes": 90,
                              "totalTravelMinutes": null,
                              "estimatedTotalMinutes": null,
                              "basedOnVersion": 1,
                              "calculatedAt": null,
                              "expiresAt": null
                            }
                          }
                          """)
                })),
    @ApiResponse(
        responseCode = "404",
        description = "코스가 존재하지 않거나 접근 권한이 없음",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
                            {"success":false,"code":"COURSE_NOT_FOUND","message":"코스를 찾을 수 없습니다."}
                            """))),
    @ApiResponse(
        responseCode = "500",
        description = "서버 내부 오류",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
                            {"success":false,"code":"INTERNAL_SERVER_ERROR","message":"서버 내부 오류가 발생했습니다."}
                            """)))
  })
  ResponseEntity<CommonResponse<CourseEstimatedTimeResponse>> getCourseEstimatedTime(
      @Parameter(description = "코스 식별자입니다.", example = "1", required = true) int courseId,
      @Parameter(hidden = true) Authentication authentication);

  /**
   * 임시저장(DRAFT) 코스를 검증하고 소개 생성 후 ACTIVE 상태로 최종 확정합니다.
   *
   * @param courseId 확정할 코스 식별자
   * @param request 최종 확정 요청 본문
   * @param authentication 인증된 작성자 정보
   * @return 최종 확정 결과 응답
   */
  @Operation(
      summary = "코스 최종 확정",
      description =
          """
          작성자 소유의 임시저장(`DRAFT`) 코스를 최종 확정(`ACTIVE`)하고 공개 범위를 설정합니다.

          - `coursePlaceIds`는 최소 2개 이상이어야 하며, 저장된 `DRAFT`의 방문 순서 및 `coursePlaceId` 목록과 정확히 일치해야 합니다.
          - `transport`는 저장된 `DRAFT`의 이동수단(`CAR`, `WALKING`, `PUBLIC_TRANSPORT`)과 일치해야 합니다.
          - `visibility`는 확정 후 적용할 공개 범위(`PUBLIC`, `PRIVATE`)입니다.
          - `title`, `themes`, `courseSummary`, `beforeVisit`은 요청으로 받지 않으며 서버(Spring AI)에서 생성·검증·저장합니다.
          - 코스 지역은 첫 번째 방문 장소의 지역 정보로 자동 등록됩니다.
          - 방문 날짜나 체류시간 미입력은 확정 차단 조건이 아닙니다.
          - 생성·검증·저장 중 오류가 발생하면 기존 `DRAFT` 상태를 유지합니다. 확정 처리 중 편집·중복 확정 요청은 409로 응답합니다.
          """,
      security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH))
  @ApiResponses({
    @ApiResponse(
        responseCode = "200",
        description = "코스 최종 확정 성공",
        useReturnTypeSchema = true,
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                examples =
                    @ExampleObject(
                        value =
                            """
                            {
                              "success": true,
                              "data": {
                                "courseId": 101,
                                "title": "성수 카페 외 1곳 코스",
                                "themes": [],
                                "courseSummary": "성수 카페에서 데이트를 시작해 보세요. 이어 서울숲을 둘러보세요. 서로의 취향을 이야기하며 여유롭게 마무리해 보세요.",
                                "status": "ACTIVE",
                                "visibility": "PUBLIC",
                                "confirmedAt": "2026-11-15T10:30:00",
                                "beforeVisit": []
                              }
                            }
                            """))),
    @ApiResponse(
        responseCode = "400",
        description = "요청 유효성 검증 실패 또는 저장된 DRAFT 정보와 불일치",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples = {
                  @ExampleObject(
                      name = "방문 목록 불일치",
                      value =
                          """
                          {"success":false,"code":"INVALID_CONFIRM_PLACES","message":"확정할 방문 장소 목록이 저장된 임시저장 정보와 일치하지 않습니다."}
                          """),
                  @ExampleObject(
                      name = "코스 장소 식별자 오류",
                      value =
                          """
                          {"success":false,"code":"INVALID_COURSE_PLACE_ID","message":"코스 장소 식별자가 올바르지 않습니다."}
                          """),
                  @ExampleObject(
                      name = "이동수단 누락",
                      value =
                          """
                          {"success":false,"code":"COURSE_TRANSPORT_REQUIRED","message":"이동수단은 필수입니다."}
                          """),
                  @ExampleObject(
                      name = "이동수단 불일치",
                      value =
                          """
                          {"success":false,"code":"INVALID_CONFIRM_TRANSPORT","message":"확정할 이동수단이 저장된 임시저장 정보와 일치하지 않습니다."}
                          """),
                  @ExampleObject(
                      name = "공개 범위 누락",
                      value =
                          """
                          {"success":false,"code":"COURSE_VISIBILITY_REQUIRED","message":"공개 범위는 필수입니다."}
                          """),
                  @ExampleObject(
                      name = "동일 장소 중복 추가 초과",
                      value =
                          """
                          {"success":false,"code":"MAX_PLACE_DUPLICATION_EXCEEDED","message":"동일한 장소는 코스에 최대 2회까지만 추가할 수 있습니다."}
                          """)
                })),
    @ApiResponse(
        responseCode = "401",
        description = "인증 실패",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
                            {"success":false,"code":"AUTHENTICATION_REQUIRED","message":"인증이 필요합니다."}
                            """))),
    @ApiResponse(
        responseCode = "404",
        description = "코스가 없거나 작성자가 아니거나 비활성·삭제된 장소가 포함됨",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples = {
                  @ExampleObject(
                      name = "코스 없음 또는 작성자 불일치",
                      value =
                          """
                          {"success":false,"code":"COURSE_NOT_FOUND","message":"코스를 찾을 수 없습니다."}
                          """),
                  @ExampleObject(
                      name = "비활성·삭제된 장소 포함",
                      value =
                          """
                          {"success":false,"code":"PLACE_NOT_FOUND","message":"장소를 찾을 수 없습니다."}
                          """)
                })),
    @ApiResponse(
        responseCode = "409",
        description = "이미 확정된 코스 또는 확정 처리 중인 코스",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples = {
                  @ExampleObject(
                      name = "이미 확정된 코스",
                      value =
                          """
                          {"success":false,"code":"COURSE_ALREADY_CONFIRMED","message":"이미 확정된 코스입니다."}
                          """),
                  @ExampleObject(
                      name = "확정 처리 중",
                      value =
                          """
                          {"success":false,"code":"COURSE_CONFIRMATION_IN_PROGRESS","message":"코스 확정 요청을 다시 시도해 주세요."}
                          """)
                })),
    @ApiResponse(
        responseCode = "500",
        description = "소개 생성 실패 또는 서버 내부 오류",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
                            {"success":false,"code":"COURSE_AI_GENERATION_FAILED","message":"코스 소개 생성에 실패했습니다."}
                            """)))
  })
  ResponseEntity<CommonResponse<ConfirmCourseResponse>> confirmCourse(
      @Parameter(description = "확정할 코스 식별자입니다.", example = "101", required = true) int courseId,
      ConfirmCourseRequest request,
      @Parameter(hidden = true) Authentication authentication);
}
