package com.morak.feature.participation.domain.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.morak.common.exception.BusinessException;
import com.morak.feature.participation.domain.enums.ParticipationPointStatus;
import com.morak.feature.participation.domain.exception.ParticipationErrorCode;
import java.time.Instant;
import java.util.List;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;

/** 위키 §5 point_status: 정산은 참여가 끝난 참가자의 HELD → SETTLED 한 번뿐이다(§4.5). */
class ParticipationSettleTest {

	private static final Instant NOW = Instant.parse("2026-11-27T15:10:00Z");

	@Test
	void endedParticipantsWithHeldPointsAreSettled() {
		for (Consumer<Participation> end : List.<Consumer<Participation>>of(
				p -> p.complete(NOW), p -> p.endEarly(NOW), p -> p.expel(NOW))) {
			Participation participant = held();
			end.accept(participant);

			participant.settle();

			assertEquals(ParticipationPointStatus.SETTLED, participant.getPointStatus());
		}
	}

	@Test
	void settlingTwiceIsRejected() {
		Participation participant = held();
		participant.complete(NOW);
		participant.settle();

		assertRejected(participant);
		assertEquals(ParticipationPointStatus.SETTLED, participant.getPointStatus());
	}

	@Test
	void activeParticipantAndParticipantWithoutPointsAreRejected() {
		assertRejected(held());

		Participation free = Participation.host(10L, 1L, NOW, 0);
		free.complete(NOW);
		assertRejected(free);
	}

	private static Participation held() {
		return Participation.host(10L, 1L, NOW, 5_000);
	}

	private static void assertRejected(Participation participant) {
		assertEquals(ParticipationErrorCode.INVALID_STATUS_TRANSITION,
				assertThrows(BusinessException.class, participant::settle).getErrorCode());
	}
}
