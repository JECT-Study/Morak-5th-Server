package com.morak.feature.medal.application.service;

import com.morak.feature.medal.application.command.MedalCommand;
import com.morak.feature.medal.application.port.out.MedalStore;
import com.morak.feature.medal.domain.policy.CompletionMedal;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 완주 메달 지급(위키 §4.1). 지급 기준은 호출한 쪽이 센 누적 완주 횟수다. 이미 받은 메달은 다시 주지 않는다.
 *
 * <p>TODO(D-51): 메달 이름·설명은 위키에 없는 임시 문구다.
 */
@Service
public class MedalCommandService implements MedalCommand {

	private final MedalStore store;

	public MedalCommandService(MedalStore store) {
		this.store = store;
	}

	@Override
	@Transactional(propagation = Propagation.MANDATORY)
	public List<String> grantCompletionMedals(long userId, int completedCount, long challengeId, Instant now) {
		List<CompletionMedal> reached = CompletionMedal.reachedBy(completedCount);
		if (reached.isEmpty()) {
			return List.of();
		}
		Set<String> earned = store.findEarnedCodes(userId);
		List<String> granted = reached.stream()
				.map(CompletionMedal::name)
				.filter(code -> !earned.contains(code))
				.toList();
		granted.forEach(code -> store.insertEarned(userId, code, challengeId, now));
		return granted;
	}
}
