package com.morak.feature.certification.infrastructure.persistence;

import com.morak.feature.certification.application.port.out.CertificationFeedStore;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** 인증 피드 조회. DB의 DATETIME은 UTC다. */
@Component
class JdbcCertificationFeedStore implements CertificationFeedStore {

	private final JdbcClient jdbc;

	JdbcCertificationFeedStore(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	@Override
	public List<FeedRow> find(long challengeId, LocalDate certDate, long viewerParticipationId, long viewerUserId) {
		return jdbc.sql("""
				SELECT c.id, c.participation_id, c.status, c.submitted_at, ci.image_key, c.content,
					(SELECT COUNT(*) FROM morak.certification_reaction r
						WHERE r.certification_id = c.id AND r.reaction_type = 'LIKE') AS like_count,
					EXISTS (SELECT 1 FROM morak.certification_reaction r
						WHERE r.certification_id = c.id AND r.reaction_type = 'LIKE' AND r.user_id = :viewerUser) AS liked
				FROM morak.certification c
				LEFT JOIN morak.certification_image ci ON ci.certification_id = c.id AND ci.sort_order = 0
				WHERE c.challenge_id = :challengeId AND c.cert_date = :certDate
				AND (c.status IN ('APPROVED', 'AUTO_APPROVED')
					OR (c.participation_id = :viewer AND c.status <> 'FAILED'))
				AND NOT EXISTS (SELECT 1 FROM morak.participation p JOIN morak.users u ON u.id = p.user_id
					WHERE p.id = c.participation_id AND u.records_purged_at IS NOT NULL)
				ORDER BY c.submitted_at, c.id
				""")
				.param("challengeId", challengeId)
				.param("certDate", certDate)
				.param("viewer", viewerParticipationId)
				.param("viewerUser", viewerUserId)
				.query((rs, rowNum) -> {
					LocalDateTime submittedAt = rs.getObject("submitted_at", LocalDateTime.class);
					return new FeedRow(rs.getLong("id"), rs.getLong("participation_id"), rs.getString("status"),
							submittedAt == null ? null : submittedAt.toInstant(ZoneOffset.UTC), rs.getString("image_key"),
							rs.getInt("like_count"), rs.getBoolean("liked"), rs.getString("content"));
				})
				.list();
	}

	@Override
	public Optional<DetailRow> findDetail(long challengeId, long certificationId) {
		// 판정자 역할·닉네임은 운영진 검수 상세처럼 같은 쿼리에서 붙인다. 참가는 (challenge_id, user_id) 유니크라 1행이다.
		return jdbc.sql("""
				SELECT c.id, c.participation_id, c.cert_date, c.status, c.submitted_at, ci.image_key, c.judged_by,
					ch.point_amount > 0 AS judged_by_admin, jp.role AS judge_role, ju.nickname AS judge_nickname,
					c.judged_at, c.reject_reason, c.content
				FROM morak.certification c
				JOIN morak.challenge ch ON ch.id = c.challenge_id
				LEFT JOIN morak.certification_image ci ON ci.certification_id = c.id AND ci.sort_order = 0
				LEFT JOIN morak.participation jp ON jp.challenge_id = c.challenge_id AND jp.user_id = c.judged_by
				LEFT JOIN morak.users ju ON ju.id = c.judged_by
				WHERE c.id = :id AND c.challenge_id = :challengeId
				AND NOT EXISTS (SELECT 1 FROM morak.participation p JOIN morak.users u ON u.id = p.user_id
					WHERE p.id = c.participation_id AND u.records_purged_at IS NOT NULL)
				""")
				.param("id", certificationId)
				.param("challengeId", challengeId)
				.query((rs, rowNum) -> new DetailRow(rs.getLong("id"), rs.getLong("participation_id"),
						rs.getObject("cert_date", LocalDate.class), rs.getString("status"), instant(rs, "submitted_at"),
						rs.getString("image_key"), rs.getObject("judged_by", Long.class), rs.getBoolean("judged_by_admin"),
						rs.getString("judge_role"), rs.getString("judge_nickname"), instant(rs, "judged_at"),
						rs.getString("reject_reason"), rs.getString("content")))
				.optional();
	}

	private static Instant instant(ResultSet rs, String column) throws SQLException {
		LocalDateTime value = rs.getObject(column, LocalDateTime.class);
		return value == null ? null : value.toInstant(ZoneOffset.UTC);
	}
}
