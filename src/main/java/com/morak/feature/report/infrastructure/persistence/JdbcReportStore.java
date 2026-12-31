package com.morak.feature.report.infrastructure.persistence;

import com.morak.feature.report.application.port.out.ReportStore;
import com.morak.feature.report.application.port.out.ReportTargetReader.Target;
import com.morak.feature.report.domain.vo.ReportReason;
import com.morak.feature.report.domain.vo.ReportTargetType;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** 신고 저장·조회. DB의 DATETIME은 UTC다. */
@Component
class JdbcReportStore implements ReportStore {

	private final JdbcClient jdbc;

	JdbcReportStore(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	@Override
	public Optional<Long> findId(long reporterUserId, UUID requestId) {
		return jdbc.sql("SELECT id FROM morak.report WHERE reporter_user_id = :reporter AND request_id = :requestId")
				.param("reporter", reporterUserId)
				.param("requestId", requestId)
				.query(Long.class)
				.optional();
	}

	@Override
	public long save(NewReport report) {
		Target target = report.target();
		return jdbc.sql("""
				INSERT INTO morak.report (reporter_user_id, request_id, target_type, target_id, reason, detail,
					target_user_id, target_nickname, challenge_id, challenge_title, target_content, target_image_ref,
					target_at, cert_date, certification_id, created_at)
				VALUES (:reporter, :requestId, :type, :targetId, :reason, :detail, :targetUser, :nickname,
					:challengeId, :challengeTitle, :content, :imageRef, :targetAt, :certDate, :certificationId,
					:createdAt)
				ON CONFLICT (reporter_user_id, request_id) DO NOTHING
				RETURNING id
				""")
				.param("reporter", report.reporterUserId())
				.param("requestId", report.requestId())
				.param("type", report.type().name())
				.param("targetId", report.targetId())
				.param("reason", report.reason().name())
				.param("detail", report.detail(), Types.VARCHAR)
				.param("targetUser", target.userId())
				.param("nickname", target.nickname(), Types.VARCHAR)
				.param("challengeId", target.challengeId(), Types.BIGINT)
				.param("challengeTitle", target.challengeTitle(), Types.VARCHAR)
				.param("content", target.content(), Types.VARCHAR)
				.param("imageRef", target.imageRef(), Types.VARCHAR)
				.param("targetAt", utc(target.targetAt()), Types.TIMESTAMP)
				.param("certDate", target.certDate(), Types.DATE)
				.param("certificationId", target.certificationId(), Types.BIGINT)
				.param("createdAt", utc(report.createdAt()))
				.query(Long.class)
				.optional()
				// 같은 요청이 동시에 들어와 먼저 저장된 경우다.
				.orElseGet(() -> findId(report.reporterUserId(), report.requestId()).orElseThrow());
	}

	@Override
	public List<Summary> find(ReportTargetType type, Long beforeId, int limit) {
		StringBuilder sql = new StringBuilder("""
				SELECT r.id, r.target_type, r.reason, u.nickname AS reporter_nickname, r.target_user_id,
					r.target_nickname, r.challenge_title, r.created_at
				FROM morak.report r
				LEFT JOIN morak.users u ON u.id = r.reporter_user_id
				WHERE 1 = 1
				""");
		if (type != null) {
			sql.append("AND r.target_type = :type ");
		}
		if (beforeId != null) {
			sql.append("AND r.id < :beforeId ");
		}
		var spec = jdbc.sql(sql.append("ORDER BY r.id DESC LIMIT :limit").toString()).param("limit", limit);
		if (type != null) {
			spec = spec.param("type", type.name());
		}
		if (beforeId != null) {
			spec = spec.param("beforeId", beforeId);
		}
		return spec.query((rs, rowNum) -> new Summary(rs.getLong("id"),
						ReportTargetType.valueOf(rs.getString("target_type")), ReportReason.valueOf(rs.getString("reason")),
						rs.getString("reporter_nickname"), rs.getLong("target_user_id"), rs.getString("target_nickname"),
						rs.getString("challenge_title"), instant(rs, "created_at")))
				.list();
	}

	@Override
	public int count(ReportTargetType type) {
		if (type == null) {
			return jdbc.sql("SELECT COUNT(*) FROM morak.report").query(Integer.class).single();
		}
		return jdbc.sql("SELECT COUNT(*) FROM morak.report WHERE target_type = :type")
				.param("type", type.name())
				.query(Integer.class)
				.single();
	}

	@Override
	public Optional<Stored> findById(long reportId) {
		return jdbc.sql("""
				SELECT r.*, u.nickname AS reporter_nickname
				FROM morak.report r
				LEFT JOIN morak.users u ON u.id = r.reporter_user_id
				WHERE r.id = :id
				""")
				.param("id", reportId)
				.query((rs, rowNum) -> new Stored(rs.getLong("id"), rs.getLong("reporter_user_id"),
						rs.getString("reporter_nickname"), ReportTargetType.valueOf(rs.getString("target_type")),
						rs.getLong("target_id"), ReportReason.valueOf(rs.getString("reason")), rs.getString("detail"),
						new Target(rs.getLong("target_user_id"), rs.getString("target_nickname"),
								rs.getObject("challenge_id", Long.class), rs.getString("challenge_title"),
								rs.getString("target_content"), rs.getString("target_image_ref"), instant(rs, "target_at"),
								rs.getObject("cert_date", LocalDate.class), rs.getObject("certification_id", Long.class)),
						instant(rs, "created_at")))
				.optional();
	}

	private static LocalDateTime utc(Instant instant) {
		return instant == null ? null : LocalDateTime.ofInstant(instant, ZoneOffset.UTC);
	}

	private static Instant instant(ResultSet rs, String column) throws SQLException {
		LocalDateTime value = rs.getObject(column, LocalDateTime.class);
		return value == null ? null : value.toInstant(ZoneOffset.UTC);
	}
}
