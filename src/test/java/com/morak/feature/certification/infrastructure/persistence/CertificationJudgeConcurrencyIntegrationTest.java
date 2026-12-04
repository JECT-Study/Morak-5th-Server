package com.morak.feature.certification.infrastructure.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.morak.feature.certification.application.port.out.CertificationJudgeStore;
import com.morak.feature.certification.application.port.out.CertificationJudgeStore.ApprovedDay;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * 판정·정오 자동 승인이 같은 인증을 동시에 바꿀 때 먼저 커밋한 쪽만 남는지 실제 PostgreSQL로 검증한다(위키 §4.4, D-42 ⑤).
 *
 * <p>먼저 실행한 쪽이 UPDATE 뒤 커밋하지 않고 행 잠금을 쥔 채 기다리고, 나중 쪽이 그 잠금에 막힌 것을 {@code pg_stat_activity}로 확인한 뒤
 * 커밋(또는 롤백)한다. 그래서 sleep 없이 "동시에 들어온" 순서를 재현한다. Docker가 실행 중이어야 한다.
 */
@SpringBootTest(properties = "morak.auth.jwt.secret=integration-test-secret-integration-test-secret")
class CertificationJudgeConcurrencyIntegrationTest {

	private static final LocalDate DAY = LocalDate.of(2026, 11, 24);
	/** 11/25 12:00 KST */
	private static final Instant DUE = Instant.parse("2026-11-25T03:00:00Z");
	private static final Instant BEFORE_DUE = DUE.minusSeconds(1);
	private static final Duration TIMEOUT = Duration.ofSeconds(10);

	@TestConfiguration(proxyBeanMethods = false)
	static class Containers {

		@Bean
		@ServiceConnection
		PostgreSQLContainer postgres() {
			return new PostgreSQLContainer(DockerImageName.parse("postgres:latest"));
		}
	}

	@Autowired
	private JdbcClient jdbc;

	@Autowired
	private CertificationJudgeStore store;

	@Autowired
	private PlatformTransactionManager transactionManager;

	private final ExecutorService executor = Executors.newFixedThreadPool(2);
	private long challengeId;
	private long certificationId;

	@BeforeEach
	void setUp() {
		jdbc.sql("DELETE FROM morak.certification_image").update();
		jdbc.sql("DELETE FROM morak.certification").update();
		jdbc.sql("DELETE FROM morak.participation").update();
		jdbc.sql("DELETE FROM morak.challenge").update();
		challengeId = jdbc.sql("""
				INSERT INTO morak.challenge (owner_user_id, title, category, invite_code, status, start_date, end_date,
											duration_weeks, capacity, point_amount, created_at, updated_at)
				VALUES (1, '테스트 챌린지', 'STUDY', '123456', 'IN_PROGRESS', DATE '2026-11-20', DATE '2026-11-26', 1, 5,
						0, now(), now())
				RETURNING id
				""")
				.query(Long.class)
				.single();
		certificationId = jdbc.sql("""
				INSERT INTO morak.certification (challenge_id, participation_id, cert_date, status, submitted_at,
												judge_due_at, updated_at)
				VALUES (:challengeId, 100, :day, 'PENDING', :submittedAt, :due, now())
				RETURNING id
				""")
				.param("challengeId", challengeId)
				.param("day", DAY)
				.param("submittedAt", LocalDateTime.of(2026, 11, 24, 5, 0))
				.param("due", LocalDateTime.ofInstant(DUE, ZoneOffset.UTC))
				.query(Long.class)
				.single();
	}

	@AfterEach
	void tearDown() {
		executor.shutdownNow();
	}

	@Test
	void secondJudgeWaitsForFirstAndLoses() throws Exception {
		Race race = race(
				() -> store.judge(certificationId, "REJECTED", 1L, "흐려요", BEFORE_DUE),
				() -> store.judge(certificationId, "APPROVED", 2L, null, BEFORE_DUE),
				true);

		assertEquals(true, race.first());
		assertEquals(false, race.second());
		assertEquals("REJECTED", status());
	}

	@Test
	void autoApproveWaitingOnJudgeSkipsJudgedCertification() throws Exception {
		Race race = race(
				() -> store.judge(certificationId, "APPROVED", 1L, null, BEFORE_DUE),
				() -> store.autoApprove(challengeId, DUE),
				true);

		assertEquals(true, race.first());
		assertEquals(List.of(), race.second());
		assertEquals("APPROVED", status());
	}

	@Test
	void judgeWaitingOnAutoApproveLosesEvenIfItsClockIsBeforeDue() throws Exception {
		// 판정 서버 시계가 늦어 시간 조건은 통과해도, status 조건에서 진다.
		Race race = race(
				() -> store.autoApprove(challengeId, DUE),
				() -> store.judge(certificationId, "REJECTED", 1L, "흐려요", BEFORE_DUE),
				true);

		assertEquals(List.of(new ApprovedDay(100L, DAY)), race.first());
		assertEquals(false, race.second());
		assertEquals("AUTO_APPROVED", status());
	}

	@Test
	void secondJudgeWinsWhenFirstRollsBack() throws Exception {
		Race race = race(
				() -> store.judge(certificationId, "REJECTED", 1L, "흐려요", BEFORE_DUE),
				() -> store.judge(certificationId, "APPROVED", 2L, null, BEFORE_DUE),
				false);

		assertEquals(true, race.first());
		assertEquals(true, race.second());
		assertEquals("APPROVED", status());
	}

	/**
	 * {@code first}를 트랜잭션 안에서 실행하고 잠금을 쥔 채 멈춘다. {@code second}가 잠금을 기다리기 시작하면 {@code commit}에 따라
	 * 커밋·롤백한다.
	 */
	private Race race(Supplier<?> first, Callable<?> second, boolean commit) throws Exception {
		CountDownLatch updated = new CountDownLatch(1);
		CountDownLatch release = new CountDownLatch(1);
		TransactionTemplate transaction = new TransactionTemplate(transactionManager);
		Future<Object> firstResult = executor.submit(() -> transaction.execute(status -> {
			Object result = first.get();
			updated.countDown();
			await(release);
			if (!commit) {
				status.setRollbackOnly();
			}
			return result;
		}));
		assertTrue(updated.await(TIMEOUT.toSeconds(), TimeUnit.SECONDS), "첫 요청이 UPDATE하지 못했다");

		Future<?> secondResult = executor.submit(second);
		awaitLockWait();
		assertFalse(secondResult.isDone(), "두 번째 요청이 잠금을 기다리지 않았다");
		release.countDown();

		return new Race(firstResult.get(TIMEOUT.toSeconds(), TimeUnit.SECONDS),
				secondResult.get(TIMEOUT.toSeconds(), TimeUnit.SECONDS));
	}

	/** 다른 세션이 행 잠금을 기다리기 시작할 때까지 기다린다. */
	private void awaitLockWait() throws Exception {
		long deadline = System.nanoTime() + TIMEOUT.toNanos();
		while (System.nanoTime() < deadline) {
			long waiting = jdbc.sql("""
					SELECT count(*) FROM pg_stat_activity
					WHERE datname = current_database() AND wait_event_type = 'Lock' AND query LIKE '%morak.certification%'
					""")
					.query(Long.class)
					.single();
			if (waiting > 0) {
				return;
			}
			Thread.sleep(20);
		}
		throw new AssertionError("두 번째 요청이 행 잠금을 기다리지 않았다");
	}

	private static void await(CountDownLatch latch) {
		try {
			if (!latch.await(TIMEOUT.toSeconds(), TimeUnit.SECONDS)) {
				throw new AssertionError("해제 신호가 오지 않았다");
			}
		} catch (InterruptedException exception) {
			Thread.currentThread().interrupt();
			throw new IllegalStateException(exception);
		}
	}

	private String status() {
		return jdbc.sql("SELECT status FROM morak.certification WHERE id = :id")
				.param("id", certificationId)
				.query(String.class)
				.single();
	}

	private record Race(Object first, Object second) {}
}
