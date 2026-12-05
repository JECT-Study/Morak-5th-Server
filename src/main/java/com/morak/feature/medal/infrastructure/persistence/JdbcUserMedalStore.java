package com.morak.feature.medal.infrastructure.persistence;

import com.morak.feature.medal.application.port.out.UserMedalStore;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
class JdbcUserMedalStore implements UserMedalStore {

	private final JdbcClient jdbc;

	JdbcUserMedalStore(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	@Override
	public Map<Long, Set<Long>> findMedalIds(Collection<Long> userIds) {
		Map<Long, Set<Long>> result = new HashMap<>();
		if (userIds.isEmpty()) {
			return result;
		}
		jdbc.sql("SELECT user_id, medal_id FROM morak.user_medal WHERE user_id IN (:userIds)")
				.param("userIds", userIds)
				.query((rs, rowNum) -> result.computeIfAbsent(rs.getLong("user_id"), id -> new HashSet<>())
						.add(rs.getLong("medal_id")))
				.list();
		return result;
	}

	@Override
	public Map<Long, Instant> findEarnedAt(long userId) {
		Map<Long, Instant> result = new HashMap<>();
		jdbc.sql("SELECT medal_id, earned_at FROM morak.user_medal WHERE user_id = :userId")
				.param("userId", userId)
				.query((rs, rowNum) -> result.put(rs.getLong("medal_id"),
						rs.getObject("earned_at", LocalDateTime.class).toInstant(ZoneOffset.UTC)))
				.list();
		return result;
	}

	/** 같은 메달을 동시에 넣으면 uk_user_medal이 하나만 남기고, 뒤에 넣는 쪽은 ON CONFLICT로 조용히 건너뛴다. */
	@Override
	public boolean save(long userId, long medalId, long challengeId, Instant earnedAt) {
		return jdbc.sql("""
				INSERT INTO morak.user_medal (user_id, medal_id, challenge_id, earned_at)
				VALUES (:userId, :medalId, :challengeId, :earnedAt)
				ON CONFLICT (user_id, medal_id) DO NOTHING
				""")
				.param("userId", userId)
				.param("medalId", medalId)
				.param("challengeId", challengeId)
				.param("earnedAt", LocalDateTime.ofInstant(earnedAt, ZoneOffset.UTC))
				.update() == 1;
	}
}
