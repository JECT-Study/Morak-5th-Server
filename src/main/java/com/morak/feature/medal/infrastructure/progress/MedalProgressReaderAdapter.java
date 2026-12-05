package com.morak.feature.medal.infrastructure.progress;

import com.morak.feature.certification.application.query.CertificationQuery;
import com.morak.feature.medal.application.port.out.MedalProgressReader;
import com.morak.feature.medal.domain.entity.MedalCategory;
import com.morak.feature.medal.domain.policy.MedalAward;
import com.morak.feature.participation.application.query.ParticipationQuery;
import com.morak.feature.participation.application.query.ParticipationQuery.CompletionCounts;
import java.util.Collection;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * 완주 계열은 참가 모듈, 개인 인증은 인증 모듈의 공개 조회 API로 센다. 완주 수와 개인 인증 수는 프로필의 누적 완주 횟수·개인 인증률
 * 분자와 같은 값이다(위키 §4.1).
 */
@Component
class MedalProgressReaderAdapter implements MedalProgressReader {

	private static final Set<MedalCategory> FROM_PARTICIPATION = EnumSet.of(MedalCategory.COMPLETION,
			MedalCategory.GROUP_COMPLETION, MedalCategory.HOST, MedalCategory.PERFECT_COMPLETION);

	private final ParticipationQuery participationQuery;
	private final CertificationQuery certificationQuery;

	MedalProgressReaderAdapter(ParticipationQuery participationQuery, CertificationQuery certificationQuery) {
		this.participationQuery = participationQuery;
		this.certificationQuery = certificationQuery;
	}

	@Override
	public Map<Long, Map<MedalCategory, Integer>> count(Collection<Long> userIds, Set<MedalCategory> categories) {
		Map<Long, Map<MedalCategory, Integer>> result = new HashMap<>();
		if (userIds.isEmpty()) {
			return result;
		}
		if (categories.contains(MedalCategory.CERTIFICATION)) {
			certificationQuery.findStatsByUserIds(userIds).forEach((userId, stats) ->
					countsOf(result, userId).put(MedalCategory.CERTIFICATION, stats.approvedCount()));
		}
		if (categories.stream().anyMatch(FROM_PARTICIPATION::contains)) {
			participationQuery.findCompletionCountsByUserIds(userIds, MedalAward.GROUP_MIN_MEMBERS)
					.forEach((userId, completions) -> putCompletions(countsOf(result, userId), completions, categories));
		}
		return result;
	}

	private static void putCompletions(Map<MedalCategory, Integer> counts, CompletionCounts completions,
			Set<MedalCategory> categories) {
		Map<MedalCategory, Integer> all = Map.of(
				MedalCategory.COMPLETION, completions.completedCount(),
				MedalCategory.GROUP_COMPLETION, completions.groupCompletedCount(),
				MedalCategory.HOST, completions.hostCompletedCount(),
				MedalCategory.PERFECT_COMPLETION, completions.perfectCompletedCount());
		all.forEach((category, count) -> {
			if (categories.contains(category)) {
				counts.put(category, count);
			}
		});
	}

	private static Map<MedalCategory, Integer> countsOf(Map<Long, Map<MedalCategory, Integer>> result, long userId) {
		return result.computeIfAbsent(userId, id -> new EnumMap<>(MedalCategory.class));
	}
}
