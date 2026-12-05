package com.morak.feature.medal.application.port.out;

import java.time.Instant;
import java.util.Collection;
import java.util.Map;
import java.util.Set;

/** 사용자가 받은 메달(user_medal) 저장소. */
public interface UserMedalStore {

	/** userId -> 받은 메달 ID. 받은 메달이 없는 사용자는 결과에 없다. */
	Map<Long, Set<Long>> findMedalIds(Collection<Long> userIds);

	/** 사용자가 받은 메달 ID -> 받은 시각. 받은 메달이 없으면 빈 맵이다. */
	Map<Long, Instant> findEarnedAt(long userId);

	/**
	 * 받은 메달을 저장한다. 이미 받은 메달이면 저장하지 않고 false다. 다른 트랜잭션이 같은 메달을 넣는 중이면 그 트랜잭션이 끝날 때까지
	 * 기다렸다가, 커밋됐으면 false, 롤백됐으면 저장한다.
	 */
	boolean save(long userId, long medalId, long challengeId, Instant earnedAt);
}
