package com.morak.feature.medal.domain.policy;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

class CompletionMedalTest {

	@Test
	void noMedalBeforeTheFirstCompletion() {
		assertEquals(List.of(), CompletionMedal.reachedBy(0));
	}

	@Test
	void medalsAreGivenAtTheDocumentedCompletionCounts() {
		assertEquals(List.of(1, 3, 5, 10, 20, 30, 50),
				List.of(CompletionMedal.values()).stream().map(CompletionMedal::requiredCompletedCount).toList());
	}

	@Test
	void reachedByCountsEveryThresholdAtOrBelowTheCount() {
		assertEquals(List.of(CompletionMedal.COMPLETE_1), CompletionMedal.reachedBy(1));
		assertEquals(List.of(CompletionMedal.COMPLETE_1), CompletionMedal.reachedBy(2));
		assertEquals(List.of(CompletionMedal.COMPLETE_1, CompletionMedal.COMPLETE_3), CompletionMedal.reachedBy(4));
		assertEquals(7, CompletionMedal.reachedBy(50).size());
		assertEquals(7, CompletionMedal.reachedBy(80).size());
	}
}
