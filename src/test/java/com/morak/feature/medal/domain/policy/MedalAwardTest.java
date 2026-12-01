package com.morak.feature.medal.domain.policy;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.morak.feature.medal.domain.entity.Medal;
import com.morak.feature.medal.domain.entity.MedalCategory;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** 위키 §4.1 메달 지급 조건표와 §7 메달 테스트 케이스. */
class MedalAwardTest {

	/** 마이그레이션의 25개와 같은 기준. */
	private static final Map<MedalCategory, int[]> THRESHOLDS = Map.of(
			MedalCategory.COMPLETION, new int[] {1, 3, 5, 10, 20},
			MedalCategory.CERTIFICATION, new int[] {10, 20, 30, 50, 100},
			MedalCategory.GROUP_COMPLETION, new int[] {1, 2, 3, 5, 10},
			MedalCategory.HOST, new int[] {1, 2, 3, 5, 10},
			MedalCategory.PERFECT_COMPLETION, new int[] {1, 2, 3, 5, 10});
	private static final List<Medal> CATALOG = catalog();

	@Test
	void completionsOneThreeFiveTenTwentyAddLevelsOneToFiveInOrder() {
		assertEquals(List.of("COMPLETION_1", "COMPLETION_2", "COMPLETION_3", "COMPLETION_4", "COMPLETION_5"),
				earnStepByStep(MedalCategory.COMPLETION, 1, 3, 5, 10, 20));
	}

	@Test
	void twoCompletionsGiveOnlyLevelOne() {
		assertEquals(List.of("COMPLETION_1"), codes(MedalCategory.COMPLETION, 2, Set.of()));
	}

	@Test
	void approvedCertificationsTenTwentyThirtyFiftyHundredAddLevelsOneToFive() {
		assertEquals(List.of("CERTIFICATION_1", "CERTIFICATION_2", "CERTIFICATION_3", "CERTIFICATION_4",
				"CERTIFICATION_5"), earnStepByStep(MedalCategory.CERTIFICATION, 10, 20, 30, 50, 100));
		assertEquals(List.of(), codes(MedalCategory.CERTIFICATION, 9, Set.of()));
	}

	@Test
	void crossingSeveralThresholdsAtOnceGivesEveryReachedLevel() {
		// 메달 기능 이전 실적이 쌓인 사람의 첫 지급
		assertEquals(List.of("COMPLETION_1", "COMPLETION_2", "COMPLETION_3"),
				codes(MedalCategory.COMPLETION, 7, Set.of()));
	}

	@Test
	void heldMedalsAreNotGivenAgain() {
		assertEquals(List.of("HOST_2"), codes(MedalCategory.HOST, 2, Set.of(id(MedalCategory.HOST, 1))));
		assertEquals(List.of(), codes(MedalCategory.HOST, 2,
				Set.of(id(MedalCategory.HOST, 1), id(MedalCategory.HOST, 2))));
	}

	@Test
	void onlyRequestedCategoriesAreConsidered() {
		List<Medal> earned = MedalAward.newlyEarned(CATALOG,
				Map.of(MedalCategory.GROUP_COMPLETION, 1, MedalCategory.PERFECT_COMPLETION, 0), Set.of());

		assertEquals(List.of("GROUP_COMPLETION_1"), earned.stream().map(Medal::getCode).toList());
	}

	/** 누적 횟수가 차례로 늘 때마다 받은 메달을 쌓아, 단계마다 새로 받은 메달을 이어 붙인다. */
	private static List<String> earnStepByStep(MedalCategory category, int... counts) {
		Set<Long> held = new HashSet<>();
		List<String> earned = new ArrayList<>();
		for (int count : counts) {
			for (Medal medal : MedalAward.newlyEarned(CATALOG, Map.of(category, count), held)) {
				held.add(medal.getId());
				earned.add(medal.getCode());
			}
		}
		return earned;
	}

	private static List<String> codes(MedalCategory category, int count, Set<Long> held) {
		return MedalAward.newlyEarned(CATALOG, Map.of(category, count), held).stream().map(Medal::getCode).toList();
	}

	private static long id(MedalCategory category, int level) {
		return category.ordinal() * 10L + level;
	}

	private static List<Medal> catalog() {
		List<Medal> medals = new ArrayList<>();
		THRESHOLDS.forEach((category, thresholds) -> {
			for (int i = 0; i < thresholds.length; i++) {
				int level = i + 1;
				medals.add(new Medal(id(category, level), category + "_" + level, category.name(), null, null,
						category, level, thresholds[i]));
			}
		});
		return List.copyOf(medals);
	}
}
