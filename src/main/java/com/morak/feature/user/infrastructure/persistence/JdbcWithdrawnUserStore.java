package com.morak.feature.user.infrastructure.persistence;

import com.morak.feature.user.application.port.out.WithdrawnUserStore;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
class JdbcWithdrawnUserStore implements WithdrawnUserStore {

	private final JdbcClient jdbc;

	JdbcWithdrawnUserStore(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	@Override
	public List<Long> findPurgeTargets(LocalDateTime cutoff) {
		return jdbc.sql("""
				SELECT id FROM morak.users
				WHERE status = 'WITHDRAWN' AND records_purged_at IS NULL AND deleted_at <= :cutoff
				ORDER BY deleted_at, id
				""")
				.param("cutoff", cutoff)
				.query(Long.class)
				.list();
	}

	@Override
	public void markPurged(long userId, LocalDateTime purgedAt) {
		jdbc.sql("UPDATE morak.users SET records_purged_at = :purgedAt WHERE id = :id")
				.param("purgedAt", purgedAt)
				.param("id", userId)
				.update();
	}
}
