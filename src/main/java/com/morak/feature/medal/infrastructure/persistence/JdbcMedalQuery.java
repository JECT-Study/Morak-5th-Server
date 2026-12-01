package com.morak.feature.medal.infrastructure.persistence;

import com.morak.feature.medal.application.port.out.MedalIconUrls;
import com.morak.feature.medal.application.query.MedalQuery;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
public class JdbcMedalQuery implements MedalQuery {

	private final JdbcClient jdbc;
	private final MedalIconUrls iconUrls;

	public JdbcMedalQuery(JdbcClient jdbc, MedalIconUrls iconUrls) {
		this.jdbc = jdbc;
		this.iconUrls = iconUrls;
	}

	@Override
	public Map<Long, List<MedalInfo>> findEarnedByUserIds(Collection<Long> userIds) {
		Map<Long, List<MedalInfo>> result = new LinkedHashMap<>();
		if (userIds.isEmpty()) {
			return result;
		}
		// 종류마다 가장 높은 레벨 하나만 고른다. 같은 메달은 사용자당 한 번만 저장된다(uk_user_medal).
		jdbc.sql("""
				SELECT user_id, code, category, level, name, icon_key
				FROM (
					SELECT DISTINCT ON (um.user_id, m.category)
						um.user_id, m.code, m.category, m.level, m.name, m.icon_key, um.earned_at, m.id AS medal_id
					FROM morak.user_medal um
					JOIN morak.medal m ON m.id = um.medal_id
					WHERE um.user_id IN (:userIds)
					ORDER BY um.user_id, m.category, m.level DESC, um.earned_at
				) highest
				ORDER BY user_id, earned_at, medal_id
				""")
				.param("userIds", userIds)
				.query((rs, rowNum) -> {
					result.computeIfAbsent(rs.getLong("user_id"), id -> new ArrayList<>())
							.add(new MedalInfo(rs.getString("code"), rs.getString("category"), rs.getInt("level"),
									rs.getString("name"), iconUrls.urlOf(rs.getString("icon_key"))));
					return null;
				})
				.list();
		return result;
	}
}
