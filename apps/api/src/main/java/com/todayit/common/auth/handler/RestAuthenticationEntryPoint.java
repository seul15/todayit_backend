package com.todayit.common.auth.handler;

import com.todayit.common.exception.CommonErrorCode;
import com.todayit.common.response.ErrorResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** 인증되지 않은 사용자의 인증 필요 오류를 공통 JSON 응답으로 반환합니다. */
@Component
public class RestAuthenticationEntryPoint implements AuthenticationEntryPoint {

  private static final Logger LOG = LoggerFactory.getLogger(RestAuthenticationEntryPoint.class);

  private final JsonMapper jsonMapper;

  /**
   * 공통 오류 응답을 JSON으로 변환할 객체를 주입받습니다.
   *
   * @param jsonMapper JSON 변환 객체
   */
  public RestAuthenticationEntryPoint(JsonMapper jsonMapper) {
    this.jsonMapper = jsonMapper;
  }

  @Override
  public void commence(
      HttpServletRequest request,
      HttpServletResponse response,
      AuthenticationException authenticationException)
      throws IOException {
    CommonErrorCode errorCode = CommonErrorCode.AUTHENTICATION_REQUIRED;
    LOG.debug("인증 필요: status=401, code={}", errorCode.code());
    response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
    response.setContentType(MediaType.APPLICATION_JSON_VALUE);
    response.setCharacterEncoding(StandardCharsets.UTF_8.name());

    ErrorResponse errorResponse = ErrorResponse.of(errorCode, errorCode.message(), Map.of());

    jsonMapper.writeValue(response.getOutputStream(), errorResponse);
  }
}
