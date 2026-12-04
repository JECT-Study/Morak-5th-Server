package com.morak.feature.participation.infrastructure.challenge;

import com.morak.common.exception.RateLimitedException;
import com.morak.feature.challenge.application.command.ChallengeCommand;
import com.morak.feature.challenge.application.command.ChallengeCommand.ChallengeForApplication;
import com.morak.feature.challenge.application.port.out.InviteCodeAttemptLimiter;
import com.morak.feature.challenge.domain.exception.ChallengeErrorCode;
import com.morak.feature.challenge.domain.policy.ParticipationLimitPolicy;
import com.morak.feature.participation.application.port.out.ApplicationChallenges;
import com.morak.feature.participation.application.query.ParticipationQuery;
import java.time.LocalDate;
import java.util.Optional;
import org.springframework.stereotype.Component;

@Component
class ChallengeApplicationChallenges implements ApplicationChallenges {

	private final ChallengeCommand challengeCommand;
	private final ParticipationQuery participationQuery;

	private final InviteCodeAttemptLimiter attemptLimiter;

	ChallengeApplicationChallenges(ChallengeCommand challengeCommand, ParticipationQuery participationQuery,
			InviteCodeAttemptLimiter attemptLimiter) {
		this.challengeCommand = challengeCommand;
		this.participationQuery = participationQuery;
		this.attemptLimiter = attemptLimiter;
	}

	// TODO(D-40): 지원 API의 초대 코드도 조회와 같은 횟수로 제한하는 것은 PM 확인 전 제안이다.
	@Override
	public boolean matchesInviteCode(long userId, ChallengeInfo challenge, String inviteCode) {
		var decision = attemptLimiter.tryAcquire(userId);
		if (!decision.allowed()) {
			throw new RateLimitedException(ChallengeErrorCode.INVITE_CODE_ATTEMPTS_EXCEEDED, decision.retryAfter(),
					"userId=" + userId);
		}
		boolean matches = challenge.inviteCode().equals(inviteCode);
		attemptLimiter.release(userId, !matches);
		return matches;
	}

	@Override
	public Optional<ChallengeInfo> find(long challengeId) {
		return challengeCommand.find(challengeId).map(ChallengeApplicationChallenges::toInfo);
	}

	@Override
	public Optional<ChallengeInfo> lock(long challengeId) {
		return challengeCommand.lockForUpdate(challengeId).map(ChallengeApplicationChallenges::toInfo);
	}

	@Override
	public void acceptMember(long challengeId) {
		challengeCommand.acceptMember(challengeId);
	}

	@Override
	public void changeOwner(long challengeId, long newOwnerUserId) {
		challengeCommand.changeOwner(challengeId, newOwnerUserId);
	}

	@Override
	public void endEarly(long challengeId, LocalDate today) {
		challengeCommand.endEarly(challengeId, today);
	}

	@Override
	public boolean canJoinMore(long userId) {
		return ParticipationLimitPolicy.canJoinMore(() -> participationQuery.countOngoing(userId));
	}

	private static ChallengeInfo toInfo(ChallengeForApplication challenge) {
		return new ChallengeInfo(
				challenge.challengeId(),
				challenge.ownerUserId(),
				challenge.title(),
				"PRIVATE".equals(challenge.visibility()),
				challenge.inviteCode(),
				challenge.recruiting(),
				challenge.isFull(),
				challenge.pointAmount(),
				challenge.capacity() - challenge.currentCount());
	}
}
