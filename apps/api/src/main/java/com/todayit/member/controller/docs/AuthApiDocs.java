package com.todayit.member.controller.docs;

import com.todayit.common.openapi.OpenApiConfig;
import com.todayit.common.response.CommonResponse;
import com.todayit.common.response.ErrorResponse;
import com.todayit.member.dto.request.EmailVerificationConfirmRequest;
import com.todayit.member.dto.request.EmailVerificationRequest;
import com.todayit.member.dto.request.GoogleLoginRequest;
import com.todayit.member.dto.request.KakaoLoginRequest;
import com.todayit.member.dto.request.LoginRequest;
import com.todayit.member.dto.request.LogoutRequest;
import com.todayit.member.dto.request.PasswordResetRequest;
import com.todayit.member.dto.request.SignupRequest;
import com.todayit.member.dto.request.TokenRefreshRequest;
import com.todayit.member.dto.response.EmailAvailabilityResponse;
import com.todayit.member.dto.response.EmailVerificationConfirmResponse;
import com.todayit.member.dto.response.EmailVerificationResponse;
import com.todayit.member.dto.response.GoogleLoginResponse;
import com.todayit.member.dto.response.KakaoLoginResponse;
import com.todayit.member.dto.response.LoginResponse;
import com.todayit.member.dto.response.SignupResponse;
import com.todayit.member.dto.response.TokenRefreshResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.parameters.RequestBody;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;

/** 로그인, 회원가입, 이메일 인증 및 토큰 관리 API 명세입니다. */
@Tag(name = "인증", description = "로컬·Google·Kakao 로그인, 회원가입, 이메일 인증 및 토큰 관리 API")
public interface AuthApiDocs {
  /**
   * 이메일과 비밀번호로 로그인합니다.
   *
   * @param request 로그인 요청
   * @return 회원 정보와 인증 토큰
   */
  @Operation(summary = "로그인", description = "로컬 계정의 이메일과 비밀번호를 확인하고 Access/Refresh Token을 발급합니다.")
  @ApiResponses({
    @ApiResponse(
        responseCode = "200",
        description = "로그인 성공",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                examples =
                    @ExampleObject(
                        value =
                            "{\"success\":true,\"data\":{\"accessToken\":\"eyJ...\",\"refreshToken\":\"example-refresh-token\",\"expiresIn\":3600,\"member\":{\"memberId\":\"123e4567-e89b-12d3-a456-426614174000\",\"nickname\":\"유저\",\"coupleConnected\":false,\"roles\":[\"USER\"]}}}"))),
    @ApiResponse(
        responseCode = "400",
        description = "이메일 또는 비밀번호 입력값 오류",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples = {
                  @ExampleObject(
                      name = "이메일 누락",
                      value =
                          "{\"success\":false,\"code\":\"INVALID_REQUEST\",\"message\":\"이메일은 필수입니다.\"}"),
                  @ExampleObject(
                      name = "비밀번호 누락",
                      value =
                          "{\"success\":false,\"code\":\"INVALID_REQUEST\",\"message\":\"비밀번호는 필수입니다.\"}"),
                  @ExampleObject(
                      name = "비밀번호 72바이트 초과",
                      value =
                          "{\"success\":false,\"code\":\"INVALID_REQUEST\",\"message\":\"비밀번호는 UTF-8 기준 72바이트 이하로 입력해 주세요.\"}")
                })),
    @ApiResponse(
        responseCode = "401",
        description = "로그인 실패 또는 로그인 잠금",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples = {
                  @ExampleObject(
                      name = "로그인 실패",
                      value =
                          "{\"success\":false,\"code\":\"LOGIN_FAILED\",\"message\":\"이메일 또는 비밀번호가 올바르지 않습니다.\",\"failureCount\":1,\"maxFailureCount\":5}"),
                  @ExampleObject(
                      name = "로그인 잠금",
                      value =
                          "{\"success\":false,\"code\":\"LOGIN_LOCKED\",\"message\":\"로그인 시도 횟수를 초과했습니다. 비밀번호를 변경해주세요.\",\"failureCount\":5,\"maxFailureCount\":5}")
                }))
  })
  ResponseEntity<CommonResponse<LoginResponse>> login(LoginRequest request);

  /**
   * Google 인가 코드로 로그인하거나 신규 회원가입을 준비합니다.
   *
   * @param request Google 인가 코드와 Redirect URI
   * @return 기존 회원의 로그인 토큰 또는 신규 회원 임시 가입 토큰
   */
  @Operation(
      summary = "Google 로그인",
      description =
          "Google Authorization Code를 검증합니다. "
              + "가입된 Google 회원은 Access/Refresh Token을 발급받고, "
              + "신규 사용자는 30분 유효한 signupToken을 발급받습니다. "
              + "탈퇴 이전에 발급된 signupToken은 사용할 수 없습니다. "
              + "같은 이메일의 로컬 계정과 자동으로 연결하지 않습니다.")
  @ApiResponses({
    @ApiResponse(
        responseCode = "200",
        description = "기존 회원 로그인 또는 신규 회원 인증 성공",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                examples = {
                  @ExampleObject(
                      name = "기존 Google 회원",
                      value =
                          """
                                                                              {
                                                                                "success": true,
                                                                                "data": {
                                                                                  "isNewMember": false,
                                                                                  "accessToken": "eyJ...",
                                                                                  "refreshToken": "example-refresh-token",
                                                                                  "expiresIn": 1800,
                                                                                  "member": {
                                                                                    "memberId": "123e4567-e89b-12d3-a456-426614174000",
                                                                                    "nickname": "유저",
                                                                                    "coupleConnected": false,
                                                                                    "roles": ["USER"]
                                                                                  }
                                                                                }
                                                                              }
                                                                              """),
                  @ExampleObject(
                      name = "신규 Google 사용자",
                      value =
                          """
                                                                              {
                                                                                "success": true,
                                                                                "data": {
                                                                                  "isNewMember": true,
                                                                                  "signupToken": "example-signup-token"
                                                                                }
                                                                              }
                                                                              """)
                })),
    @ApiResponse(
        responseCode = "400",
        description = "Google 인가 코드 또는 Redirect URI 누락",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples = {
                  @ExampleObject(
                      name = "Google 인가 코드 누락",
                      value =
                          "{\"success\":false,\"code\":\"INVALID_REQUEST\",\"message\":\"Google 인가 코드는 필수입니다.\"}"),
                  @ExampleObject(
                      name = "Redirect URI 누락",
                      value =
                          "{\"success\":false,\"code\":\"INVALID_REQUEST\",\"message\":\"Redirect URI는 필수입니다.\"}")
                })),
    @ApiResponse(
        responseCode = "401",
        description = "Google 인증 실패",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples = {
                  @ExampleObject(
                      name = "Google 인증 실패",
                      value =
                          """
                                                                            {
                                                                              "success": false,
                                                                              "code": "GOOGLE_AUTHENTICATION_FAILED",
                                                                              "message": "Google 인증에 실패했습니다."
                                                                            }
                                                                            """)
                })),
    @ApiResponse(
        responseCode = "404",
        description = "인증 완료 후 로그인 토큰 발급 전에 회원이 탈퇴하거나 비활성화된 경우",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        name = "로그인 토큰 발급 대상 회원 없음",
                        value =
                            "{\"success\":false,\"code\":\"MEMBER_NOT_FOUND\","
                                + "\"message\":\"회원을 찾을 수 없습니다.\"}"))),
    @ApiResponse(
        responseCode = "500",
        description = "Google 인증 서버 통신 장애",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
                                                            {
                                                              "success": false,
                                                              "code": "GOOGLE_AUTH_SERVER_ERROR",
                                                              "message": "Google 인증 서버에 연결할 수 없습니다."
                                                            }
                                                            """)))
  })
  ResponseEntity<CommonResponse<GoogleLoginResponse>> googleLogin(GoogleLoginRequest request);

  /**
   * Kakao 인가 코드로 로그인하거나 신규 회원가입을 준비합니다.
   *
   * @param request Kakao 인가 코드와 Redirect URI
   * @return 기존 회원의 로그인 토큰 또는 신규 회원 임시 가입 토큰
   */
  @Operation(
      summary = "Kakao 로그인",
      description =
          "Kakao Authorization Code로 Access Token을 발급받고 사용자 정보를 조회합니다. "
              + "가입된 Kakao 회원은 Access/Refresh Token을 발급받으며, "
              + "신규 사용자는 30분 유효한 signupToken을 발급받습니다. "
              + "탈퇴 이전에 발급된 signupToken은 사용할 수 없습니다. "
              + "이메일이 없는 Kakao 계정도 가입할 수 있습니다. "
              + "같은 이메일의 LOCAL 또는 GOOGLE 계정과 자동 연결하지 않습니다.")
  @ApiResponses({
    @ApiResponse(
        responseCode = "200",
        description = "기존 회원 로그인 또는 신규 회원 인증 성공",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                examples = {
                  @ExampleObject(
                      name = "기존 Kakao 회원",
                      value =
                          """
                                                                              {
                                                                                "success": true,
                                                                                "data": {
                                                                                  "isNewMember": false,
                                                                                  "accessToken": "eyJ...",
                                                                                  "refreshToken": "example-refresh-token",
                                                                                  "expiresIn": 1800,
                                                                                  "member": {
                                                                                    "memberId": "123e4567-e89b-12d3-a456-426614174000",
                                                                                    "nickname": "오늘이",
                                                                                    "coupleConnected": false,
                                                                                    "roles": ["USER"]
                                                                                  }
                                                                                }
                                                                              }
                                                                              """),
                  @ExampleObject(
                      name = "신규 Kakao 사용자",
                      value =
                          """
                                                                              {
                                                                                "success": true,
                                                                                "data": {
                                                                                  "isNewMember": true,
                                                                                  "signupToken": "example-signup-token"
                                                                                }
                                                                              }
                                                                              """)
                })),
    @ApiResponse(
        responseCode = "400",
        description = "Kakao 인가 코드 또는 Redirect URI 누락",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples = {
                  @ExampleObject(
                      name = "Kakao 인가 코드 누락",
                      value =
                          "{\"success\":false,\"code\":\"INVALID_REQUEST\",\"message\":\"Kakao 인가 코드는 필수입니다.\"}"),
                  @ExampleObject(
                      name = "Redirect URI 누락",
                      value =
                          "{\"success\":false,\"code\":\"INVALID_REQUEST\",\"message\":\"Redirect URI는 필수입니다.\"}")
                })),
    @ApiResponse(
        responseCode = "401",
        description = "Kakao 인증 실패",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
                                                            {
                                                              "success": false,
                                                              "code": "KAKAO_AUTHENTICATION_FAILED",
                                                              "message": "Kakao 인증에 실패했습니다."
                                                            }
                                                            """))),
    @ApiResponse(
        responseCode = "404",
        description = "인증 완료 후 로그인 토큰 발급 전에 회원이 탈퇴하거나 비활성화된 경우",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        name = "로그인 토큰 발급 대상 회원 없음",
                        value =
                            "{\"success\":false,\"code\":\"MEMBER_NOT_FOUND\","
                                + "\"message\":\"회원을 찾을 수 없습니다.\"}"))),
    @ApiResponse(
        responseCode = "500",
        description = "Kakao 인증 서버 통신 장애",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            """
                                                            {
                                                              "success": false,
                                                              "code": "KAKAO_AUTH_SERVER_ERROR",
                                                              "message": "Kakao 인증 서버에 연결할 수 없습니다."
                                                            }
                                                            """)))
  })
  ResponseEntity<CommonResponse<KakaoLoginResponse>> kakaoLogin(KakaoLoginRequest request);

  /**
   * 현재 기기의 로그인 세션을 종료합니다.
   *
   * @param authentication 인증된 회원
   * @param request 로그아웃할 Refresh Token
   * @return 본문 없는 응답
   */
  @Operation(
      summary = "로그아웃",
      description = "Bearer Access Token으로 인증한 회원의 지정된 Refresh Token 세션을 종료합니다.",
      security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH))
  @ApiResponses({
    @ApiResponse(responseCode = "204", description = "로그아웃 성공 (응답 본문 없음)"),
    @ApiResponse(
        responseCode = "400",
        description = "Refresh Token 누락",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            "{\"success\":false,\"code\":\"INVALID_REQUEST\",\"message\":\"Refresh Token은 필수입니다.\"}"))),
    @ApiResponse(
        responseCode = "401",
        description = "인증 필요",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            "{\"success\":false,\"code\":\"AUTHENTICATION_REQUIRED\",\"message\":\"인증이 필요합니다.\"}")))
  })
  ResponseEntity<Void> logout(Authentication authentication, LogoutRequest request);

  /**
   * 이메일의 사용 가능 여부를 확인합니다.
   *
   * @param email 확인할 이메일
   * @return 이메일과 사용 가능 여부
   */
  @Operation(summary = "이메일 중복 확인", description = "로컬 계정으로 등록된 이메일인지 확인합니다.")
  @ApiResponses({
    @ApiResponse(
        responseCode = "200",
        description = "조회 성공",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                examples =
                    @ExampleObject(
                        value =
                            "{\"success\":true,\"data\":{\"email\":\"user@example.com\",\"available\":true}}"))),
    @ApiResponse(
        responseCode = "400",
        description = "이메일 누락 또는 100자 초과",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples = {
                  @ExampleObject(
                      name = "이메일 누락",
                      value =
                          """
                                                                            {
                                                                              "success": false,
                                                                              "code": "INVALID_REQUEST",
                                                                              "message": "이메일은 필수입니다."
                                                                            }
                                                                            """),
                  @ExampleObject(
                      name = "이메일 100자 초과",
                      value =
                          """
                                                                            {
                                                                              "success": false,
                                                                              "code": "INVALID_REQUEST",
                                                                              "message": "이메일은 100자 이하로 입력해 주세요."
                                                                            }
                                                                            """)
                }))
  })
  ResponseEntity<CommonResponse<EmailAvailabilityResponse>> checkEmail(String email);

  /**
   * LOCAL·GOOGLE·KAKAO 회원가입을 처리합니다.
   *
   * @param request 회원가입 요청
   * @return 생성된 회원 정보
   */
  @Operation(
      summary = "회원가입 (LOCAL / GOOGLE / KAKAO)",
      description =
          "LOCAL은 이메일 인증 토큰과 비밀번호를 사용합니다. "
              + "GOOGLE과 KAKAO는 각 소셜 로그인 API에서 발급한 signupToken을 사용합니다. "
              + "GOOGLE과 KAKAO는 이메일을 저장하지 않고 제공자의 고유 ID로 회원을 식별합니다. "
              + "필수 약관은 TOS, ACCOUNT_PRIVACY이며 동의값은 true여야 합니다. "
              + "PREFERENCE, PROFILE_IMAGE는 선택 약관입니다. "
              + "프로필 이미지는 가입 후 별도 API에서 등록합니다."
              + "탈퇴 이전에 발급된 회원가입 인증 토큰은 사용할 수 없습니다. "
              + "동일 계정으로 재가입하려면 새로운 인증 절차가 필요합니다. ",
      requestBody =
          @RequestBody(
              required = true,
              description = "가입 방식별 인증 정보, 닉네임 및 약관 동의 여부",
              content =
                  @Content(
                      mediaType = MediaType.APPLICATION_JSON_VALUE,
                      schema = @Schema(implementation = SignupRequest.class),
                      examples = {
                        @ExampleObject(
                            name = "LOCAL 회원가입",
                            value =
                                """
                                                                      {
                                                                        "provider": "LOCAL",
                                                                        "email": "user@example.com",
                                                                        "emailVerificationToken": "example-verification-token",
                                                                        "password": "ExamplePassword123!",
                                                                        "nickname": "유저",
                                                                        "agreements": {
                                                                          "TOS": true,
                                                                          "ACCOUNT_PRIVACY": true,
                                                                          "PREFERENCE": false,
                                                                          "PROFILE_IMAGE": false
                                                                        }
                                                                      }
                                                                      """),
                        @ExampleObject(
                            name = "GOOGLE 회원가입",
                            value =
                                """
                                                                      {
                                                                        "provider": "GOOGLE",
                                                                        "signupToken": "example-signup-token",
                                                                        "nickname": "유저",
                                                                        "agreements": {
                                                                          "TOS": true,
                                                                          "ACCOUNT_PRIVACY": true,
                                                                          "PREFERENCE": false,
                                                                          "PROFILE_IMAGE": false
                                                                        }
                                                                      }
                                                                      """),
                        @ExampleObject(
                            name = "KAKAO 회원가입",
                            value =
                                """
                                                                  {
                                                                    "provider": "KAKAO",
                                                                    "signupToken": "example-kakao-signup-token",
                                                                    "nickname": "오늘이",
                                                                    "agreements": {
                                                                      "TOS": true,
                                                                      "ACCOUNT_PRIVACY": true,
                                                                      "PREFERENCE": false,
                                                                      "PROFILE_IMAGE": false
                                                                    }
                                                                  }
                                                                  """)
                      })))
  @ApiResponses({
    @ApiResponse(
        responseCode = "201",
        description = "회원가입 성공",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                examples = {
                  @ExampleObject(
                      name = "LOCAL 회원가입 성공",
                      value =
                          """
                                                                  {
                                                                    "success": true,
                                                                    "data": {
                                                                      "memberId": "123e4567-e89b-12d3-a456-426614174000",
                                                                      "email": "user@example.com",
                                                                      "nickname": "유저",
                                                                      "coupleConnected": false,
                                                                      "createdAt": "2026-10-11T09:00:00"
                                                                    }
                                                                  }
                                                                  """),
                  @ExampleObject(
                      name = "GOOGLE·KAKAO 회원가입 성공",
                      value =
                          """
                                                                  {
                                                                    "success": true,
                                                                    "data": {
                                                                      "memberId": "123e4567-e89b-12d3-a456-426614174000",
                                                                      "email": null,
                                                                      "nickname": "오늘이",
                                                                      "coupleConnected": false,
                                                                      "createdAt": "2026-10-11T09:00:00"
                                                                    }
                                                                  }
                                                                  """)
                })),
    @ApiResponse(
        responseCode = "400",
        description = "필수 입력, 형식, 약관 동의, 이메일 인증 또는 소셜 가입 토큰 오류",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples = {
                  @ExampleObject(
                      name = "이메일 누락",
                      value =
                          "{\"success\":false,\"code\":\"INVALID_REQUEST\",\"message\":\"이메일은 필수입니다.\"}"),
                  @ExampleObject(
                      name = "이메일 100자 초과",
                      value =
                          "{\"success\":false,\"code\":\"INVALID_REQUEST\",\"message\":\"이메일은 100자 이하로 입력해 주세요.\"}"),
                  @ExampleObject(
                      name = "이메일 인증 토큰 누락",
                      value =
                          "{\"success\":false,\"code\":\"INVALID_REQUEST\",\"message\":\"이메일 인증 토큰은 필수입니다.\"}"),
                  @ExampleObject(
                      name = "비밀번호 누락",
                      value =
                          "{\"success\":false,\"code\":\"INVALID_REQUEST\",\"message\":\"비밀번호는 필수입니다.\"}"),
                  @ExampleObject(
                      name = "비밀번호 길이 오류",
                      value =
                          "{\"success\":false,\"code\":\"INVALID_REQUEST\",\"message\":\"비밀번호는 10자 이상 72자 이하로 입력해 주세요.\"}"),
                  @ExampleObject(
                      name = "비밀번호 바이트 초과",
                      value =
                          "{\"success\":false,\"code\":\"INVALID_REQUEST\",\"message\":\"비밀번호는 UTF-8 기준 72바이트 이하로 입력해 주세요.\"}"),
                  @ExampleObject(
                      name = "비밀번호 형식 오류",
                      value =
                          "{\"success\":false,\"code\":\"INVALID_REQUEST\",\"message\":\"비밀번호는 영문, 숫자, 특수문자를 각각 1개 이상 포함해야 합니다.\"}"),
                  @ExampleObject(
                      name = "금칙어 비밀번호",
                      value =
                          "{\"success\":false,\"code\":\"INVALID_REQUEST\",\"message\":\"쉽게 추측되거나 유출된 비밀번호입니다. 다른 비밀번호를 입력해 주세요.\"}"),
                  @ExampleObject(
                      name = "LOCAL 가입에 소셜 토큰 입력",
                      value =
                          "{\"success\":false,\"code\":\"INVALID_REQUEST\",\"message\":\"LOCAL 회원가입에는 signupToken을 사용할 수 없습니다.\"}"),
                  @ExampleObject(
                      name = "Google 가입 토큰 누락",
                      value =
                          "{\"success\":false,\"code\":\"INVALID_REQUEST\",\"message\":\"Google 회원가입 토큰은 필수입니다.\"}"),
                  @ExampleObject(
                      name = "Google 가입에 로컬 정보 입력",
                      value =
                          "{\"success\":false,\"code\":\"INVALID_REQUEST\",\"message\":\"GOOGLE 회원가입에는 이메일 인증 정보나 비밀번호를 입력할 수 없습니다.\"}"),
                  @ExampleObject(
                      name = "Kakao 가입 토큰 누락",
                      value =
                          "{\"success\":false,\"code\":\"INVALID_REQUEST\",\"message\":\"Kakao 회원가입 토큰은 필수입니다.\"}"),
                  @ExampleObject(
                      name = "Kakao 가입에 로컬 정보 입력",
                      value =
                          "{\"success\":false,\"code\":\"INVALID_REQUEST\",\"message\":\"KAKAO 회원가입에는 이메일 인증 정보나 비밀번호를 입력할 수 없습니다.\"}"),
                  @ExampleObject(
                      name = "닉네임 누락",
                      value =
                          "{\"success\":false,\"code\":\"INVALID_REQUEST\",\"message\":\"닉네임은 필수입니다.\"}"),
                  @ExampleObject(
                      name = "닉네임 길이 오류",
                      value =
                          "{\"success\":false,\"code\":\"INVALID_REQUEST\",\"message\":\"닉네임은 2자 이상 8자 이하이어야 합니다.\"}"),
                  @ExampleObject(
                      name = "닉네임 문자 형식 오류",
                      value =
                          "{\"success\":false,\"code\":\"INVALID_REQUEST\",\"message\":\"닉네임은 한글, 영문, 숫자만 사용할 수 있습니다.\"}"),
                  @ExampleObject(
                      name = "닉네임 금칙어",
                      value =
                          "{\"success\":false,\"code\":\"INVALID_REQUEST\",\"message\":\"사용할 수 없는 닉네임입니다.\"}"),
                  @ExampleObject(
                      name = "약관 동의 정보 누락",
                      value =
                          "{\"success\":false,\"code\":\"INVALID_REQUEST\",\"message\":\"약관 동의 정보는 필수입니다.\"}"),
                  @ExampleObject(
                      name = "알 수 없는 약관 코드",
                      value =
                          "{\"success\":false,\"code\":\"INVALID_REQUEST\",\"message\":\"유효하지 않은 약관 코드가 포함되어 있습니다.\"}"),
                  @ExampleObject(
                      name = "약관 동의값 누락",
                      value =
                          "{\"success\":false,\"code\":\"INVALID_REQUEST\",\"message\":\"약관 동의 여부를 확인해 주세요.\"}"),
                  @ExampleObject(
                      name = "필수 약관 미동의",
                      value =
                          "{\"success\":false,\"code\":\"INVALID_REQUEST\",\"message\":\"필수 약관과 동의 항목을 확인해 주세요.\"}"),
                  @ExampleObject(
                      name = "이메일 인증 토큰 오류",
                      value =
                          "{\"success\":false,\"code\":\"EMAIL_VERIFICATION_TOKEN_INVALID\",\"message\":\"이메일 인증 정보가 유효하지 않습니다.\"}"),
                  @ExampleObject(
                      name = "Google 가입 토큰 오류",
                      value =
                          "{\"success\":false,\"code\":\"GOOGLE_SIGNUP_TOKEN_INVALID\",\"message\":\"Google 회원가입 인증 정보가 만료되었거나 유효하지 않습니다.\"}"),
                  @ExampleObject(
                      name = "Kakao 가입 토큰 오류",
                      value =
                          "{\"success\":false,\"code\":\"KAKAO_SIGNUP_TOKEN_INVALID\",\"message\":\"Kakao 회원가입 인증 정보가 만료되었거나 유효하지 않습니다.\"}")
                })),
    @ApiResponse(
        responseCode = "409",
        description = "이메일, 닉네임 또는 소셜 계정 중복",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples = {
                  @ExampleObject(
                      name = "이메일 중복",
                      value =
                          "{\"success\":false,\"code\":\"EMAIL_ALREADY_EXISTS\",\"message\":\"이미 사용 중인 이메일입니다.\"}"),
                  @ExampleObject(
                      name = "닉네임 중복",
                      value =
                          "{\"success\":false,\"code\":\"NICKNAME_ALREADY_EXISTS\",\"message\":\"이미 사용 중인 닉네임입니다.\"}"),
                  @ExampleObject(
                      name = "Google 계정 중복",
                      value =
                          "{\"success\":false,\"code\":\"GOOGLE_ACCOUNT_ALREADY_EXISTS\",\"message\":\"이미 가입된 Google 계정입니다.\"}"),
                  @ExampleObject(
                      name = "Kakao 계정 중복",
                      value =
                          """
                                                                  {
                                                                    "success": false,
                                                                    "code": "KAKAO_ACCOUNT_ALREADY_EXISTS",
                                                                    "message": "이미 가입된 Kakao 계정입니다."
                                                                  }
                                                                  """)
                }))
  })
  ResponseEntity<CommonResponse<SignupResponse>> signup(SignupRequest request);

  /**
   * 이메일 인증번호를 발급하고 발송합니다.
   *
   * @param request 인증번호 발급 요청
   * @return 인증번호 유효 시간과 재발송 대기 시간
   */
  @Operation(
      summary = "이메일 인증번호 발송",
      description =
          """
                    회원가입 또는 비밀번호 재설정을 위한 이메일 인증번호를 발송합니다.

                    ### 인증 목적
                    - SIGNUP: 회원가입
                    - PASSWORD_RESET: 비밀번호 재설정
                    - 비밀번호 재설정은 활성 LOCAL 회원에게만 메일을 발송합니다.
                    - 재설정 대상 회원이 없는 경우에도 동일한 성공 응답과 발송 제한을 적용합니다.

                    ### 발송 정책
                    - 인증번호는 숫자 6자리이며 30분 동안 유효합니다.
                    - 동일 인증 목적의 일반 재발송은 1분 후 가능합니다.
                    - 동일 이메일의 발송 시도는 인증 목적과 관계없이 합산합니다.
                    - 10분 이내 최대 5회까지 발송할 수 있으며, 한도에 도달하면 30분간 추가 발송을 제한합니다.
                    - 실패한 이메일 발송 시도도 발송 횟수에 포함합니다.

                    ### 재발송
                    - 발송 성공 후 기존 인증번호를 교체하고 입력 실패 횟수를 초기화합니다.
                    - 일반 재발송에 실패하면 기존 유효 인증번호를 유지합니다.
                    - 단, 3회 오입력으로 무효화된 번호는 복구하지 않습니다.
                    - 비밀번호 재설정 인증번호는 발급 당시 회원에게만 사용할 수 있습니다.
                    """,
      requestBody =
          @RequestBody(
              required = true,
              description = "이메일과 인증 목적을 전달합니다.",
              content =
                  @Content(
                      mediaType = MediaType.APPLICATION_JSON_VALUE,
                      schema = @Schema(implementation = EmailVerificationRequest.class),
                      examples = {
                        @ExampleObject(
                            name = "회원가입 인증번호 발송",
                            value =
                                """
                                                    {
                                                      "email": "user@example.com",
                                                      "purpose": "SIGNUP"
                                                    }
                                                    """),
                        @ExampleObject(
                            name = "비밀번호 재설정 인증번호 발송",
                            value =
                                """
                                                    {
                                                      "email": "user@example.com",
                                                      "purpose": "PASSWORD_RESET"
                                                    }
                                                    """)
                      })))
  @ApiResponses({
    @ApiResponse(
        responseCode = "200",
        description = "인증번호 발송 요청 성공",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                examples = {
                  @ExampleObject(
                      name = "회원가입 인증번호 발송",
                      value =
                          """
                                                                            {
                                                                              "success": true,
                                                                              "data": {
                                                                                "email": "user@example.com",
                                                                                "purpose": "SIGNUP",
                                                                                "expiresIn": 1800,
                                                                                "resendAvailableIn": 60
                                                                              }
                                                                            }
                                                                            """),
                  @ExampleObject(
                      name = "비밀번호 재설정 인증번호 발송 요청",
                      value =
                          """
                                                                            {
                                                                              "success": true,
                                                                              "data": {
                                                                                "email": "user@example.com",
                                                                                "purpose": "PASSWORD_RESET",
                                                                                "expiresIn": 1800,
                                                                                "resendAvailableIn": 60
                                                                              }
                                                                            }
                                                                            """)
                })),
    @ApiResponse(
        responseCode = "400",
        description = "요청값 오류, 재발송 대기 또는 발송 횟수 제한",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples = {
                  @ExampleObject(
                      name = "요청 본문 누락 또는 JSON 형식 오류",
                      value =
                          "{\"success\":false,\"code\":\"INVALID_REQUEST\",\"message\":\"요청값이 올바르지 않습니다.\"}"),
                  @ExampleObject(
                      name = "지원하지 않는 인증 목적",
                      value =
                          "{\"success\":false,\"code\":\"INVALID_REQUEST\",\"message\":\"요청값이 올바르지 않습니다.\"}"),
                  @ExampleObject(
                      name = "이메일 누락",
                      value =
                          "{\"success\":false,\"code\":\"INVALID_REQUEST\",\"message\":\"이메일은 필수입니다.\"}"),
                  @ExampleObject(
                      name = "이메일 100자 초과",
                      value =
                          "{\"success\":false,\"code\":\"INVALID_REQUEST\",\"message\":\"이메일은 100자 이하로 입력해 주세요.\"}"),
                  @ExampleObject(
                      name = "인증 목적 누락",
                      value =
                          "{\"success\":false,\"code\":\"INVALID_REQUEST\",\"message\":\"인증 목적은 필수입니다.\"}"),
                  @ExampleObject(
                      name = "1분 재발송 제한",
                      value =
                          "{\"success\":false,\"code\":\"EMAIL_VERIFICATION_RESEND_TOO_SOON\",\"message\":\"인증번호는 1분 후 다시 요청할 수 있습니다.\"}"),
                  @ExampleObject(
                      name = "30분 발송 제한",
                      value =
                          "{\"success\":false,\"code\":\"EMAIL_VERIFICATION_SEND_LIMIT_EXCEEDED\",\"message\":\"이메일 인증 요청 횟수를 초과했습니다. 30분 후 다시 시도해 주세요.\"}")
                })),
    @ApiResponse(
        responseCode = "500",
        description = "인증 이메일 발송 또는 인증번호 활성화 실패",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples = {
                  @ExampleObject(
                      name = "인증 이메일 발송 실패",
                      value =
                          "{\"success\":false,\"code\":\"EMAIL_DELIVERY_FAILED\",\"message\":\"인증 이메일 발송에 실패했습니다.\"}"),
                  @ExampleObject(
                      name = "인증번호 활성화 실패",
                      value =
                          "{\"success\":false,\"code\":\"EMAIL_VERIFICATION_ACTIVATION_FAILED\",\"message\":\"인증번호 발송 후 인증 상태 저장에 실패했습니다. 잠시 후 다시 시도해 주세요.\"}")
                }))
  })
  ResponseEntity<CommonResponse<EmailVerificationResponse>> issueEmailVerification(
      EmailVerificationRequest request);

  /**
   * 이메일 인증번호를 검증하고 완료 토큰을 발급합니다.
   *
   * @param request 인증번호 확인 요청
   * @return 인증 완료 토큰과 유효 시간
   */
  @Operation(
      summary = "이메일 인증번호 확인",
      description =
          """
                    이메일로 발송된 인증번호를 확인하고 인증 완료 토큰을 발급합니다.

                    ### 인증 완료
                    - SIGNUP: verificationToken을 반환합니다.
                    - PASSWORD_RESET: resetToken을 반환합니다.
                    - 인증 완료 토큰은 30분 동안 유효하며 다른 목적의 API에는 사용할 수 없습니다.
                    - 인증에 성공한 인증번호는 재사용할 수 없습니다.
                    - 새 resetToken을 발급하면 이전 resetToken은 무효화됩니다.

                    ### 인증 실패 및 자동 재발급
                    - 인증번호가 올바르지 않으면 failureCount와 maxFailureCount를 반환합니다.
                    - 3회 오입력하면 기존 인증번호를 즉시 무효화하고 자동 재발급을 진행합니다.
                    - 기존 번호 무효화와 자동 재발급 진행 상태 선점은 원자적으로 처리합니다.
                    - 다른 인증번호 발급 요청이 진행 중이면 중복 발급하지 않으며 재발송 제한 오류를 반환합니다.
                    - 검증 중 인증번호가 교체되면 인증번호 만료 오류를 반환합니다.
                    - 자동 재발급 성공 시 failureCount와 maxFailureCount가 모두 3인 인증번호 오류를 반환하므로 새 번호를 입력해야 합니다.
                    - 자동 재발급에는 1분 대기시간을 적용하지 않지만 발송 횟수 제한은 적용합니다.
                    - 자동 재발급 실패 또는 발송 제한 발생 시 기존 번호는 복구하지 않습니다.

                    ### 비밀번호 재설정 및 탈퇴
                    - 인증번호 발급 당시 회원과 현재 재설정 대상 회원이 일치해야 합니다.
                    - 재설정 대상 회원이 없거나 일치하지 않으면 인증번호 만료 오류를 반환합니다.
                    - 탈퇴 전 인증번호는 동일 이메일로 재가입한 회원에게 사용할 수 없습니다.
                    - 탈퇴 시 기존 회원가입 및 재설정 인증정보는 무효화됩니다.
                    """,
      requestBody =
          @RequestBody(
              required = true,
              description = "이메일, 인증번호 및 인증 목적을 전달합니다.",
              content =
                  @Content(
                      mediaType = MediaType.APPLICATION_JSON_VALUE,
                      schema = @Schema(implementation = EmailVerificationConfirmRequest.class),
                      examples = {
                        @ExampleObject(
                            name = "회원가입 이메일 인증",
                            value =
                                """
                                                    {
                                                      "email": "user@example.com",
                                                      "verificationCode": "012345",
                                                      "purpose": "SIGNUP"
                                                    }
                                                    """),
                        @ExampleObject(
                            name = "비밀번호 재설정 이메일 인증",
                            value =
                                """
                                                    {
                                                      "email": "user@example.com",
                                                      "verificationCode": "012345",
                                                      "purpose": "PASSWORD_RESET"
                                                    }
                                                    """)
                      })))
  @ApiResponses({
    @ApiResponse(
        responseCode = "200",
        description = "이메일 인증 성공",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                examples = {
                  @ExampleObject(
                      name = "회원가입 이메일 인증 성공",
                      value =
                          """
                                                                            {
                                                                              "success": true,
                                                                              "data": {
                                                                                "verificationToken": "example-verification-token",
                                                                                "expiresIn": 1800
                                                                              }
                                                                            }
                                                                            """),
                  @ExampleObject(
                      name = "비밀번호 재설정 이메일 인증 성공",
                      value =
                          """
                                                                            {
                                                                              "success": true,
                                                                              "data": {
                                                                                "resetToken": "example-reset-token",
                                                                                "expiresIn": 1800
                                                                              }
                                                                            }
                                                                            """)
                })),
    @ApiResponse(
        responseCode = "400",
        description = "요청값 오류, 인증번호 오류·만료 또는 재발급 제한",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples = {
                  @ExampleObject(
                      name = "요청 본문 누락 또는 JSON 형식 오류",
                      value =
                          "{\"success\":false,\"code\":\"INVALID_REQUEST\",\"message\":\"요청값이 올바르지 않습니다.\"}"),
                  @ExampleObject(
                      name = "지원하지 않는 인증 목적",
                      value =
                          "{\"success\":false,\"code\":\"INVALID_REQUEST\",\"message\":\"요청값이 올바르지 않습니다.\"}"),
                  @ExampleObject(
                      name = "이메일 누락",
                      value =
                          "{\"success\":false,\"code\":\"INVALID_REQUEST\",\"message\":\"이메일은 필수입니다.\"}"),
                  @ExampleObject(
                      name = "이메일 100자 초과",
                      value =
                          "{\"success\":false,\"code\":\"INVALID_REQUEST\",\"message\":\"이메일은 100자 이하로 입력해 주세요.\"}"),
                  @ExampleObject(
                      name = "인증번호 누락",
                      value =
                          "{\"success\":false,\"code\":\"INVALID_REQUEST\",\"message\":\"인증번호는 필수입니다.\"}"),
                  @ExampleObject(
                      name = "인증번호 형식 오류",
                      value =
                          "{\"success\":false,\"code\":\"INVALID_REQUEST\",\"message\":\"인증번호는 숫자 6자리로 입력해 주세요.\"}"),
                  @ExampleObject(
                      name = "인증 목적 누락",
                      value =
                          "{\"success\":false,\"code\":\"INVALID_REQUEST\",\"message\":\"인증 목적은 필수입니다.\"}"),
                  @ExampleObject(
                      name = "인증번호 오류",
                      value =
                          "{\"success\":false,\"code\":\"EMAIL_VERIFICATION_CODE_INVALID\",\"message\":\"인증번호가 올바르지 않습니다.\",\"failureCount\":1,\"maxFailureCount\":3}"),
                  @ExampleObject(
                      name = "3회 실패 및 재발급",
                      value =
                          "{\"success\":false,\"code\":\"EMAIL_VERIFICATION_CODE_INVALID\",\"message\":\"인증번호가 올바르지 않습니다.\",\"failureCount\":3,\"maxFailureCount\":3}"),
                  @ExampleObject(
                      name = "다른 인증번호 발급 요청 진행 중",
                      value =
                          "{\"success\":false,\"code\":\"EMAIL_VERIFICATION_CODE_EXPIRED\",\"message\":\"인증번호가 만료되었거나 존재하지 않습니다.\"}"),
                  @ExampleObject(
                      name = "인증번호 재발급 제한",
                      value =
                          "{\"success\":false,\"code\":\"EMAIL_VERIFICATION_SEND_LIMIT_EXCEEDED\",\"message\":\"이메일 인증 요청 횟수를 초과했습니다. 30분 후 다시 시도해 주세요.\"}"),
                  @ExampleObject(
                      name = "인증번호 자동 재발급 중 중복 요청",
                      value =
                          "{\"success\":false,\"code\":\"EMAIL_VERIFICATION_RESEND_TOO_SOON\",\"message\":\"인증번호는 1분 후 다시 요청할 수 있습니다.\"}")
                })),
    @ApiResponse(
        responseCode = "500",
        description = "인증번호 자동 재발급 중 이메일 발송 또는 인증번호 활성화 실패",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples = {
                  @ExampleObject(
                      name = "인증 이메일 발송 실패",
                      value =
                          "{\"success\":false,\"code\":\"EMAIL_DELIVERY_FAILED\",\"message\":\"인증 이메일 발송에 실패했습니다.\"}"),
                  @ExampleObject(
                      name = "인증번호 활성화 실패",
                      value =
                          "{\"success\":false,\"code\":\"EMAIL_VERIFICATION_ACTIVATION_FAILED\",\"message\":\"인증번호 발송 후 인증 상태 저장에 실패했습니다. 잠시 후 다시 시도해 주세요.\"}")
                }))
  })
  ResponseEntity<CommonResponse<EmailVerificationConfirmResponse>> confirmEmailVerification(
      EmailVerificationConfirmRequest request);

  /**
   * 이메일 인증 완료 토큰으로 비밀번호를 재설정합니다.
   *
   * @param request 비밀번호 재설정 요청
   * @return 응답 본문 없음
   */
  @Operation(
      summary = "비밀번호 재설정",
      description =
          """
                    이메일 인증을 완료한 LOCAL 회원의 비밀번호를 재설정합니다.

                    ### 인증 및 권한
                    - 로그인하지 않은 상태에서 호출할 수 있습니다.
                    - PASSWORD_RESET 목적으로 발급한 resetToken이 필요합니다.
                    - resetToken은 인증을 완료한 회원에게 연결되며 30분 동안 유효하고 한 번만 사용할 수 있습니다.
                    - 동일 회원에게 새 resetToken이 발급되면 이전 토큰은 무효화됩니다.
                    - 회원가입용 verificationToken은 사용할 수 없습니다.
                    - 탈퇴하거나 비활성화된 회원은 비밀번호를 재설정할 수 없습니다.
                    - 동일 이메일로 재가입하더라도 이전 회원의 resetToken은 사용할 수 없습니다.

                    ### 비밀번호 규칙
                    - 10자 이상 72자 이하로 입력합니다.
                    - UTF-8 기준 최대 72바이트까지 입력할 수 있습니다.
                    - 영문, 숫자, 특수문자를 각각 1개 이상 포함해야 합니다.
                    - 금칙 비밀번호 및 기존 비밀번호와 동일한 값은 사용할 수 없습니다.

                    ### 재설정 완료
                    - 로그인 실패 횟수를 초기화하고 로그인 잠금을 해제합니다.
                    - 기존 로그인 세션은 유지합니다.
                    - 자동 로그인하거나 새로운 로그인 토큰을 발급하지 않습니다.
                    - 성공 시 HTTP 204를 반환하며 응답 본문은 없습니다.

                    ### 주의사항
                    - resetToken이 만료되거나 유효하지 않으면 이메일 인증을 다시 진행해야 합니다.
                    - 서버 오류로 재설정에 실패하고 토큰이 이미 소비된 경우에도 이메일 인증을 다시 진행해야 합니다.
                    """,
      requestBody =
          @RequestBody(
              required = true,
              description = "이메일 인증 후 받은 resetToken과 새 비밀번호를 전달합니다. 이메일이나 회원 식별자는 전달하지 않습니다.",
              content =
                  @Content(
                      mediaType = MediaType.APPLICATION_JSON_VALUE,
                      schema = @Schema(implementation = PasswordResetRequest.class),
                      examples = {
                        @ExampleObject(
                            name = "비밀번호 재설정 요청",
                            value =
                                """
                                                    {
                                                      "resetToken": "example-reset-token",
                                                      "newPassword": "NewPassword123!"
                                                    }
                                                    """)
                      })))
  @ApiResponses({
    @ApiResponse(responseCode = "204", description = "비밀번호 재설정 성공 (응답 본문 없음)", content = @Content),
    @ApiResponse(
        responseCode = "400",
        description = "요청값, 비밀번호 정책 또는 재설정 토큰 오류",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples = {
                  @ExampleObject(
                      name = "요청 본문 누락 또는 JSON 형식 오류",
                      value =
                          "{\"success\":false,\"code\":\"INVALID_REQUEST\",\"message\":\"요청값이 올바르지 않습니다.\"}"),
                  @ExampleObject(
                      name = "재설정 토큰 누락",
                      value =
                          "{\"success\":false,\"code\":\"INVALID_REQUEST\",\"message\":\"비밀번호 재설정 토큰은 필수입니다.\"}"),
                  @ExampleObject(
                      name = "새 비밀번호 누락",
                      value =
                          "{\"success\":false,\"code\":\"INVALID_REQUEST\",\"message\":\"새 비밀번호는 필수입니다.\"}"),
                  @ExampleObject(
                      name = "비밀번호 길이 오류",
                      value =
                          "{\"success\":false,\"code\":\"INVALID_REQUEST\",\"message\":\"비밀번호는 10자 이상 72자 이하로 입력해 주세요.\"}"),
                  @ExampleObject(
                      name = "비밀번호 UTF-8 바이트 초과",
                      value =
                          "{\"success\":false,\"code\":\"INVALID_REQUEST\",\"message\":\"비밀번호는 UTF-8 기준 72바이트 이하로 입력해 주세요.\"}"),
                  @ExampleObject(
                      name = "비밀번호 문자 조합 오류",
                      value =
                          "{\"success\":false,\"code\":\"INVALID_REQUEST\",\"message\":\"비밀번호는 영문, 숫자, 특수문자를 각각 1개 이상 포함해야 합니다.\"}"),
                  @ExampleObject(
                      name = "재설정 토큰 만료 또는 무효",
                      value =
                          "{\"success\":false,\"code\":\"EMAIL_VERIFICATION_TOKEN_INVALID\",\"message\":\"이메일 인증 정보가 유효하지 않습니다.\"}"),
                  @ExampleObject(
                      name = "기존 비밀번호와 동일",
                      value =
                          "{\"success\":false,\"code\":\"INVALID_REQUEST\",\"message\":\"기존 비밀번호와 다른 비밀번호를 입력해 주세요.\"}"),
                  @ExampleObject(
                      name = "비밀번호 금칙어",
                      value =
                          "{\"success\":false,\"code\":\"INVALID_REQUEST\",\"message\":\"쉽게 추측되거나 유출된 비밀번호입니다. 다른 비밀번호를 입력해 주세요.\"}")
                })),
    @ApiResponse(responseCode = "500", description = "비밀번호 재설정 처리 중 서버 오류 발생")
  })
  ResponseEntity<Void> resetPassword(PasswordResetRequest request);

  /**
   * Refresh Token을 검증하고 새로운 인증 토큰을 발급합니다.
   *
   * <p>유효한 Refresh Token으로 요청하면 새로운 Access Token과 Refresh Token을 발급합니다. 기존 Refresh Token은 즉시 무효화되며,
   * 로그인 세션 ID는 유지됩니다.
   *
   * <p>클라이언트는 갱신 응답으로 받은 새 Refresh Token을 저장하고 이후 토큰 갱신 요청에 사용해야 합니다.
   *
   * @param request 기존 Refresh Token이 포함된 토큰 갱신 요청
   * @return 새 Access Token, 새 Refresh Token 및 Access Token 유효 시간
   */
  @Operation(
      summary = "토큰 갱신",
      description =
          "유효한 Refresh Token을 확인하고 새 Access Token과 Refresh Token을 발급합니다. "
              + "기존 Refresh Token은 즉시 무효화되며, 로그인 세션은 유지됩니다. "
              + "이후 갱신 요청에는 새로 발급된 Refresh Token을 사용해야 합니다.")
  @ApiResponses({
    @ApiResponse(
        responseCode = "200",
        description = "토큰 갱신 및 Refresh Token 회전 성공",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                examples =
                    @ExampleObject(
                        value =
                            "{\"success\":true,\"data\":{\"accessToken\":\"eyJ...\",\"refreshToken\":\"new-refresh-token\",\"expiresIn\":3600}}"))),
    @ApiResponse(
        responseCode = "400",
        description = "Refresh Token 누락",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            "{\"success\":false,\"code\":\"INVALID_REQUEST\",\"message\":\"Refresh Token은 필수입니다.\"}"))),
    @ApiResponse(
        responseCode = "401",
        description = "Refresh Token이 유효하지 않거나 이미 사용된 경우",
        content =
            @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ErrorResponse.class),
                examples =
                    @ExampleObject(
                        value =
                            "{\"success\":false,\"code\":\"REFRESH_TOKEN_INVALID\",\"message\":\"Refresh Token이 유효하지 않습니다.\"}")))
  })
  ResponseEntity<CommonResponse<TokenRefreshResponse>> refresh(TokenRefreshRequest request);
}
