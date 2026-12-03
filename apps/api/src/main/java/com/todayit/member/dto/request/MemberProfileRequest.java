package com.todayit.member.dto.request;

import com.todayit.member.entity.PreferredRegionCode;
import com.todayit.member.service.command.MemberProfileCommand;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/**
 * 회원 프로필 수정 요청입니다.
 *
 * @param nickname 변경할 닉네임
 * @param preferredRegions 변경할 선호 지역
 * @param preferredThemes 변경할 선호 테마 이름 목록
 */
@Schema(description = "회원 프로필 수정 요청")
public record MemberProfileRequest(
    @Schema(
            description =
                """
                변경할 닉네임입니다.

                - 2~8자의 한글, 영문, 숫자만 허용됩니다.
                - 생략하거나 `null`이면 기존 닉네임을 유지합니다.
                - 실제 닉네임 변경 시 마지막 변경일로부터 90일 제한이 적용됩니다.
                """,
            example = "새닉네임")
        String nickname,
    @Schema(
            description =
                """
                선호 지역 목록입니다.

                - 지정된 30개 지역 중 최대 1개만 선택할 수 있습니다.
                - 각 지역은 `sidoCode`(시도 2자리), `sigunguCode`(시군구 3자리) 문자열로 구성합니다.
                - 생략하거나 `null`이면 기존 선택을 유지합니다.
                - 빈 배열(`[]`)을 전달하면 선호 지역 선택을 해제합니다.
                """,
            example = "[{\"sidoCode\":\"11\",\"sigunguCode\":\"440\"}]")
        List<PreferredRegionCode> preferredRegions,
    @Schema(
            description =
                """
                    선호 테마 이름 목록입니다.

                    - 코스 콘셉트와 동일한 테마 이름을 사용합니다.
                    - 최대 2개까지 선택할 수 있으며 중복 선택은 허용하지 않습니다.
                    - 생략하거나 `null`이면 기존 선택을 유지합니다.
                    - 빈 배열(`[]`)을 전달하면 모든 선호 테마 선택을 해제합니다.
                    - 사용 가능 테마: `조용함`, `로맨틱`, `아늑함`, `감성적`,
                      `활기참`, `이색적`, `여유로움`, `고급스러움`, `레트로`, `자연친화적`
                    """,
            example = "[\"조용함\",\"로맨틱\"]")
        List<String> preferredThemes) {
  /**
   * 요청을 서비스 Command로 변환합니다.
   *
   * @return 회원 프로필 수정 Command
   */
  public MemberProfileCommand toCommand() {
    return new MemberProfileCommand(nickname, preferredRegions, preferredThemes);
  }
}
