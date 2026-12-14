package com.morak.feature.certification.application.port.out;

import java.time.Instant;
import java.time.LocalDate;

public interface CertificationTimelineStore {

	/** 챌린지에 판정 대기(PENDING) 인증이 있는지. */
	boolean hasPending(long challengeId);

	/** 챌린지의 모든 인증 날짜와 관련 시각을 {@code days}일 옮긴다. */
	void shift(long challengeId, int days, Instant now);

	/** 해당 날짜의 미제출 FAILED 행을 지운다. 제출한 인증은 지우지 않는다. */
	void deleteMissed(long challengeId, LocalDate certDate);

	/** @return 새로 만든 성공 행 수. 이미 인증이 있는 날은 건너뛴다 */
	int fillSuccess(long challengeId, LocalDate from, LocalDate through, Instant now);
}
