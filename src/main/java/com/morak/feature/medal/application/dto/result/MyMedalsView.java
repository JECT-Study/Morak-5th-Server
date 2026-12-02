package com.morak.feature.medal.application.dto.result;

import java.time.Instant;
import java.util.List;

/**
 * 획득 메달 상세(마이페이지 → 메달 상세 화면). 7종 전부를 완주 횟수 순으로 내려주고 획득 여부를 붙인다.
 *
 * @param earnedCount 획득한 메달 수("메달 획득 N")
 */
public record MyMedalsView(int earnedCount, List<Item> medals) {

	/**
	 * @param requiredCompletedCount 이 메달을 받는 누적 완주 횟수(획득 조건)
	 * @param earned 받았으면 true. 아니면 화면에서 잠금 표시와 "???"로 가린다
	 * @param earnedAt 받은 시각(UTC). 못 받았으면 null
	 */
	public record Item(
			String code,
			String name,
			String description,
			String iconUrl,
			int requiredCompletedCount,
			boolean earned,
			Instant earnedAt) {}
}
