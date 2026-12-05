package com.morak.feature.medal.application.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.morak.feature.medal.application.dto.MedalCatalogResult;
import com.morak.feature.medal.domain.entity.Medal;
import com.morak.feature.medal.domain.entity.MedalCategory;
import java.util.List;
import org.junit.jupiter.api.Test;

class ReadMedalCatalogServiceTest {

	@Test
	void groupsByCategoryInDisplayOrderAndSortsLevels() {
		ReadMedalCatalogService service = service(List.of(
				medal(MedalCategory.HOST, 2, 2, "host-2.png"),
				medal(MedalCategory.COMPLETION, 2, 3, "completion-2.png"),
				medal(MedalCategory.HOST, 1, 1, "host-1.png"),
				medal(MedalCategory.COMPLETION, 1, 1, "completion-1.png")));

		MedalCatalogResult result = service.read();

		assertEquals(List.of(MedalCategory.COMPLETION, MedalCategory.HOST),
				result.categories().stream().map(MedalCatalogResult.Category::category).toList());
		MedalCatalogResult.Category completion = result.categories().get(0);
		assertEquals("COMPLETION 이름", completion.name());
		assertEquals(List.of(1, 2), completion.medals().stream().map(MedalCatalogResult.Item::level).toList());
		assertEquals(new MedalCatalogResult.Item("COMPLETION_2", 2, 3, "COMPLETION 3회", "https://icons/completion-2.png"),
				completion.medals().get(1));
	}

	@Test
	void iconUrlIsNullWhenIconIsNotRegistered() {
		ReadMedalCatalogService service = service(List.of(medal(MedalCategory.PERFECT_COMPLETION, 1, 1, null)));

		assertNull(service.read().categories().get(0).medals().get(0).iconUrl());
	}

	@Test
	void emptyCatalogHasNoCategories() {
		assertTrue(service(List.of()).read().categories().isEmpty());
	}

	private static ReadMedalCatalogService service(List<Medal> medals) {
		return new ReadMedalCatalogService(() -> medals, key -> key == null ? null : "https://icons/" + key);
	}

	private static Medal medal(MedalCategory category, int level, int threshold, String iconKey) {
		return new Medal((long) (category.ordinal() * 10 + level), category + "_" + level, category + " 이름",
				category + " " + threshold + "회", iconKey, category, level, threshold);
	}
}
