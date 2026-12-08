package com.morak.feature.certification.infrastructure.persistence;

import com.morak.feature.certification.application.port.out.CertificationMemberRecordStore;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** 팀원 기록 패널의 인증 기록 조회. */
@Component
class JdbcCertificationMemberRecordStore implements CertificationMemberRecordStore {

	private final JdbcClient jdbc;

	JdbcCertificationMemberRecordStore(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	@Override
	public List<Row> findByParticipation(long participationId) {
		return jdbc.sql("""
				SELECT c.id, c.cert_date, c.status, ci.image_key, c.submitted_at
				FROM morak.certification c
				LEFT JOIN morak.certification_image ci ON ci.certification_id = c.id AND ci.sort_order = 0
				WHERE c.participation_id = :participationId
				ORDER BY c.cert_date DESC, c.id DESC
				""")
				.param("participationId", participationId)
				.query((rs, rowNum) -> {
					LocalDateTime submittedAt = rs.getObject("submitted_at", LocalDateTime.class);
					return new Row(rs.getLong("id"), rs.getObject("cert_date", java.time.LocalDate.class),
							rs.getString("status"), rs.getString("image_key"),
							submittedAt == null ? null : submittedAt.toInstant(ZoneOffset.UTC));
				})
				.list();
	}
}
