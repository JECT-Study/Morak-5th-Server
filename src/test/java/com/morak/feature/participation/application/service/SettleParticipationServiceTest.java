package com.morak.feature.participation.application.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.morak.common.exception.BusinessException;
import com.morak.feature.participation.application.command.ParticipationSettlementCommand.ChallengeSettlement;
import com.morak.feature.participation.application.command.ParticipationSettlementCommand.MemberTally;
import com.morak.feature.participation.application.command.ParticipationSettlementCommand.SettledParticipation;
import com.morak.feature.participation.application.port.out.ApplicantPoints;
import com.morak.feature.participation.application.port.out.SettlementPayouts;
import com.morak.feature.participation.domain.entity.Participation;
import com.morak.feature.participation.domain.enums.ParticipationPointStatus;
import com.morak.feature.participation.domain.exception.ParticipationErrorCode;
import com.morak.feature.participation.domain.repository.ParticipationRepository;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

/** 참가자 상태에 따른 정산 규칙 선택과 지급 전 확인(위키 §4.5). 계산 자체는 PointSettlementTest가 본다. */
class SettleParticipationServiceTest {

	private static final Instant NOW = Instant.parse("2026-11-27T15:10:00Z");
	private static final long CHALLENGE = 10L;
	private static final String TITLE = "아침 독서";

	private final ParticipationRepository repository = mock(ParticipationRepository.class);
	private final ApplicantPoints points = mock(ApplicantPoints.class);
	private final SettlementPayouts payouts = mock(SettlementPayouts.class);
	private final SettleParticipationService service = new SettleParticipationService(repository, points, payouts);

	@Test
	void locksPointAccountsOfHeldParticipantsInUserOrder() {
		when(repository.findPointHeldByChallenge(CHALLENGE)).thenReturn(List.of(held(2L, 30L), held(1L, 20L)));

		assertEquals(Set.of(20L, 30L), service.lockPointAccounts(CHALLENGE));
		verify(points).lockAccounts(Set.of(20L, 30L));
	}

	@Test
	void normalEndPaysCompletersByTeamRateAndExpelledNothing() {
		// 14일, 팀 56/59(94.92%) → 완주자 5,000 = 4,250P + 750장작, 퇴장자 0
		Participation completer = held(1L, 20L);
		completer.complete(NOW);
		Participation expelled = held(2L, 30L);
		expelled.expel(NOW);
		when(repository.findPointHeldByChallengeForUpdate(CHALLENGE)).thenReturn(List.of(completer, expelled));

		List<SettledParticipation> settled = service.settle(settlement(LocalDate.of(2026, 11, 14),
				new MemberTally(1L, 14, 14), new MemberTally(2L, 3, 4), new MemberTally(3L, 39, 41)), Set.of(20L, 30L));

		assertEquals(List.of(new SettledParticipation(1L, 20L, 4_250, 750, 0),
				new SettledParticipation(2L, 30L, 0, 0, 5_000)), settled);
		verify(payouts).payPoint(20L, 1L, TITLE, 4_250);
		verify(payouts).payWood(20L, 1L, TITLE, 750);
		verifyNoMoreInteractions(payouts);
		assertEquals(ParticipationPointStatus.SETTLED, completer.getPointStatus());
		assertEquals(ParticipationPointStatus.SETTLED, expelled.getPointStatus());
	}

	@Test
	void earlyEndPaysEachRemainingMemberByPersonalRate() {
		// 개인 9/10 → 전액, 8/10 → 4,000 = 3,400P + 600장작. 팀 달성률(17/24)은 쓰지 않는다.
		Participation high = held(1L, 20L);
		high.endEarly(NOW);
		Participation low = held(2L, 30L);
		low.endEarly(NOW);
		when(repository.findPointHeldByChallengeForUpdate(CHALLENGE)).thenReturn(List.of(high, low));

		List<SettledParticipation> settled = service.settle(settlement(LocalDate.of(2026, 11, 11),
				new MemberTally(1L, 9, 10), new MemberTally(2L, 8, 10), new MemberTally(3L, 0, 4)), Set.of(20L, 30L));

		assertEquals(List.of(new SettledParticipation(1L, 20L, 4_250, 750, 0),
				new SettledParticipation(2L, 30L, 3_400, 600, 1_000)), settled);
	}

	@Test
	void unlockedAccountRejectsBeforeAnyChange() {
		Participation completer = held(1L, 20L);
		completer.complete(NOW);
		when(repository.findPointHeldByChallengeForUpdate(CHALLENGE)).thenReturn(List.of(completer));

		assertThrows(IllegalStateException.class, () -> service.settle(
				settlement(LocalDate.of(2026, 11, 14), new MemberTally(1L, 14, 14)), Set.of()));

		assertEquals(ParticipationPointStatus.HELD, completer.getPointStatus());
		verify(payouts, never()).payPoint(anyLong(), anyLong(), anyString(), anyInt());
	}

	@Test
	void participantStillActiveRejectsWithoutPayingAnyone() {
		Participation completer = held(1L, 20L);
		completer.complete(NOW);
		Participation active = held(2L, 30L);
		when(repository.findPointHeldByChallengeForUpdate(CHALLENGE)).thenReturn(List.of(completer, active));

		BusinessException error = assertThrows(BusinessException.class, () -> service.settle(
				settlement(LocalDate.of(2026, 11, 14), new MemberTally(1L, 14, 14), new MemberTally(2L, 14, 14)),
				Set.of(20L, 30L)));

		assertEquals(ParticipationErrorCode.INVALID_STATUS_TRANSITION, error.getErrorCode());
		verify(payouts, never()).payPoint(anyLong(), anyLong(), anyString(), anyInt());
		verify(payouts, never()).payWood(anyLong(), anyLong(), anyString(), anyInt());
	}

	@Test
	void earlyEndedMemberWithoutTargetDaysIsRejected() {
		Participation remaining = held(1L, 20L);
		remaining.endEarly(NOW);
		when(repository.findPointHeldByChallengeForUpdate(CHALLENGE)).thenReturn(List.of(remaining));

		assertThrows(IllegalArgumentException.class, () -> service.settle(
				settlement(LocalDate.of(2026, 11, 1), new MemberTally(1L, 0, 0)), Set.of(20L)));
		verify(payouts, never()).payPoint(anyLong(), anyLong(), anyString(), anyInt());
	}

	private static ChallengeSettlement settlement(LocalDate endDate, MemberTally... members) {
		return new ChallengeSettlement(CHALLENGE, TITLE, LocalDate.of(2026, 11, 1), endDate, List.of(members));
	}

	private static Participation held(long participationId, long userId) {
		Participation participation = Participation.host(CHALLENGE, userId, NOW, 5_000);
		ReflectionTestUtils.setField(participation, "id", participationId);
		return participation;
	}
}
