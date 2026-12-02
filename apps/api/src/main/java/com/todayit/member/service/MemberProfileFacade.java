package com.todayit.member.service;

import com.todayit.common.auth.token.RefreshTokenService;
import com.todayit.common.exception.BusinessException;
import com.todayit.common.exception.InvalidRequestException;
import com.todayit.common.file.entity.FileRelatedType;
import com.todayit.common.file.service.FileManagementService;
import com.todayit.common.file.service.model.FileResult;
import com.todayit.course.service.CourseCommandService;
import com.todayit.member.entity.Member;
import com.todayit.member.entity.MemberProvider;
import com.todayit.member.exception.MemberErrorCode;
import com.todayit.member.service.command.LoginCommand;
import com.todayit.member.service.model.MemberLoginResult;
import com.todayit.member.service.model.MemberProfileResult;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.ReentrantLock;
import java.util.stream.IntStream;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/** 회원 프로필 변경과 회원 탈퇴 후처리를 연결하는 Facade입니다. */
@Service
public class MemberProfileFacade {
  private static final int PROFILE_IMAGE_LOCK_COUNT = 64;

  private final ReentrantLock[] profileImageLocks =
      IntStream.range(0, PROFILE_IMAGE_LOCK_COUNT)
          .mapToObj(index -> new ReentrantLock())
          .toArray(ReentrantLock[]::new);

  private final MemberProfileService memberProfileService;
  private final FileManagementService fileManagementService;
  private final RefreshTokenService refreshTokenService;
  private final MemberLoginService memberLoginService;
  private final CourseCommandService courseCommandService;

  /**
   * 회원 프로필 관리와 탈퇴 처리에 필요한 서비스를 주입받습니다.
   *
   * @param memberProfileService 회원 프로필 변경 및 탈퇴 처리 서비스
   * @param fileManagementService 공용 파일 관리 서비스
   * @param refreshTokenService 로그인 세션 관리 서비스
   * @param memberLoginService LOCAL 회원 인증 서비스
   * @param courseCommandService 코스 변경 및 삭제 서비스
   */
  public MemberProfileFacade(
      MemberProfileService memberProfileService,
      FileManagementService fileManagementService,
      RefreshTokenService refreshTokenService,
      MemberLoginService memberLoginService,
      CourseCommandService courseCommandService) {

    this.memberProfileService = memberProfileService;
    this.fileManagementService = fileManagementService;
    this.refreshTokenService = refreshTokenService;
    this.memberLoginService = memberLoginService;
    this.courseCommandService = courseCommandService;
  }

  /**
   * 회원의 프로필 이미지를 등록하거나 교체합니다.
   *
   * <p>파일 메타데이터 등록과 회원 프로필 이미지 변경을 동일한 DB 트랜잭션에서 처리합니다. 외부 파일 업로드는 DB 트랜잭션 밖에서 수행합니다.
   *
   * @param memberId 인증된 회원 식별자
   * @param file 업로드할 프로필 이미지
   * @return 변경된 회원 프로필 정보
   * @throws InvalidRequestException 업로드할 파일이 없는 경우
   */
  public MemberProfileResult uploadProfileImage(String memberId, MultipartFile file) {
    ReentrantLock lock = getProfileImageLock(memberId);
    lock.lock();

    try {
      if (file == null) {
        throw new InvalidRequestException("프로필 이미지는 필수입니다.");
      }

      memberProfileService.validateActiveMember(memberId);

      memberProfileService.validateProfileImageConsent(memberId);

      AtomicReference<MemberProfileResult> profileResult = new AtomicReference<>();

      fileManagementService.uploadWithReferenceUpdate(
          FileRelatedType.MEMBER_PROFILE,
          memberId,
          List.of(file),
          urls ->
              profileResult.set(memberProfileService.changeProfileImage(memberId, urls.get(0))));
      return profileResult.get();

    } finally {
      lock.unlock();
    }
  }

  /**
   * 회원의 프로필 이미지를 삭제하고 기본 이미지로 복원합니다.
   *
   * @param memberId 회원 식별자
   * @return 초기화된 프로필 이미지 정보
   */
  public MemberProfileResult deleteProfileImage(String memberId) {
    ReentrantLock lock = getProfileImageLock(memberId);
    lock.lock();

    try {
      memberProfileService.validateActiveMember(memberId);

      List<Long> fileIds =
          fileManagementService.findAll(FileRelatedType.MEMBER_PROFILE, memberId).stream()
              .map(FileResult::fileId)
              .toList();

      MemberProfileResult result = memberProfileService.resetProfileImage(memberId);

      if (!fileIds.isEmpty()) {
        fileManagementService.delete(FileRelatedType.MEMBER_PROFILE, memberId, fileIds);
      }

      return result;

    } finally {
      lock.unlock();
    }
  }

  /**
   * LOCAL 회원의 현재 비밀번호를 확인하고 탈퇴 처리합니다.
   *
   * <p>회원 행을 잠근 상태에서 기존 로그인 인증을 수행하고 탈퇴까지 완료합니다. 인증 이후 비밀번호가 변경되거나 다른 계정이 동일 이메일을 사용하는 상황을 방지합니다.
   *
   * @param memberId 탈퇴할 회원 식별자
   * @param password 현재 비밀번호
   * @throws InvalidRequestException 현재 비밀번호가 누락된 경우
   * @throws BusinessException 회원 조회 또는 본인 확인에 실패한 경우
   */
  @Transactional
  public void withdrawLocal(String memberId, String password) {
    if (password == null) {
      throw new InvalidRequestException("LOCAL 회원은 현재 비밀번호를 입력해 주세요.");
    }

    Member member = memberProfileService.findActiveMemberForUpdate(memberId);

    if (member.getProvider() != MemberProvider.LOCAL) {
      throw new BusinessException(MemberErrorCode.MEMBER_NOT_FOUND);
    }

    // 기존 비밀번호 검증과 로그인 실패 횟수 관리 로직을 재사용합니다.
    MemberLoginResult authenticated =
        memberLoginService.login(new LoginCommand(member.getEmail(), password));

    if (!memberId.equals(authenticated.memberId())) {
      throw new BusinessException(MemberErrorCode.WITHDRAWAL_ACCOUNT_MISMATCH);
    }

    withdrawMember(memberId);
  }

  /**
   * 회원 개인정보와 이용 권한을 제거하고 개인 코스 및 로그인 세션을 정리합니다.
   *
   * <p>외부 OAuth 인증 및 연결 해제가 완료된 소셜 회원의 탈퇴 처리에 사용합니다.
   *
   * <p>공개 확정 코스와 유지 코스의 유효 반응은 보존합니다. DB 변경 또는 Redis 처리에 실패하면 DB 트랜잭션은 롤백됩니다. 이미 삭제된 Redis 데이터는
   * 복구되지 않습니다.
   *
   * @param memberId 탈퇴할 회원 식별자
   * @throws BusinessException 회원이 존재하지 않거나 비활성 상태인 경우
   */
  @Transactional
  public void withdraw(String memberId) {
    withdrawMember(memberId);
  }

  /**
   * 가입 방식에 관계없이 공통 회원 탈퇴 처리를 수행합니다.
   *
   * @param memberId 탈퇴할 회원 식별자
   */
  private void withdrawMember(String memberId) {
    memberProfileService.withdraw(memberId);

    // 공개 확정 코스를 제외한 회원 개인 코스를 정리합니다.
    courseCommandService.deleteCoursesForWithdrawal(memberId);

    // 탈퇴 회원의 모든 로그인 세션을 종료합니다.
    refreshTokenService.deleteAll(memberId);
  }

  private ReentrantLock getProfileImageLock(String memberId) {
    int index = Math.floorMod(memberId.hashCode(), PROFILE_IMAGE_LOCK_COUNT);
    return profileImageLocks[index];
  }
}
