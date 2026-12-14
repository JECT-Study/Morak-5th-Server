package com.morak.feature.challenge.infrastructure.participation;

import com.morak.feature.challenge.application.port.out.ChallengeParticipationReader;
import com.morak.feature.participation.application.query.ParticipationQuery;
import com.morak.feature.participation.application.query.ParticipationQuery.MyParticipation;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.stereotype.Component;

@Component
class ChallengeParticipationReaderAdapter implements ChallengeParticipationReader {

	private static final Set<String> WAITING_STATUSES = Set.of("ACTIVE", "PENDING");
	private static final String HOST_ROLE = "HOST";
	/** {@code ParticipationQuery.countJoined}와 같은 합류 상태. */
	private static final Set<String> JOINED_STATUSES = Set.of("ACTIVE", "EXPEL_NOTICED");

	private final ParticipationQuery participationQuery;

	ChallengeParticipationReaderAdapter(ParticipationQuery participationQuery) {
		this.participationQuery = participationQuery;
	}

	@Override
	public int countOngoing(long userId) {
		return participationQuery.countOngoing(userId);
	}

	@Override
	public Optional<String> findStatus(long challengeId, long userId) {
		return participationQuery.findMyParticipation(challengeId, userId)
				.map(ParticipationQuery.MyParticipation::status);
	}

	@Override
	public List<MyParticipationRow> findMine(long userId, Set<String> statuses) {
		return participationQuery.findMyParticipations(userId, statuses).stream().map(this::toRow).toList();
	}

	@Override
	public List<MyParticipationRow> findMine(long userId, Set<String> statuses, Long cursor, int limit) {
		return participationQuery.findMyParticipations(userId, statuses, cursor, limit).stream().map(this::toRow).toList();
	}

	@Override
	public List<WaitingParticipant> findWaitingParticipants(long challengeId) {
		return participationQuery.findParticipants(challengeId, WAITING_STATUSES).stream()
				.filter(participant -> !HOST_ROLE.equals(participant.role()))
				.map(participant -> new WaitingParticipant(participant.participationId(), participant.userId()))
				.toList();
	}

	@Override
	public int countJoinedBefore(long challengeId, Instant before) {
		return (int) participationQuery.findParticipants(challengeId, JOINED_STATUSES).stream()
				.filter(participant -> participant.joinedAt() != null && participant.joinedAt().isBefore(before))
				.count();
	}

	@Override
	public boolean hasEarlyEnded(long challengeId) {
		return !participationQuery.findParticipants(challengeId, Set.of("EARLY_ENDED")).isEmpty();
	}

	private MyParticipationRow toRow(MyParticipation participation) {
		return new MyParticipationRow(participation.participationId(), participation.challengeId(), participation.role(),
				participation.status());
	}
}
