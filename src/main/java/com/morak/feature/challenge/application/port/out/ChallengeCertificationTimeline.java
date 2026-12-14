package com.morak.feature.challenge.application.port.out;

import java.time.LocalDate;

/** 챌린지 기간을 옮길 때(D-60) certification 도메인의 인증 기록을 같이 옮긴다. */
public interface ChallengeCertificationTimeline {

	/** 판정 대기(PENDING) 인증이 있는지. */
	boolean hasPending(long challengeId);

	/**
	 * @param shiftDays 옮긴 일수(앞당기면 음수)
	 * @param startDate 옮긴 뒤의 시작일
	 * @param today 옮긴 뒤의 마지막 날(오늘, KST)
	 */
	void move(long challengeId, int shiftDays, LocalDate startDate, LocalDate today);
}
