package com.morak.feature.certification.infrastructure.persistence;

import com.morak.feature.certification.application.port.out.CertificationTimelineStore;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** 인증 날짜 이동(D-60). DB의 DATETIME은 UTC다. */
@Component
class JdbcCertificationTimelineStore implements CertificationTimelineStore {

	/** (participation_id, cert_date) 유니크는 행마다 검사하므로, 겹치지 않는 먼 날짜로 한 번 보냈다가 옮긴다. */
	private static final int PARKING_DAYS = 1_000_000;

	private final JdbcClient jdbc;

	JdbcCertificationTimelineStore(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	@Override
	public boolean hasPending(long challengeId) {
		return jdbc.sql("SELECT EXISTS (SELECT 1 FROM morak.certification"
				+ " WHERE challenge_id = :challengeId AND status = 'PENDING')")
				.param("challengeId", challengeId)
				.query(Boolean.class)
				.single();
	}

	@Override
	public void shift(long challengeId, int days, Instant now) {
		jdbc.sql("UPDATE morak.certification SET cert_date = cert_date + CAST(:parking AS integer)"
				+ " WHERE challenge_id = :challengeId")
				.param("parking", PARKING_DAYS)
				.param("challengeId", challengeId)
				.update();
		// 판정 마감(judge_due_at) 등 인증 날짜에 따른 시각도 같은 만큼 옮긴다. NULL은 NULL로 남는다.
		jdbc.sql("""
				UPDATE morak.certification SET
					cert_date = cert_date - CAST(:parking AS integer) + CAST(:days AS integer),
					submitted_at = submitted_at + make_interval(days => CAST(:days AS integer)),
					judged_at = judged_at + make_interval(days => CAST(:days AS integer)),
					judge_due_at = judge_due_at + make_interval(days => CAST(:days AS integer)),
					last_reminded_at = last_reminded_at + make_interval(days => CAST(:days AS integer)),
					updated_at = :now
				WHERE challenge_id = :challengeId
				""")
				.param("parking", PARKING_DAYS)
				.param("days", days)
				.param("now", utc(now))
				.param("challengeId", challengeId)
				.update();
	}

	@Override
	public void deleteMissed(long challengeId, LocalDate certDate) {
		jdbc.sql("""
				DELETE FROM morak.certification
				WHERE challenge_id = :challengeId AND cert_date = :certDate AND status = 'FAILED' AND submitted_at IS NULL
				""")
				.param("challengeId", challengeId)
				.param("certDate", certDate)
				.update();
	}

	@Override
	public int fillSuccess(long challengeId, LocalDate from, LocalDate through, Instant now) {
		// 제출 시각은 그 날 KST 정오(UTC 03:00)로 둔다.
		return jdbc.sql("""
				INSERT INTO morak.certification
					(challenge_id, participation_id, cert_date, content, status, submitted_at, judged_at, updated_at)
				SELECT p.challenge_id, p.id, d.day::date, '운영진이 날짜를 옮기며 채운 인증', 'AUTO_APPROVED',
					d.day::date + time '03:00', :now, :now
				FROM morak.participation p
				CROSS JOIN generate_series(CAST(:from AS date), CAST(:through AS date), interval '1 day') AS d(day)
				WHERE p.challenge_id = :challengeId AND p.status = 'ACTIVE'
				ON CONFLICT (participation_id, cert_date) DO NOTHING
				""")
				.param("challengeId", challengeId)
				.param("from", from)
				.param("through", through)
				.param("now", utc(now))
				.update();
	}

	private static LocalDateTime utc(Instant instant) {
		return LocalDateTime.ofInstant(instant, ZoneOffset.UTC);
	}
}
