package com.morak.feature.certification.application.command;

import java.time.LocalDate;

/** 다른 모듈에 공개하는 인증 기록 날짜 이동 API(D-60). 호출한 쪽의 트랜잭션에 참여한다. */
public interface CertificationTimelineCommand {

	/** 챌린지에 판정 대기(PENDING) 인증이 있는지. */
	boolean hasPending(long challengeId);

	/**
	 * 챌린지의 인증을 {@code shiftDays}일 옮기고, 오늘의 미제출 FAILED를 지워 다시 낼 수 있게 한 뒤, 시작일부터 어제까지 인증이 없는
	 * 날을 참여 중(ACTIVE)인 사람의 성공(AUTO_APPROVED)으로 채운다. 실제로 있었던 실패·거절·판정 대기는 그대로 둔다.
	 */
	void moveTimeline(long challengeId, int shiftDays, LocalDate startDate, LocalDate today);
}
