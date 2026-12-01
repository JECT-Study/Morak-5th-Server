package com.morak.feature.medal.domain.policy;

import com.morak.feature.medal.domain.entity.Medal;
import com.morak.feature.medal.domain.entity.MedalCategory;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 누적 횟수로 새로 받을 메달을 고른다(위키 §4.1 메달). 누적 횟수가 레벨 기준에 닿으면 그 레벨을 받고, 받은 메달은 유지한다.
 * 한 번에 여러 기준을 넘으면(예: 메달 기능 이전 실적이 쌓인 사람의 첫 지급) 닿은 레벨을 모두 받는다.
 */
public final class MedalAward {

	/** 5인 이상 챌린지 완주: 종료 시점에 남은 참여자(방장 포함, 퇴장자 제외)가 이 인원 이상이어야 한다. */
	public static final int GROUP_MIN_MEMBERS = 5;

	private MedalAward() {}

	/**
	 * @param catalog 전체 메달 (순서 무관)
	 * @param counts 종류별 누적 횟수. 여기 없는 종류는 이번 지급 대상이 아니라 보지 않는다
	 * @param heldMedalIds 이미 받은 메달
	 * @return 새로 받을 메달. 종류 선언 순서, 레벨 오름차순
	 */
	public static List<Medal> newlyEarned(Collection<Medal> catalog, Map<MedalCategory, Integer> counts,
			Set<Long> heldMedalIds) {
		return catalog.stream()
				.filter(medal -> counts.containsKey(medal.getCategory()))
				.filter(medal -> medal.isReachedBy(counts.get(medal.getCategory())))
				.filter(medal -> !heldMedalIds.contains(medal.getId()))
				.sorted(Comparator.comparing(Medal::getCategory).thenComparingInt(Medal::getLevel))
				.toList();
	}
}
