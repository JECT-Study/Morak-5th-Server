package com.morak.feature.challenge.infrastructure.certification;

import com.morak.feature.certification.application.command.CertificationTimelineCommand;
import com.morak.feature.challenge.application.port.out.ChallengeCertificationTimeline;
import java.time.LocalDate;
import org.springframework.stereotype.Component;

/** 챌린지 포트를 인증 모듈의 공개 변경 API로 연결한다. */
@Component
class ChallengeCertificationTimelineAdapter implements ChallengeCertificationTimeline {

	private final CertificationTimelineCommand command;

	ChallengeCertificationTimelineAdapter(CertificationTimelineCommand command) {
		this.command = command;
	}

	@Override
	public boolean hasPending(long challengeId) {
		return command.hasPending(challengeId);
	}

	@Override
	public void move(long challengeId, int shiftDays, LocalDate startDate, LocalDate today) {
		command.moveTimeline(challengeId, shiftDays, startDate, today);
	}
}
