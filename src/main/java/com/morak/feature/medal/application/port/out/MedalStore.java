package com.morak.feature.medal.application.port.out;

import java.time.Instant;
import java.util.List;
import java.util.Set;

/** 메달 저장소 포트. */
public interface MedalStore {

	/** 사용자가 이미 받은 메달 코드. */
	Set<String> findEarnedCodes(long userId);

	/** 사용자의 메달 지급 행을 만든다. 같은 (사용자, 메달, 챌린지)가 이미 있으면 만들지 않는다. 없는 메달 코드면 예외. */
	void insertEarned(long userId, String medalCode, long challengeId, Instant earnedAt);

	/** 전체 메달과 사용자의 획득 여부. 순서는 보장하지 않는다(보여 줄 때 완주 횟수로 정렬한다). */
	List<MedalRow> findAllWithEarned(long userId);

	/** @param earnedAt 받지 않았으면 null. 같은 메달을 여러 번 받은 행이 있으면 가장 이른 시각 */
	record MedalRow(String code, String name, String description, String iconUrl, Instant earnedAt) {}
}
