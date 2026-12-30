package com.morak.feature.home.infrastructure.persistence;

import com.morak.feature.certification.domain.vo.ExpelThreshold;
import com.morak.feature.home.application.port.out.HomeBannerStore;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** 다른 도메인 테이블은 읽기만 한다. DB의 DATETIME은 UTC다. */
@Component
class JdbcHomeBannerStore implements HomeBannerStore {

	private static final String CERTIFICATION_PREFIX = "CERTIFICATION_REJECTED:";

	private final JdbcClient jdbc;

	JdbcHomeBannerStore(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	@Override
	public List<News> findUnreadNews(long userId, LocalDateTime since) {
		// 인증 거절 알림은 이동 대상이 챌린지라, 인증 번호는 dedup_key("CERTIFICATION_REJECTED:{id}")에서 읽는다.
		return jdbc.sql("""
				SELECT n.id, n.type, n.dedup_key, ch.id AS challenge_id, ch.title, COALESCE(p.point_amount, 0) AS point_amount
				FROM morak.notification n
				JOIN morak.challenge ch ON n.target_type = 'CHALLENGE' AND ch.id = n.target_id
				LEFT JOIN morak.participation p ON p.challenge_id = ch.id AND p.user_id = n.recipient_user_id
				WHERE n.recipient_user_id = :userId AND n.read_at IS NULL AND n.created_at >= :since
					AND n.type IN ('EXPELLED', 'CERTIFICATION_REJECTED', 'PARTICIPATION_REJECTED',
						'CHALLENGE_DISCARDED', 'CHALLENGE_AUTO_DISCARDED', 'CHALLENGE_ENDED')
				ORDER BY n.id DESC
				""")
				.param("userId", userId)
				.param("since", since)
				.query((rs, rowNum) -> new News(rs.getLong("id"), rs.getString("type"), rs.getLong("challenge_id"),
						rs.getString("title"), certificationId(rs.getString("dedup_key")), rs.getInt("point_amount")))
				.list();
	}

	private static Long certificationId(String dedupKey) {
		return dedupKey != null && dedupKey.startsWith(CERTIFICATION_PREFIX)
				? Long.valueOf(dedupKey.substring(CERTIFICATION_PREFIX.length()))
				: null;
	}

	@Override
	public List<TodayChallenge> findTodayChallenges(long userId, LocalDate today) {
		return jdbc.sql("""
				SELECT ch.id, ch.title, ch.start_date, ch.end_date,
					EXISTS (SELECT 1 FROM morak.certification c
						WHERE c.participation_id = p.id AND c.cert_date = :today) AS submitted,
					(SELECT COUNT(*) FROM morak.certification c
						WHERE c.participation_id = p.id AND c.status IN ('FAILED', 'REJECTED')) AS fail_count
				FROM morak.participation p
				JOIN morak.challenge ch ON ch.id = p.challenge_id
				WHERE p.user_id = :userId AND p.status = 'ACTIVE' AND ch.status = 'IN_PROGRESS' AND ch.deleted_at IS NULL
					AND CAST(:today AS date) BETWEEN ch.start_date AND ch.end_date
				ORDER BY p.id
				""")
				.param("userId", userId)
				.param("today", today)
				.query((rs, rowNum) -> new TodayChallenge(rs.getLong("id"), rs.getString("title"),
						rs.getBoolean("submitted"),
						rs.getInt("fail_count") >= ExpelThreshold.of(rs.getObject("start_date", LocalDate.class),
								rs.getObject("end_date", LocalDate.class)) - 1))
				.list();
	}

	@Override
	public Optional<PendingApplications> findPendingApplications(long userId) {
		return jdbc.sql("""
				SELECT ch.id, ch.title, COUNT(*) AS pending
				FROM morak.participation host
				JOIN morak.challenge ch ON ch.id = host.challenge_id
				JOIN morak.participation a ON a.challenge_id = ch.id AND a.status = 'PENDING'
				WHERE host.user_id = :userId AND host.role = 'HOST' AND host.status = 'ACTIVE'
					AND ch.status IN ('RECRUITING', 'START_HELD') AND ch.deleted_at IS NULL
				GROUP BY ch.id, ch.title
				ORDER BY MIN(a.id)
				LIMIT 1
				""")
				.param("userId", userId)
				.query((rs, rowNum) -> new PendingApplications(rs.getLong("id"), rs.getString("title"), rs.getInt("pending")))
				.optional();
	}

	@Override
	public Optional<Upcoming> findUpcoming(long userId, LocalDate today) {
		return jdbc.sql("""
				SELECT ch.id, ch.title, ch.start_date
				FROM morak.participation p
				JOIN morak.challenge ch ON ch.id = p.challenge_id
				WHERE p.user_id = :userId AND p.status = 'ACTIVE' AND ch.status = 'RECRUITING' AND ch.deleted_at IS NULL
					AND ch.start_date > :today
				ORDER BY ch.start_date, p.id
				LIMIT 1
				""")
				.param("userId", userId)
				.param("today", today)
				.query((rs, rowNum) -> new Upcoming(rs.getLong("id"), rs.getString("title"),
						rs.getObject("start_date", LocalDate.class)))
				.optional();
	}
}
