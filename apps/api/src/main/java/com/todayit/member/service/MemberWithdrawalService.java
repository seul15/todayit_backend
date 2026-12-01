package com.todayit.member.service;

import com.todayit.common.exception.BusinessException;
import com.todayit.common.exception.InvalidRequestException;
import com.todayit.member.client.external.GoogleIdentity;
import com.todayit.member.client.external.GoogleOAuthClient;
import com.todayit.member.client.external.GoogleOAuthException;
import com.todayit.member.client.external.KakaoIdentity;
import com.todayit.member.client.external.KakaoOAuthClient;
import com.todayit.member.client.external.KakaoOAuthException;
import com.todayit.member.entity.Member;
import com.todayit.member.entity.MemberProvider;
import com.todayit.member.exception.MemberErrorCode;
import com.todayit.member.repository.MemberRepository;
import com.todayit.member.service.command.LoginCommand;
import com.todayit.member.service.command.MemberWithdrawalCommand;
import com.todayit.member.service.model.MemberLoginResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/** 회원 탈퇴 시 가입 방식에 따른 본인 확인과 소셜 연결 해제를 조정합니다. */
@Service
public class MemberWithdrawalService {
  private static final Logger LOG = LoggerFactory.getLogger(MemberWithdrawalService.class);

  private final MemberRepository memberRepository;
  private final MemberLoginService memberLoginService;
  private final GoogleOAuthClient googleOAuthClient;
  private final KakaoOAuthClient kakaoOAuthClient;
  private final MemberProfileFacade memberProfileFacade;

  /**
   * 회원 탈퇴 처리에 필요한 기존 서비스와 OAuth 클라이언트를 주입받습니다.
   *
   * @param memberRepository 회원 조회 Repository
   * @param memberLoginService LOCAL 회원 비밀번호 인증 서비스
   * @param googleOAuthClient Google OAuth 인증 및 권한 철회 클라이언트
   * @param kakaoOAuthClient Kakao OAuth 인증 및 연결 해제 클라이언트
   * @param memberProfileFacade 회원 비활성화 및 로그인 세션 삭제 Facade
   */
  public MemberWithdrawalService(
      MemberRepository memberRepository,
      MemberLoginService memberLoginService,
      GoogleOAuthClient googleOAuthClient,
      KakaoOAuthClient kakaoOAuthClient,
      MemberProfileFacade memberProfileFacade) {
    this.memberRepository = memberRepository;
    this.memberLoginService = memberLoginService;
    this.googleOAuthClient = googleOAuthClient;
    this.kakaoOAuthClient = kakaoOAuthClient;
    this.memberProfileFacade = memberProfileFacade;
  }

  /**
   * 회원의 가입 방식에 맞게 본인을 확인한 후 탈퇴 처리합니다.
   *
   * <p>LOCAL 회원은 기존 로그인 인증 정책을 재사용합니다. GOOGLE·KAKAO 회원은 OAuth 인증 결과의 고유 ID와 현재 회원의 고유 ID를 비교합니다.
   *
   * <p>소셜 연결 해제는 DB 트랜잭션 밖에서 수행하며, 연결 해제에 성공한 경우에만 기존 회원 탈퇴 Facade를 호출합니다.
   *
   * @param memberId Today-it Access Token으로 인증된 회원 식별자
   * @param command 가입 방식에 따른 탈퇴 인증 정보
   * @throws InvalidRequestException 가입 방식에 맞는 인증 정보가 없는 경우
   * @throws BusinessException 회원 조회, 인증 또는 소셜 연결 해제에 실패한 경우
   */
  public void withdraw(String memberId, MemberWithdrawalCommand command) {
    Member member =
        memberRepository
            .findById(memberId)
            .filter(Member::isActive)
            .orElseThrow(() -> new BusinessException(MemberErrorCode.MEMBER_NOT_FOUND));

    // 요청값이 아닌 DB의 가입 방식을 기준으로 본인 확인 방법을 결정합니다.
    if (member.getProvider() == MemberProvider.LOCAL) {
      verifyLocal(member, command);

    } else if (member.getProvider() == MemberProvider.KAKAO) {
      verifyAndUnlinkKakao(member, command);

    } else if (member.getProvider() == MemberProvider.GOOGLE) {
      verifyAndRevokeGoogle(member, command);

    } else {
      throw new BusinessException(MemberErrorCode.MEMBER_NOT_FOUND);
    }

    // 본인 확인 및 소셜 연결 해제 이후 기존 탈퇴 처리 재사용
    try {
      memberProfileFacade.withdraw(memberId);

    } catch (RuntimeException exception) {
      // 외부 소셜 연결 해제는 DB 트랜잭션 롤백으로 복구할 수 없습니다.
      if (member.getProvider() != MemberProvider.LOCAL) {
        LOG.error(
            "소셜 연결 해제 후 자체 회원 탈퇴 실패. memberId={}, provider={}",
            memberId,
            member.getProvider(),
            exception);
      }

      throw exception;
    }
  }

  /**
   * 기존 LOCAL 로그인 검증을 이용해 현재 비밀번호와 회원 식별자를 확인합니다.
   *
   * <p>기존 로그인 실패 횟수, 잠금 및 비밀번호 검증 정책을 그대로 사용합니다. 새로운 로그인 토큰은 발급하지 않습니다.
   *
   * @param member 현재 로그인한 LOCAL 회원
   * @param command 탈퇴 인증 정보
   */
  private void verifyLocal(Member member, MemberWithdrawalCommand command) {
    if (command.password() == null) {
      throw new InvalidRequestException("LOCAL 회원은 현재 비밀번호를 입력해 주세요.");
    }

    MemberLoginResult authenticated =
        memberLoginService.login(new LoginCommand(member.getEmail(), command.password()));

    if (!member.getId().equals(authenticated.memberId())) {
      throw new BusinessException(MemberErrorCode.WITHDRAWAL_ACCOUNT_MISMATCH);
    }
  }

  /**
   * Kakao 계정 고유 ID를 확인한 뒤 소셜 연결을 해제합니다.
   *
   * @param member 현재 로그인한 KAKAO 회원
   * @param command Kakao 인가 코드 및 Redirect URI
   */
  private void verifyAndUnlinkKakao(Member member, MemberWithdrawalCommand command) {
    validateSocialRequest(command);

    String accessToken;
    KakaoIdentity identity;

    try {
      // 기존 카카오 로그인과 동일한 인증 단계만 재사용합니다.
      accessToken =
          kakaoOAuthClient.exchangeCode(command.authorizationCode(), command.redirectUri());

      identity = kakaoOAuthClient.getUserInfo(accessToken);
    } catch (KakaoOAuthException exception) {
      throw convertKakaoAuthenticationError(exception);
    }

    // 다른 카카오 계정이면 연결 해제 API를 호출하지 않습니다.
    if (member.getProviderUserId() == null
        || identity == null
        || !member.getProviderUserId().equals(identity.providerUserId())) {
      throw new BusinessException(MemberErrorCode.WITHDRAWAL_ACCOUNT_MISMATCH);
    }

    try {
      // 새로 발급받은 Access Token으로 해당 카카오 연결을 끊습니다.
      String unlinkedUserId = kakaoOAuthClient.unlink(accessToken);

      if (!member.getProviderUserId().equals(unlinkedUserId)) {
        throw new BusinessException(MemberErrorCode.KAKAO_UNLINK_FAILED);
      }
    } catch (KakaoOAuthException exception) {
      // 타임아웃 등에서는 카카오 측 연결 해제 여부가 불확실할 수 있습니다.
      // Access Token 등 인증 정보는 로그에 기록하지 않습니다.
      LOG.error(
          "카카오 연결 해제 결과 확인 필요. memberId={}, reason={}",
          member.getId(),
          exception.getReason(),
          exception);

      throw new BusinessException(MemberErrorCode.KAKAO_UNLINK_FAILED);
    }
  }

  /**
   * Google ID Token으로 계정 고유 ID를 확인한 뒤 OAuth 권한을 철회합니다.
   *
   * @param member 현재 로그인한 GOOGLE 회원
   * @param command Google 인가 코드 및 Redirect URI
   */
  private void verifyAndRevokeGoogle(Member member, MemberWithdrawalCommand command) {
    validateSocialRequest(command);

    GoogleOAuthClient.AuthenticatedGoogleUser authenticated;

    try {
      // 기존 ID Token 서명·발급자·대상 클라이언트 검증을 재사용합니다.
      // 탈퇴에서는 권한 철회에 필요한 Google Access Token도 반환받습니다.
      authenticated =
          googleOAuthClient.authenticateForWithdrawal(
              command.authorizationCode(), command.redirectUri());
    } catch (GoogleOAuthException exception) {
      throw convertGoogleAuthenticationError(exception);
    }

    GoogleIdentity identity = authenticated == null ? null : authenticated.identity();

    // 이메일이 아닌 Google sub를 기준으로 현재 회원과 비교합니다.
    if (member.getProviderUserId() == null
        || identity == null
        || !member.getProviderUserId().equals(identity.providerUserId())) {
      throw new BusinessException(MemberErrorCode.WITHDRAWAL_ACCOUNT_MISMATCH);
    }

    try {
      googleOAuthClient.revoke(authenticated.accessToken());
    } catch (GoogleOAuthException exception) {
      // 응답을 받지 못한 경우 Google 측 권한 철회 여부를 확인해야 합니다.
      // Google Access Token은 로그에 기록하지 않습니다.
      LOG.error(
          "구글 권한 철회 결과 확인 필요. memberId={}, reason={}",
          member.getId(),
          exception.getReason(),
          exception);

      throw new BusinessException(MemberErrorCode.GOOGLE_REVOKE_FAILED);
    }
  }

  /**
   * 소셜 회원의 탈퇴 요청에 필요한 입력값을 확인합니다.
   *
   * @param command 탈퇴 인증 정보
   * @throws InvalidRequestException 소셜 인증 정보가 없는 경우
   */
  private void validateSocialRequest(MemberWithdrawalCommand command) {
    if (command.authorizationCode() == null || command.redirectUri() == null) {
      throw new InvalidRequestException("소셜 회원은 인가 코드와 Redirect URI를 전달해 주세요.");
    }
  }

  /**
   * 기존 카카오 로그인과 동일한 오류 코드로 인증 실패를 변환합니다.
   *
   * @param exception 카카오 OAuth 인증 예외
   * @return Today-it 비즈니스 예외
   */
  private BusinessException convertKakaoAuthenticationError(KakaoOAuthException exception) {
    return new BusinessException(
        exception.getReason() == KakaoOAuthException.Reason.PROVIDER_UNAVAILABLE
                || exception.getReason() == KakaoOAuthException.Reason.PROVIDER_REQUEST_REJECTED
            ? MemberErrorCode.KAKAO_AUTH_SERVER_ERROR
            : MemberErrorCode.KAKAO_AUTHENTICATION_FAILED);
  }

  /**
   * 기존 구글 로그인과 동일한 오류 코드로 인증 실패를 변환합니다.
   *
   * @param exception 구글 OAuth 인증 예외
   * @return Today-it 비즈니스 예외
   */
  private BusinessException convertGoogleAuthenticationError(GoogleOAuthException exception) {
    return new BusinessException(
        exception.getReason() == GoogleOAuthException.Reason.PROVIDER_UNAVAILABLE
            ? MemberErrorCode.GOOGLE_AUTH_SERVER_ERROR
            : MemberErrorCode.GOOGLE_AUTHENTICATION_FAILED);
  }
}
