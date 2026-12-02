package com.morak.feature.certification.infrastructure.target;

import com.morak.feature.certification.application.port.out.CertificationFinalizeTargets;
import com.morak.feature.challenge.application.command.ChallengeCommand;
import com.morak.feature.participation.application.command.ParticipationCommand;
import com.morak.feature.medal.application.command.MedalCommand;
import com.morak.feature.participation.application.command.ParticipationCommand.ResultInput;
import com.morak.feature.participation.application.query.ParticipationQuery;
import com.morak.feature.participation.application.query.ParticipationQuery.ParticipantSummary;
import com.morak.feature.participation.application.query.ParticipationQuery.ParticipationRecord;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;

/** 결과 확정 포트를 챌린지·참가 모듈의 공개 변경 API로 연결한다. */
@Component
class ChallengeParticipationFinalizeTargets implements CertificationFinalizeTargets {

	private final ChallengeCommand challengeCommand;
	private final ParticipationCommand participationCommand;
	private final ParticipationQuery participationQuery;
	private final MedalCommand medalCommand;

	ChallengeParticipationFinalizeTargets(ChallengeCommand challengeCommand,
			ParticipationCommand participationCommand, ParticipationQuery participationQuery,
			MedalCommand medalCommand) {
		this.challengeCommand = challengeCommand;
		this.participationCommand = participationCommand;
		this.participationQuery = participationQuery;
		this.medalCommand = medalCommand;
	}

	@Override
	public void lockForFinalizing(long challengeId, LocalDate today) {
		challengeCommand.lockForFinalizing(challengeId, today);
	}

	@Override
	public void completeActive(long challengeId, Instant now) {
		participationCommand.completeActive(challengeId, now);
	}

	@Override
	public void recordResults(List<Result> results, Instant finalizedAt) {
		participationCommand.recordResults(results.stream()
				.map(r -> new ResultInput(r.participationId(), r.approvedCount(), r.totalCount(), r.currentStreak(),
						r.maxStreak(), r.completed()))
				.toList(), finalizedAt);
	}

	/** 완주 횟수는 이번 완주를 포함한 누적(COMPLETED)이다. 참가자 상태는 앞의 completeActive가 같은 트랜잭션에서 바꿨다. */
	@Override
	public void grantCompletionMedals(long challengeId, Instant now) {
		List<Long> userIds = participationQuery.findParticipants(challengeId, Set.of("COMPLETED")).stream()
				.map(ParticipantSummary::userId)
				.toList();
		Map<Long, ParticipationRecord> records = participationQuery.findRecordsByUserIds(userIds);
		for (long userId : userIds) {
			ParticipationRecord record = records.get(userId);
			if (record != null) {
				medalCommand.grantCompletionMedals(userId, record.completedCount(), challengeId, now);
			}
		}
	}

	@Override
	public void end(long challengeId) {
		challengeCommand.end(challengeId);
	}
}
