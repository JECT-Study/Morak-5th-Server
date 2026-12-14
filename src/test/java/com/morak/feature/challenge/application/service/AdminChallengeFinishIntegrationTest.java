package com.morak.feature.challenge.application.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.morak.common.exception.BusinessException;
import com.morak.feature.challenge.domain.exception.ChallengeErrorCode;
import com.morak.feature.point.application.service.PointService;
import com.morak.feature.point.domain.entity.PointGrantReason;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/** 운영진의 챌린지 끝내기와 즉시 정산(D-60)을 실제 PostgreSQL(Testcontainers)로 검증한다. Docker가 실행 중이어야 한다. */
@SpringBootTest(properties = "morak.auth.jwt.secret=integration-test-secret-integration-test-secret")
class AdminChallengeFinishIntegrationTest {

	private static final long ADMIN = 99L;
	private static final AtomicInteger INVITE_SEQ = new AtomicInteger(800_000);

	@TestConfiguration(proxyBeanMethods = false)
	static class Containers {

		@Bean
		@ServiceConnection
		PostgreSQLContainer postgres() {
			return new PostgreSQLContainer(DockerImageName.parse("postgres:latest"));
		}
	}

	@Autowired private JdbcClient jdbc;
	@Autowired private PointService points;
	@Autowired private AdminChallengeService service;

	private final LocalDate today = LocalDate.now(ZoneId.of("Asia/Seoul"));
	private final LocalDate start = today.minusDays(6);

	@BeforeEach
	void clear() {
		for (String table : List.of("user_medal", "notification", "participation_result", "certification",
				"participation", "challenge", "point_transaction", "point_account", "wood_transaction", "wood_account")) {
			jdbc.sql("DELETE FROM morak." + table).update();
		}
	}

	@Test
	void pendingCertificationBlocksFinishThenApprovalSettlesAtOnce() {
		long challenge = challenge(today);
		long tester = participant(challenge, 1, "HOST");
		long second = participant(challenge, 2, "MEMBER");
		long third = participant(challenge, 3, "MEMBER");
		for (long member : List.of(tester, second, third)) {
			for (LocalDate day = start; day.isBefore(today); day = day.plusDays(1)) {
				certification(challenge, member, day, "APPROVED");
			}
		}
		certification(challenge, tester, today, "PENDING");

		assertRejected(challenge, ChallengeErrorCode.PENDING_CERTIFICATIONS);
		assertEquals("IN_PROGRESS", status(challenge));
		assertEquals(today, endDate(challenge));
		assertEquals(0, settledCount());

		jdbc.sql("UPDATE morak.certification SET status = 'APPROVED' WHERE status = 'PENDING'").update();
		assertTrue(service.finish(ADMIN, challenge).ended());

		assertEquals("ENDED", status(challenge));
		assertEquals(today.minusDays(1), endDate(challenge));
		assertEquals(3, settledCount());
		// 오늘 인증하지 않은 두 사람도 성공으로 채워 팀 달성률이 깎이지 않는다.
		assertEquals(21L, jdbc.sql("SELECT sum(approved_count) FROM morak.participation_result")
				.query(Long.class).single());
		assertRejected(challenge, ChallengeErrorCode.NOT_FINISHABLE);
		assertEquals(3, settledCount());
	}

	@Test
	void challengeBeforeItsLastDayCannotBeFinished() {
		long challenge = challenge(today.plusDays(1));
		participant(challenge, 1, "HOST");

		assertRejected(challenge, ChallengeErrorCode.NOT_FINISHABLE);
		assertEquals("IN_PROGRESS", status(challenge));
		assertEquals(today.plusDays(1), endDate(challenge));
	}

	private void assertRejected(long challenge, ChallengeErrorCode code) {
		BusinessException error = assertThrows(BusinessException.class, () -> service.finish(ADMIN, challenge));
		assertEquals(code, error.getErrorCode());
	}

	private long challenge(LocalDate end) {
		return jdbc.sql("""
				INSERT INTO morak.challenge (owner_user_id, title, category, visibility, invite_code, status, start_date,
											end_date, duration_weeks, capacity, current_count, point_amount, created_at, updated_at)
				VALUES (1, '매일 30분 공부', 'STUDY', 'PUBLIC', :code, 'IN_PROGRESS', :start, :end, 1, 10, 3, 5000,
						now(), now())
				RETURNING id
				""")
				.param("code", String.valueOf(INVITE_SEQ.incrementAndGet()))
				.param("start", start)
				.param("end", end)
				.query(Long.class)
				.single();
	}

	private long participant(long challenge, long userId, String role) {
		long participation = jdbc.sql("""
				INSERT INTO morak.participation (challenge_id, user_id, role, status, point_status, deposit_amount,
												applied_at, joined_at)
				VALUES (:challenge, :user, :role, 'ACTIVE', 'HELD', 5000, now(), now())
				RETURNING id
				""")
				.param("challenge", challenge)
				.param("user", userId)
				.param("role", role)
				.query(Long.class)
				.single();
		points.grant(userId, PointGrantReason.SIGNUP_GIFT, 10_000, "FINISH-SIGNUP:" + participation);
		points.deposit(userId, participation, "매일 30분 공부", 5_000);
		return participation;
	}

	private void certification(long challenge, long participation, LocalDate date, String status) {
		jdbc.sql("""
				INSERT INTO morak.certification (challenge_id, participation_id, cert_date, status, submitted_at, updated_at)
				VALUES (:challenge, :participation, :date, :status, now(), now())
				""")
				.param("challenge", challenge)
				.param("participation", participation)
				.param("date", date)
				.param("status", status)
				.update();
	}

	private String status(long challenge) {
		return jdbc.sql("SELECT status FROM morak.challenge WHERE id = :id").param("id", challenge)
				.query(String.class).single();
	}

	private LocalDate endDate(long challenge) {
		return jdbc.sql("SELECT end_date FROM morak.challenge WHERE id = :id").param("id", challenge)
				.query(LocalDate.class).single();
	}

	private long settledCount() {
		return jdbc.sql("SELECT count(*) FROM morak.point_transaction WHERE type = 'SETTLE'").query(Long.class).single();
	}
}
