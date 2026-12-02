package com.morak.feature.medal.infrastructure.persistence;

import com.morak.feature.medal.application.port.out.MedalStore;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** 메달 엔티티가 생기기 전까지의 JDBC 구현. 시각 컬럼은 UTC다(위키 §3). */
@Component
public class JdbcMedalStore implements MedalStore {

	private final JdbcClient jdbc;

	public JdbcMedalStore(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	@Override
	public Set<String> findEarnedCodes(long userId) {
		return new HashSet<>(jdbc.sql("""
				SELECT m.code FROM morak.user_medal um
				JOIN morak.medal m ON m.id = um.medal_id
				WHERE um.user_id = :userId
				""")
				.param("userId", userId)
				.query(String.class)
				.list());
	}

	@Override
	public void insertEarned(long userId, String medalCode, long challengeId, Instant earnedAt) {
		// 같은 사용자·메달은 챌린지가 달라도 한 번만 준다(기존 메달 유지, 누적 최대 7종).
		int inserted = jdbc.sql("""
				INSERT INTO morak.user_medal (user_id, medal_id, challenge_id, earned_at)
				SELECT :userId, m.id, :challengeId, :earnedAt FROM morak.medal m
				WHERE m.code = :code
				AND NOT EXISTS (
					SELECT 1 FROM morak.user_medal um WHERE um.user_id = :userId AND um.medal_id = m.id)
				""")
				.param("userId", userId)
				.param("challengeId", challengeId)
				.param("earnedAt", LocalDateTime.ofInstant(earnedAt, ZoneOffset.UTC))
				.param("code", medalCode)
				.update();
		if (inserted == 0 && !findEarnedCodes(userId).contains(medalCode)) {
			throw new IllegalStateException("등록되지 않은 메달 코드입니다: " + medalCode);
		}
	}

	@Override
	public List<MedalRow> findAllWithEarned(long userId) {
		return jdbc.sql("""
				SELECT m.code, m.name, m.description, m.icon_url, MIN(um.earned_at) AS earned_at
				FROM morak.medal m
				LEFT JOIN morak.user_medal um ON um.medal_id = m.id AND um.user_id = :userId
				GROUP BY m.id, m.code, m.name, m.description, m.icon_url
				ORDER BY m.id
				""")
				.param("userId", userId)
				.query((rs, rowNum) -> {
					LocalDateTime earnedAt = rs.getObject("earned_at", LocalDateTime.class);
					return new MedalRow(rs.getString("code"), rs.getString("name"), rs.getString("description"),
							rs.getString("icon_url"), earnedAt == null ? null : earnedAt.toInstant(ZoneOffset.UTC));
				})
				.list();
	}
}
