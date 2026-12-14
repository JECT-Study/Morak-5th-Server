package com.morak.feature.certification.application.service;

import com.morak.feature.certification.application.command.CertificationTimelineCommand;
import com.morak.feature.certification.application.port.out.CertificationTimelineStore;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 챌린지를 마지막 날로 옮길 때의 인증 기록 이동(D-60). 채운 성공 인증은 사진이 없고 승인 이벤트를 발행하지 않는다. 달성률·정산·메달
 * 집계에는 성공으로 들어간다. TODO(D-60)
 */
@Service
class MoveCertificationTimelineService implements CertificationTimelineCommand {

	private static final Logger log = LoggerFactory.getLogger(MoveCertificationTimelineService.class);

	private final CertificationTimelineStore store;
	private final Clock clock;

	MoveCertificationTimelineService(CertificationTimelineStore store, Clock clock) {
		this.store = store;
		this.clock = clock;
	}

	@Override
	public boolean hasPending(long challengeId) {
		return store.hasPending(challengeId);
	}

	@Override
	@Transactional(propagation = Propagation.MANDATORY)
	public void moveTimeline(long challengeId, int shiftDays, LocalDate startDate, LocalDate today) {
		Instant now = clock.instant();
		store.shift(challengeId, shiftDays, now);
		store.deleteMissed(challengeId, today);
		int filled = store.fillSuccess(challengeId, startDate, today.minusDays(1), now);
		log.info("인증 기록 날짜 이동: challengeId={}, shiftDays={}, filled={}", challengeId, shiftDays, filled);
	}
}
