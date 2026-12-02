package com.morak.feature.medal.application.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.morak.feature.medal.application.dto.result.MyMedalsView;
import com.morak.feature.medal.application.port.out.MedalStore;
import com.morak.feature.medal.domain.policy.CompletionMedal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class MedalServiceTest {

	private static final Instant NOW = Instant.parse("2026-12-02T03:05:00Z");

	private final FakeMedalStore store = new FakeMedalStore();
	private final MedalCommandService command = new MedalCommandService(store);
	private final ReadMyMedalsService read = new ReadMyMedalsService(store);

	@Test
	void firstCompletionGrantsTheFirstMedal() {
		assertEquals(List.of("COMPLETE_1"), command.grantCompletionMedals(1L, 1, 10L, NOW));
		assertEquals(Set.of("COMPLETE_1"), store.findEarnedCodes(1L));
	}

	@Test
	void completionsBetweenThresholdsGrantNothing() {
		command.grantCompletionMedals(1L, 1, 10L, NOW);

		assertEquals(List.of(), command.grantCompletionMedals(1L, 2, 11L, NOW));
		assertEquals(List.of("COMPLETE_3"), command.grantCompletionMedals(1L, 3, 12L, NOW));
	}

	@Test
	void grantingTwiceForTheSameCountGivesNothingNew() {
		command.grantCompletionMedals(1L, 5, 10L, NOW);

		assertEquals(List.of(), command.grantCompletionMedals(1L, 5, 10L, NOW));
		assertEquals(Set.of("COMPLETE_1", "COMPLETE_3", "COMPLETE_5"), store.findEarnedCodes(1L));
	}

	@Test
	void missingEarlierMedalsAreMadeUpWhenACountSkipsThresholds() {
		assertEquals(List.of("COMPLETE_1", "COMPLETE_3"), command.grantCompletionMedals(1L, 4, 10L, NOW));
	}

	@Test
	void noMedalBelowTheFirstCompletion() {
		assertEquals(List.of(), command.grantCompletionMedals(1L, 0, 10L, NOW));
		assertTrue(store.findEarnedCodes(1L).isEmpty());
	}

	@Test
	void readReturnsAllSevenMedalsInCompletionOrderWithEarnedFlags() {
		command.grantCompletionMedals(1L, 3, 10L, NOW);

		MyMedalsView view = read.read(1L);

		assertEquals(7, view.medals().size());
		assertEquals(2, view.earnedCount());
		assertEquals(List.of(1, 3, 5, 10, 20, 30, 50),
				view.medals().stream().map(MyMedalsView.Item::requiredCompletedCount).toList());
		assertTrue(view.medals().get(0).earned());
		assertEquals(NOW, view.medals().get(0).earnedAt());
		assertFalse(view.medals().get(2).earned());
		assertNull(view.medals().get(2).earnedAt());
	}

	@Test
	void readSkipsMedalRowsWithoutAKnownCondition() {
		store.rows.add(new MedalStore.MedalRow("UNKNOWN", "?", null, null, null));

		assertEquals(7, read.read(1L).medals().size());
	}

	private static class FakeMedalStore implements MedalStore {

		final List<MedalRow> rows = new ArrayList<>();
		final Map<Long, Map<String, Instant>> earned = new HashMap<>();

		FakeMedalStore() {
			for (CompletionMedal medal : CompletionMedal.values()) {
				rows.add(new MedalRow(medal.name(), "완주 " + medal.requiredCompletedCount() + "회", null, null, null));
			}
		}

		@Override
		public Set<String> findEarnedCodes(long userId) {
			return new LinkedHashSet<>(earned.getOrDefault(userId, Map.of()).keySet());
		}

		@Override
		public void insertEarned(long userId, String medalCode, long challengeId, Instant earnedAt) {
			earned.computeIfAbsent(userId, id -> new HashMap<>()).putIfAbsent(medalCode, earnedAt);
		}

		@Override
		public List<MedalRow> findAllWithEarned(long userId) {
			Map<String, Instant> mine = earned.getOrDefault(userId, Map.of());
			return rows.stream()
					.map(row -> new MedalRow(row.code(), row.name(), row.description(), row.iconUrl(), mine.get(row.code())))
					.toList();
		}
	}
}
