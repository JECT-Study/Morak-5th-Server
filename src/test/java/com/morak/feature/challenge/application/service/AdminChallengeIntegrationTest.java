package com.morak.feature.challenge.application.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.morak.common.exception.BusinessException;
import com.morak.feature.challenge.application.dto.result.AdminChallengeItem;
import com.morak.feature.challenge.domain.exception.ChallengeErrorCode;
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

/** 운영진의 마지막 날 되돌리기(D-60)를 실제 PostgreSQL(Testcontainers)로 검증한다. Docker가 실행 중이어야 한다. */
@SpringBootTest(properties = "morak.auth.jwt.secret=integration-test-secret-integration-test-secret")
class AdminChallengeIntegrationTest {

	private static final long ADMIN = 99L;
	private static final AtomicInteger INVITE_SEQ = new AtomicInteger(900);

	@TestConfiguration(proxyBeanMethods = false)
	static class Containers {

		@Bean
		@ServiceConnection
		PostgreSQLContainer postgres() {
			return new PostgreSQLContainer(DockerImageName.parse("postgres:latest"));
		}
	}

	@Autowired private JdbcClient jdbc;
	@Autowired private AdminChallengeService service;

	private final LocalDate today = LocalDate.now(ZoneId.of("Asia/Seoul"));

	@BeforeEach
	void clear() {
		jdbc.sql("DELETE FROM morak.participation_result").update();
		jdbc.sql("DELETE FROM morak.participation").update();
		jdbc.sql("DELETE FROM morak.challenge").update();
	}

	@Test
	void inProgressChallengeEndsTodayAndKeepsStartDate() {
		long challenge = challenge("IN_PROGRESS", today.minusDays(3), today.plusDays(20), "ACTIVE");

		service.moveToLastDay(ADMIN, challenge);
		service.moveToLastDay(ADMIN, challenge);

		assertState(challenge, "IN_PROGRESS", today.minusDays(3), today);
	}

	@Test
	void finalizingChallengeReturnsToInProgressAndReportsMissedDays() {
		long challenge = challenge("FINALIZING", today.minusDays(10), today.minusDays(3), "ACTIVE");

		AdminChallengeItem item = service.list().getFirst();
		assertEquals(true, item.movable());
		assertEquals(2, item.missedDays());

		service.moveToLastDay(ADMIN, challenge);

		assertState(challenge, "IN_PROGRESS", today.minusDays(10), today);
	}

	@Test
	void earlyEndedChallengeIsRejected() {
		long challenge = challenge("FINALIZING", today.minusDays(3), today, "EARLY_ENDED");

		assertEquals(false, service.list().getFirst().movable());
		assertRejected(challenge);
		assertState(challenge, "FINALIZING", today.minusDays(3), today);
	}

	@Test
	void endedChallengeIsRejectedAndNotListed() {
		long challenge = challenge("ENDED", today.minusDays(10), today.minusDays(1), "COMPLETED");

		assertEquals(List.of(), service.list());
		assertRejected(challenge);
		assertState(challenge, "ENDED", today.minusDays(10), today.minusDays(1));
	}

	private void assertRejected(long challenge) {
		BusinessException error = assertThrows(BusinessException.class, () -> service.moveToLastDay(ADMIN, challenge));
		assertEquals(ChallengeErrorCode.NOT_MOVABLE_TO_LAST_DAY, error.getErrorCode());
	}

	private long challenge(String status, LocalDate start, LocalDate end, String participationStatus) {
		long challenge = jdbc.sql("""
				INSERT INTO morak.challenge (owner_user_id, title, category, invite_code, status, start_date, end_date,
											duration_weeks, capacity, current_count, visibility, point_amount, created_at,
											updated_at)
				VALUES (1, '아침 독서', 'STUDY', :code, :status, :start, :end, 2, 5, 1, 'PUBLIC', 0, now(), now())
				RETURNING id
				""")
				.param("code", String.format("%06d", INVITE_SEQ.incrementAndGet()))
				.param("status", status)
				.param("start", start)
				.param("end", end)
				.query(Long.class)
				.single();
		jdbc.sql("""
				INSERT INTO morak.participation (challenge_id, user_id, role, status, point_status, deposit_amount,
												applied_at, joined_at)
				VALUES (:challenge, 1, 'HOST', :status, 'NONE', 0, now(), now())
				""")
				.param("challenge", challenge)
				.param("status", participationStatus)
				.update();
		return challenge;
	}

	private void assertState(long challenge, String status, LocalDate start, LocalDate end) {
		List<Object> state = jdbc.sql("SELECT status, start_date, end_date FROM morak.challenge WHERE id = :id")
				.param("id", challenge)
				.query((rs, rowNum) -> List.<Object>of(rs.getString("status"),
						rs.getObject("start_date", LocalDate.class), rs.getObject("end_date", LocalDate.class)))
				.single();
		assertEquals(List.of(status, start, end), state);
	}
}
