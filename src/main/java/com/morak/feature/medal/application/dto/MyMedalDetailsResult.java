package com.morak.feature.medal.application.dto;

import com.morak.feature.medal.domain.entity.MedalCategory;
import java.time.Instant;
import java.util.List;

/**
 * 메달 상세 화면용 전체 메달과 내 획득 여부. 종류는 MedalCategory 선언 순서, 같은 종류는 레벨 오름차순이다.
 *
 * @param earnedCount 받은 메달 수("메달 획득 N")
 */
public record MyMedalDetailsResult(int earnedCount, List<Item> medals) {

	/** @param earnedAt 받은 시각(UTC). 받지 않았으면 null */
	public record Item(
			String code,
			MedalCategory category,
			int level,
			int threshold,
			String name,
			String description,
			String iconUrl,
			boolean earned,
			Instant earnedAt) {}
}
