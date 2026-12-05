package com.morak.feature.participation.infrastructure.challenge;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import com.morak.common.exception.RateLimitedException;
import com.morak.feature.challenge.application.command.ChallengeCommand;
import com.morak.feature.challenge.infrastructure.ratelimit.InMemoryInviteCodeAttemptLimiter;
import com.morak.feature.participation.application.port.out.ApplicationChallenges.ChallengeInfo;
import com.morak.feature.participation.application.query.ParticipationQuery;
import java.time.Clock;
import org.junit.jupiter.api.Test;

class ChallengeApplicationChallengesTest {

	private static final ChallengeInfo PRIVATE = new ChallengeInfo(10L, 1L, "아침 독서", true, "A1B2C3", true, false, 0, 5);

	private final InMemoryInviteCodeAttemptLimiter limiter = new InMemoryInviteCodeAttemptLimiter(Clock.systemUTC());
	private final ChallengeApplicationChallenges challenges = new ChallengeApplicationChallenges(
			mock(ChallengeCommand.class), mock(ParticipationQuery.class), limiter);

	@Test
	void blocksEvenTheRightCodeAfterTenWrongOnes() {
		for (int i = 0; i < 10; i++) {
			assertFalse(challenges.matchesInviteCode(99L, PRIVATE, i == 0 ? null : "000000"));
		}

		assertThrows(RateLimitedException.class, () -> challenges.matchesInviteCode(99L, PRIVATE, "A1B2C3"));
		assertTrue(challenges.matchesInviteCode(100L, PRIVATE, "A1B2C3"));
	}

	@Test
	void sharesTheFailureCountWithInviteCodeLookup() {
		for (int i = 0; i < 10; i++) {
			limiter.tryAcquire(99L);
			limiter.release(99L, true);
		}

		assertThrows(RateLimitedException.class, () -> challenges.matchesInviteCode(99L, PRIVATE, "A1B2C3"));
	}

	@Test
	void rightCodesAreNotCounted() {
		for (int i = 0; i < 30; i++) {
			assertTrue(challenges.matchesInviteCode(99L, PRIVATE, "A1B2C3"));
		}
	}
}
