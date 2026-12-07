package com.morak.feature.certification.infrastructure.target;

import com.morak.feature.certification.application.port.out.CertificationFinalizeTargets;
import com.morak.feature.challenge.application.command.ChallengeCommand;
import com.morak.feature.participation.application.command.ParticipationCommand;
import com.morak.feature.participation.application.command.ParticipationCommand.ResultInput;
import com.morak.feature.participation.application.command.ParticipationSettlementCommand;
import com.morak.feature.participation.application.command.ParticipationSettlementCommand.ChallengeSettlement;
import com.morak.feature.participation.application.command.ParticipationSettlementCommand.MemberTally;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.stereotype.Component;

/** 결과 확정 포트를 챌린지·참가 모듈의 공개 변경 API로 연결한다. */
@Component
class ChallengeParticipationFinalizeTargets implements CertificationFinalizeTargets {

	private final ChallengeCommand challengeCommand;
	private final ParticipationCommand participationCommand;
	private final ParticipationSettlementCommand settlementCommand;

	ChallengeParticipationFinalizeTargets(ChallengeCommand challengeCommand,
			ParticipationCommand participationCommand, ParticipationSettlementCommand settlementCommand) {
		this.challengeCommand = challengeCommand;
		this.participationCommand = participationCommand;
		this.settlementCommand = settlementCommand;
	}

	@Override
	public Set<Long> lockPointAccounts(long challengeId) {
		return settlementCommand.lockPointAccounts(challengeId);
	}

	@Override
	public Optional<FinalizingChallenge> lockForFinalizing(long challengeId, LocalDate today) {
		return challengeCommand.lockForFinalizing(challengeId, today)
				.map(c -> new FinalizingChallenge(c.challengeId(), c.title(), c.pointAmount(), c.startDate(),
						c.endDate()));
	}

	@Override
	public List<Long> completeActive(long challengeId, Instant now) {
		return participationCommand.completeActive(challengeId, now);
	}

	@Override
	public void recordResults(List<Result> results, Instant finalizedAt) {
		participationCommand.recordResults(results.stream()
				.map(r -> new ResultInput(r.participationId(), r.approvedCount(), r.totalCount(), r.currentStreak(),
						r.maxStreak(), r.completed()))
				.toList(), finalizedAt);
	}

	@Override
	public int settle(FinalizingChallenge challenge, List<Result> results, Set<Long> lockedUserIds) {
		List<MemberTally> members = results.stream()
				.map(r -> new MemberTally(r.participationId(), r.approvedCount(), r.totalCount()))
				.toList();
		return settlementCommand.settle(new ChallengeSettlement(challenge.challengeId(), challenge.title(),
				challenge.startDate(), challenge.endDate(), members), lockedUserIds).size();
	}

	@Override
	public void end(long challengeId) {
		challengeCommand.end(challengeId);
	}
}
