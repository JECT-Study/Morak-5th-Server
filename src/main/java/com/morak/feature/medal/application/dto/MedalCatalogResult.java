package com.morak.feature.medal.application.dto;

import com.morak.feature.medal.domain.entity.MedalCategory;
import java.util.List;

/** 전체 메달 목록. 종류는 MedalCategory 선언 순서, 메달은 레벨 오름차순이다. */
public record MedalCatalogResult(List<Category> categories) {

	public record Category(MedalCategory category, String name, List<Item> medals) {}

	public record Item(String code, int level, int threshold, String description, String iconUrl) {}
}
