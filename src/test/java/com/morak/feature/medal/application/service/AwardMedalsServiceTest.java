package com.morak.feature.medal.application.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.morak.feature.medal.application.port.out.UserMedalStore;
import com.morak.feature.medal.domain.entity.Medal;
import com.morak.feature.medal.domain.entity.MedalCategory;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class AwardMedalsServiceTest {

	private static final long CHALLENGE = 30L;
	private static final Instant NOW = Instant.parse("2026-11-27T03:05:00Z");
	private static final List<Medal> CATALOG = List.of(
			medal(MedalCategory.COMPLETION, 1, 1), medal(MedalCategory.COMPLETION, 2, 3),
			medal(MedalCategory.CERTIFICATION, 1, 10),
			medal(MedalCategory.GROUP_COMPLETION, 1, 1),
			medal(MedalCategory.HOST, 1, 1),
			medal(MedalCategory.PERFECT_COMPLETION, 1, 1));

	private final FakeUserMedals userMedals = new FakeUserMedals();
	private final List<String> calls = userMedals.calls;
	private Map<Long, Map<MedalCategory, Integer>> counts = Map.of();
	private final List<Set<MedalCategory>> requested = new ArrayList<>();
	private final AwardMedalsService service = new AwardMedalsService(() -> CATALOG, userMedals, (users, categories) -> {
		calls.add("count " + users);
		requested.add(categories);
		return counts;
	});

	@Test
	void completionGivesOnlyCompletionKindsEvenIfCertificationReachedLevel() {
		counts = Map.of(1L, Map.of(MedalCategory.COMPLETION, 3, MedalCategory.HOST, 1,
				MedalCategory.CERTIFICATION, 10));

		assertEquals(3, service.awardForCompletion(CHALLENGE, List.of(1L), NOW));

		assertEquals(List.of("1:COMPLETION_1:30", "1:COMPLETION_2:30", "1:HOST_1:30"), userMedals.saved);
		assertEquals(AwardMedalsService.ON_COMPLETION, requested.get(0));
	}

	@Test
	void certificationApprovalGivesOnlyCertificationMedal() {
		counts = Map.of(2L, Map.of(MedalCategory.CERTIFICATION, 10, MedalCategory.COMPLETION, 1));

		assertEquals(1, service.awardForCertification(CHALLENGE, List.of(2L), NOW));

		assertEquals(List.of("2:CERTIFICATION_1:30"), userMedals.saved);
		assertEquals(AwardMedalsService.ON_CERTIFICATION, requested.get(0));
	}

	@Test
	void usersAreCountedOnceInIdOrder() {
		service.awardForCompletion(CHALLENGE, List.of(5L, 3L, 5L, 4L), NOW);

		assertEquals(List.of("count [3, 4, 5]"), calls);
	}

	@Test
	void heldMedalsAndUsersWithoutRecordsGetNothing() {
		userMedals.held.put(1L, new HashSet<>(Set.of(id(MedalCategory.COMPLETION, 1))));
		counts = Map.of(1L, Map.of(MedalCategory.COMPLETION, 1));

		assertEquals(0, service.awardForCompletion(CHALLENGE, List.of(1L, 2L), NOW));

		assertTrue(userMedals.saved.isEmpty());
	}

	@Test
	void noUsersTouchesNothing() {
		assertEquals(0, service.awardForCertification(CHALLENGE, List.of(), NOW));

		assertTrue(calls.isEmpty());
	}

	private static long id(MedalCategory category, int level) {
		return category.ordinal() * 10L + level;
	}

	private static Medal medal(MedalCategory category, int level, int threshold) {
		return new Medal(id(category, level), category + "_" + level, category.name(), null, null, category, level,
				threshold);
	}

	private static final class FakeUserMedals implements UserMedalStore {

		private final List<String> calls = new ArrayList<>();
		private final Map<Long, Set<Long>> held = new HashMap<>();
		private final List<String> saved = new ArrayList<>();

		@Override
		public Map<Long, Set<Long>> findMedalIds(Collection<Long> userIds) {
			return held;
		}

		@Override
		public Map<Long, Instant> findEarnedAt(long userId) {
			throw new UnsupportedOperationException("지급에서는 쓰지 않는다");
		}

		@Override
		public boolean save(long userId, long medalId, long challengeId, Instant earnedAt) {
			assertEquals(NOW, earnedAt);
			String code = CATALOG.stream().filter(m -> m.getId() == medalId).findFirst().orElseThrow().getCode();
			saved.add(userId + ":" + code + ":" + challengeId);
			return held.computeIfAbsent(userId, id -> new HashSet<>()).add(medalId);
		}
	}
}
