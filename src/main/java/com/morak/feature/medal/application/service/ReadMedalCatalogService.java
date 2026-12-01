package com.morak.feature.medal.application.service;

import com.morak.feature.medal.application.dto.MedalCatalogResult;
import com.morak.feature.medal.application.port.out.MedalIconUrls;
import com.morak.feature.medal.domain.entity.Medal;
import com.morak.feature.medal.domain.entity.MedalCategory;
import com.morak.feature.medal.domain.repository.MedalRepository;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 어떤 메달이 있는지 보여 주는 조회. 사용자가 받았는지는 다루지 않는다. */
@Service
public class ReadMedalCatalogService {

	private final MedalRepository medals;
	private final MedalIconUrls iconUrls;

	public ReadMedalCatalogService(MedalRepository medals, MedalIconUrls iconUrls) {
		this.medals = medals;
		this.iconUrls = iconUrls;
	}

	/** 종류별로 묶어 MedalCategory 선언 순서, 레벨 오름차순으로 돌려준다. 메달이 없는 종류는 빠진다. */
	@Transactional(readOnly = true)
	public MedalCatalogResult read() {
		Map<MedalCategory, List<Medal>> byCategory = medals.findAll().stream()
				.sorted(Comparator.comparingInt(Medal::getLevel))
				.collect(Collectors.groupingBy(Medal::getCategory, () -> new EnumMap<>(MedalCategory.class),
						Collectors.toList()));
		return new MedalCatalogResult(byCategory.entrySet().stream()
				.map(entry -> new MedalCatalogResult.Category(
						entry.getKey(),
						entry.getValue().get(0).getName(),
						entry.getValue().stream().map(this::toItem).toList()))
				.toList());
	}

	private MedalCatalogResult.Item toItem(Medal medal) {
		return new MedalCatalogResult.Item(medal.getCode(), medal.getLevel(), medal.getThreshold(),
				medal.getDescription(), iconUrls.urlOf(medal.getIconKey()));
	}
}
