package com.morak.feature.challenge.application.dto.query;

/**
 * 내 챌린지 목록의 구분.
 *
 * <p>TODO(D-23): 상태 분류는 PM·프론트 확정 전 제안값이다.
 */
public enum MyChallengeFilter {

	/** 참여 중(ACTIVE)이고 챌린지가 모집·시작 보류·진행·정산 대기(RECRUITING, START_HELD, IN_PROGRESS, FINALIZING)인 것. 페이지 없음. */
	HOME,

	/** 퇴장·완주·조기 종료·폐기(EXPELLED, COMPLETED, EARLY_ENDED, DISCARDED)된 참가. 커서 페이지. */
	ARCHIVE,

	/**
	 * 내가 낸 승인 대기 신청(PENDING)이고 챌린지가 모집·시작 보류(RECRUITING, START_HELD)인 것. 최근 신청 순, 페이지 없음.
	 * 동시 참여 한도로 무효가 된 신청(INVALIDATED)은 본인 목록에도 보이지 않는다(위키 §4.3).
	 */
	PENDING
}
