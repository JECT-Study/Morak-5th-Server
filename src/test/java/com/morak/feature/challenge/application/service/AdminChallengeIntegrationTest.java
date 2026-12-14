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
		jdbc.sql("DELETE FROM morak.certification").update();
		jdbc.sql("DELETE FROM morak.participation_result").update();
		jdbc.sql("DELETE FROM morak.participation").update();
		jdbc.sql("DELETE FROM morak.challenge").update();
	}

	@Test
	void fastForwardKeepsLengthShiftsRecordsAndFillsSkippedDays() {
		// 30일 챌린지의 4일째. 26일을 앞당겨 30일째로 만든다.
		LocalDate start = today.minusDays(3);
		long challenge = challenge("IN_PROGRESS", start, today.plusDays(26), "ACTIVE");
		long host = participationId(challenge, 1L);
		long expelled = expelledMember(challenge, 2L, today.minusDays(1));
		certification(challenge, host, start, "APPROVED");
		certification(challenge, host, start.plusDays(1), "FAILED");
		certification(challenge, host, start.plusDays(2), "APPROVED");
		certification(challenge, host, today, "PENDING");
		certification(challenge, expelled, start, "APPROVED");

		assertEquals(-26, service.list().getFirst().shiftDays());
		service.moveToLastDay(ADMIN, challenge);
		service.moveToLastDay(ADMIN, challenge);

		LocalDate newStart = today.minusDays(29);
		assertState(challenge, "IN_PROGRESS", newStart, today);
		// 시작일부터 어제까지 29일이 모두 채워지고 오늘은 비어 있다. 실제 실패와 판정 대기는 옮겨지기만 한다.
		assertEquals(29, count("participation_id = " + host));
		assertEquals("APPROVED", statusOn(host, newStart));
		assertEquals("FAILED", statusOn(host, newStart.plusDays(1)));
		assertEquals("PENDING", statusOn(host, newStart.plusDays(3)));
		assertEquals("AUTO_APPROVED", statusOn(host, today.minusDays(1)));
		assertEquals(25, count("participation_id = " + host + " AND status = 'AUTO_APPROVED'"));
		assertEquals(0, count("cert_date >= DATE '" + today + "'"));
		// 퇴장자는 채우지 않고 퇴장 날짜와 기존 인증만 옮긴다.
		assertEquals(1, count("participation_id = " + expelled));
		assertEquals(today.minusDays(27), jdbc.sql("SELECT ended_at::date FROM morak.participation WHERE id = :id")
				.param("id", expelled).query(LocalDate.class).single());
	}

	@Test
	void endedPeriodMovesForwardAndReopensToday() {
		// 3일 전에 끝난 10일 챌린지. 마지막 날은 미제출이었다.
		LocalDate start = today.minusDays(12);
		long challenge = challenge("FINALIZING", start, today.minusDays(3), "ACTIVE");
		long host = participationId(challenge, 1L);
		for (int day = 0; day < 9; day++) {
			certification(challenge, host, start.plusDays(day), "APPROVED");
		}
		certification(challenge, host, today.minusDays(3), "FAILED");

		AdminChallengeItem item = service.list().getFirst();
		assertEquals(true, item.movable());
		assertEquals(3, item.shiftDays());
		service.moveToLastDay(ADMIN, challenge);

		assertState(challenge, "IN_PROGRESS", today.minusDays(9), today);
		assertEquals(9, count("participation_id = " + host));
		assertEquals(9, count("participation_id = " + host + " AND status = 'APPROVED'"));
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

	private long participationId(long challenge, long userId) {
		return jdbc.sql("SELECT id FROM morak.participation WHERE challenge_id = :c AND user_id = :u")
				.param("c", challenge).param("u", userId).query(Long.class).single();
	}

	private long expelledMember(long challenge, long userId, LocalDate endedOn) {
		return jdbc.sql("""
				INSERT INTO morak.participation (challenge_id, user_id, role, status, point_status, deposit_amount,
												applied_at, joined_at, ended_at)
				VALUES (:challenge, :user, 'MEMBER', 'EXPELLED', 'NONE', 0, now(), now(), :ended::date + time '03:00')
				RETURNING id
				""")
				.param("challenge", challenge)
				.param("user", userId)
				.param("ended", endedOn)
				.query(Long.class)
				.single();
	}

	private void certification(long challenge, long participation, LocalDate date, String status) {
		jdbc.sql("""
				INSERT INTO morak.certification (challenge_id, participation_id, cert_date, status, submitted_at, updated_at)
				VALUES (:challenge, :participation, :date, :status,
						CASE WHEN :status = 'FAILED' THEN NULL ELSE now() END, now())
				""")
				.param("challenge", challenge)
				.param("participation", participation)
				.param("date", date)
				.param("status", status)
				.update();
	}

	private long count(String where) {
		return jdbc.sql("SELECT count(*) FROM morak.certification WHERE " + where).query(Long.class).single();
	}

	private String statusOn(long participation, LocalDate date) {
		return jdbc.sql("SELECT status FROM morak.certification WHERE participation_id = :p AND cert_date = :d")
				.param("p", participation).param("d", date).query(String.class).single();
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
