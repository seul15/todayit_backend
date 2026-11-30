package com.todayit.member.service;

import com.todayit.common.auth.token.RefreshTokenService;
import com.todayit.common.exception.BusinessException;
import com.todayit.common.exception.InvalidRequestException;
import com.todayit.common.file.entity.FileRelatedType;
import com.todayit.common.file.service.FileManagementService;
import com.todayit.common.file.service.model.FileResult;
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

  /**
   * 회원 프로필 관리와 탈퇴 처리에 필요한 서비스를 주입받습니다.
   *
   * @param memberProfileService 회원 프로필 변경 및 탈퇴 처리 서비스
   * @param fileManagementService 공용 파일 관리 서비스
   * @param refreshTokenService 로그인 세션 관리 서비스
   */
  public MemberProfileFacade(
      MemberProfileService memberProfileService,
      FileManagementService fileManagementService,
      RefreshTokenService refreshTokenService) {
    this.memberProfileService = memberProfileService;
    this.fileManagementService = fileManagementService;
    this.refreshTokenService = refreshTokenService;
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
   * 회원을 비활성화하고 해당 회원의 모든 로그인 세션을 종료합니다.
   *
   * <p>회원 데이터를 물리적으로 삭제하지 않고 is_active를 false로 변경합니다. 이후 Redis의 모든 로그인 세션과 Refresh Token을 삭제합니다.
   *
   * <p>Redis 삭제에서 예외가 발생하면 DB 트랜잭션은 롤백됩니다. DB와 Redis는 별도 저장소이므로 두 작업의 완전한 원자성은 보장하지 않습니다.
   *
   * @param memberId 탈퇴할 회원 식별자
   * @throws BusinessException 회원이 존재하지 않거나 이미 탈퇴한 경우
   */
  @Transactional
  public void withdraw(String memberId) {
    memberProfileService.withdraw(memberId);
    refreshTokenService.deleteAll(memberId);
  }

  private ReentrantLock getProfileImageLock(String memberId) {
    int index = Math.floorMod(memberId.hashCode(), PROFILE_IMAGE_LOCK_COUNT);
    return profileImageLocks[index];
  }
}
