package com.morak.feature.medal.domain.policy;

import java.util.Arrays;
import java.util.List;

/**
 * 누적 완주 횟수로 받는 메달(위키 §4.1). 완주 1·3·5·10·20·30·50회에 1-1, 1-2, 1-3, 2-1, 2-2, 2-3, 3 메달을 준다.
 * 한 번 받은 메달은 유지되고(누적 최대 7종) 다른 메달로 대체되지 않는다.
 *
 * <p>코드는 {@code medal.code} 값이다. 마이그레이션이 같은 코드로 7종을 넣는다.
 */
public enum CompletionMedal {
	COMPLETE_1(1),
	COMPLETE_3(3),
	COMPLETE_5(5),
	COMPLETE_10(10),
	COMPLETE_20(20),
	COMPLETE_30(30),
	COMPLETE_50(50);

	private final int requiredCompletedCount;

	CompletionMedal(int requiredCompletedCount) {
		this.requiredCompletedCount = requiredCompletedCount;
	}

	public int requiredCompletedCount() {
		return requiredCompletedCount;
	}

	/** 누적 완주 횟수가 {@code completedCount}일 때 받아야 하는 메달 전부(횟수가 적은 순). */
	public static List<CompletionMedal> reachedBy(int completedCount) {
		return Arrays.stream(values())
				.filter(medal -> medal.requiredCompletedCount <= completedCount)
				.toList();
	}
}
