package com.morak.feature.medal.application.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.morak.feature.medal.application.dto.MyMedalDetailsResult;
import com.morak.feature.medal.application.port.out.UserMedalStore;
import com.morak.feature.medal.domain.entity.Medal;
import com.morak.feature.medal.domain.entity.MedalCategory;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ReadMyMedalDetailsServiceTest {

	private static final Instant EARNED = Instant.parse("2026-12-03T03:05:00Z");

	@Test
	void listsEveryMedalInDisplayOrderWithEarnedFlag() {
		Medal host1 = medal(MedalCategory.HOST, 1, 1);
		Medal completion2 = medal(MedalCategory.COMPLETION, 2, 3);
		Medal completion1 = medal(MedalCategory.COMPLETION, 1, 1);
		ReadMyMedalDetailsService service = service(List.of(host1, completion2, completion1),
				Map.of(completion1.getId(), EARNED));

		MyMedalDetailsResult result = service.read(1L);

		assertEquals(1, result.earnedCount());
		assertEquals(List.of("COMPLETION_1", "COMPLETION_2", "HOST_1"),
				result.medals().stream().map(MyMedalDetailsResult.Item::code).toList());
		MyMedalDetailsResult.Item first = result.medals().get(0);
		assertTrue(first.earned());
		assertEquals(EARNED, first.earnedAt());
		assertEquals("https://icons/COMPLETION-1.png", first.iconUrl());
		MyMedalDetailsResult.Item locked = result.medals().get(1);
		assertFalse(locked.earned());
		assertNull(locked.earnedAt());
		assertEquals(3, locked.threshold());
	}

	@Test
	void noMedalsEarnedStillListsCatalog() {
		ReadMyMedalDetailsService service = service(List.of(medal(MedalCategory.CERTIFICATION, 1, 10)), Map.of());

		MyMedalDetailsResult result = service.read(1L);

		assertEquals(0, result.earnedCount());
		assertEquals(1, result.medals().size());
	}

	private static ReadMyMedalDetailsService service(List<Medal> catalog, Map<Long, Instant> earnedAt) {
		UserMedalStore store = new UserMedalStore() {
			@Override
			public Map<Long, Set<Long>> findMedalIds(Collection<Long> userIds) {
				throw new UnsupportedOperationException();
			}

			@Override
			public Map<Long, Instant> findEarnedAt(long userId) {
				return earnedAt;
			}

			@Override
			public boolean save(long userId, long medalId, long challengeId, Instant at) {
				throw new UnsupportedOperationException();
			}
		};
		return new ReadMyMedalDetailsService(() -> catalog, store, key -> "https://icons/" + key);
	}

	private static Medal medal(MedalCategory category, int level, int threshold) {
		return new Medal((long) (category.ordinal() * 10 + level), category + "_" + level, category + " 이름",
				category + " " + threshold + "회", category + "-" + level + ".png", category, level, threshold);
	}
}
