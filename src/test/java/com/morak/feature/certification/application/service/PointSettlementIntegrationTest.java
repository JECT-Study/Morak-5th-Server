package com.morak.feature.certification.application.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import com.morak.feature.certification.application.dto.event.ChallengeFinalizedEvent;
import com.morak.feature.certification.application.port.out.CertificationExpelNotices;
import com.morak.feature.certification.application.port.out.CertificationExpelStore;
import com.morak.feature.certification.application.port.out.CertificationExpelTargets;
import com.morak.feature.certification.application.port.out.CertificationFinalizeStore;
import com.morak.feature.certification.application.port.out.CertificationFinalizeTargets;
import com.morak.feature.certification.application.port.out.CertificationImageUrls;
import com.morak.feature.certification.application.port.out.CertificationJudgeNotices;
import com.morak.feature.certification.application.port.out.CertificationJudgeStore;
import com.morak.feature.certification.application.port.out.CertificationJudgeTargets;
import com.morak.feature.certification.application.port.out.CertificationReviewStore;
import com.morak.feature.point.application.service.PointService;
import com.morak.feature.point.domain.entity.PointGrantReason;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * 포인트 챌린지 결과 확정·정산(위키 §4.5, §4.9 ⑦·⑧)을 실제 PostgreSQL과 챌린지·참가·포인트·장작 트랜잭션으로 검증한다. Docker가
 * 실행 중이어야 한다. 7일 포인트 공개 챌린지(11/20~11/26)이고 참가자마다 10,000P를 받은 뒤 참여 포인트를 걸어 둔다.
 */
@SpringBootTest(properties = "morak.auth.jwt.secret=integration-test-secret-integration-test-secret")
class PointSettlementIntegrationTest {

	/** 11/27 00:10 KST 보정 실행. */
	private static final Instant RECOVERY = Instant.parse("2026-11-26T15:10:00Z");
	/** 11/27 10:00 KST, 종료일 다음 날 검수. */
	private static final Instant REVIEW_AFTER_END = Instant.parse("2026-11-27T01:00:00Z");
	/** 11/24 10:00 KST, 진행 중 검수. */
	private static final Instant REVIEW_IN_PROGRESS = Instant.parse("2026-11-24T01:00:00Z");
	private static final String TITLE = "포인트 챌린지";
	private static final long ADMIN = 99;
	private static final AtomicInteger INVITE_SEQ = new AtomicInteger(700_000);

	@TestConfiguration(proxyBeanMethods = false)
	static class Containers {

		@Bean
		@ServiceConnection
		PostgreSQLContainer postgres() {
			return new PostgreSQLContainer(DockerImageName.parse("postgres:latest"));
		}
	}

	@Autowired private JdbcClient jdbc;
	@Autowired private com.morak.feature.certification.application.port.out.CertificationFinalizeNotices finalizeNotices;
	@Autowired private PointService points;
	@Autowired private CertificationFinalizeStore finalizeStore;
	@Autowired private CertificationFinalizeTargets finalizeTargets;
	@Autowired private CertificationExpelStore expelStore;
	@Autowired private CertificationExpelTargets expelTargets;
	@Autowired private CertificationExpelNotices expelNotices;
	@Autowired private CertificationReviewStore reviewStore;
	@Autowired private CertificationJudgeStore judgeStore;
	@Autowired private CertificationJudgeTargets judgeTargets;
	@Autowired private CertificationJudgeNotices judgeNotices;
	@Autowired private CertificationImageUrls imageUrls;
	@Autowired private ApplicationEventPublisher events;
	@Autowired private PlatformTransactionManager transactionManager;

	private final List<ChallengeFinalizedEvent> finalized = new CopyOnWriteArrayList<>();

	@BeforeEach
	void setUp() {
		jdbc.sql("DELETE FROM morak.user_medal").update();
		jdbc.sql("DELETE FROM morak.notification").update();
		jdbc.sql("DELETE FROM morak.participation_result").update();
		jdbc.sql("DELETE FROM morak.certification_image").update();
		jdbc.sql("DELETE FROM morak.certification").update();
		jdbc.sql("DELETE FROM morak.participation").update();
		jdbc.sql("DELETE FROM morak.challenge").update();
		jdbc.sql("DELETE FROM morak.point_transaction").update();
		jdbc.sql("DELETE FROM morak.point_account").update();
		jdbc.sql("DELETE FROM morak.wood_transaction").update();
		jdbc.sql("DELETE FROM morak.wood_account").update();
		finalized.clear();
	}

	@Test
	void teamPerfectRateReturns120PercentWithTheExtraAllAsWoodAndAwardsCompletionMedals() {
		long challenge = challenge("IN_PROGRESS", "2026-11-26", 5_000);
		for (long user = 1; user <= 3; user++) {
			long member = participant(challenge, user, user == 1 ? "HOST" : "MEMBER", "ACTIVE", null, 5_000);
			approveDays(challenge, member, 20, 26);
		}

		assertEquals(1, service(RECOVERY).runPointChallenges());

		// 7일·100% → 6,000 = 4,250P + 1,750장작(원금 750 + 추가 1,000)
		assertEquals("ENDED", statusOf(challenge));
		assertEquals(List.of("1:4250", "2:4250", "3:4250"), settleLedger("point"));
		assertEquals(List.of("1:1750", "2:1750", "3:1750"), settleLedger("wood"));
		assertEquals(List.of(9_250L, 9_250L, 9_250L), balances("point"));
		assertEquals(List.of(1_750L, 1_750L, 1_750L), balances("wood"));
		assertEquals(List.of("1:COMPLETED:SETTLED", "2:COMPLETED:SETTLED", "3:COMPLETED:SETTLED"), members(challenge));
		assertEquals(List.of("1:7/7:true", "2:7/7:true", "3:7/7:true"), results(challenge));
		assertEquals(3, finalized.get(0).completedParticipationIds().size());
		assertEquals(List.of("1:COMPLETION_1", "2:COMPLETION_1", "3:COMPLETION_1"), completionMedals());
	}

	@Test
	void expelledMemberGetsNothingAndTheRestGetThePrincipalAtNinetyPercent() {
		long challenge = challenge("IN_PROGRESS", "2026-11-26", 5_000);
		for (long user = 1; user <= 3; user++) {
			long member = participant(challenge, user, user == 1 ? "HOST" : "MEMBER", "ACTIVE", null, 5_000);
			approveDays(challenge, member, 20, 26);
		}
		// 11/22 12:05 KST 퇴장: 11/20~11/21 두 날이 의무이고 둘 다 실패다. 팀 21/23 = 91.3%라 전액, 추가 보상 없음.
		long expelled = participant(challenge, 4, "MEMBER", "EXPELLED", LocalDateTime.of(2026, 11, 22, 3, 5), 5_000);
		cert(challenge, expelled, 20, "FAILED");
		cert(challenge, expelled, 21, "REJECTED");

		assertEquals(1, service(RECOVERY).runPointChallenges());

		assertEquals(List.of("1:4250", "2:4250", "3:4250"), settleLedger("point"));
		assertEquals(List.of("1:750", "2:750", "3:750"), settleLedger("wood"));
		// 퇴장자는 반환 0이라 원장 거래가 없고 걸 때의 기록만 남는다(§4.5).
		assertEquals(5_000L, balance("point", 4));
		assertEquals(0, count("wood_account WHERE user_id = 4"));
		assertEquals(List.of("1:COMPLETED:SETTLED", "2:COMPLETED:SETTLED", "3:COMPLETED:SETTLED",
				"4:EXPELLED:SETTLED"), members(challenge));
	}

	@Test
	void belowNinetyPercentReturnsProportionallyAndDeductsTheRest() {
		long challenge = challenge("IN_PROGRESS", "2026-11-26", 5_000);
		for (long user = 1; user <= 3; user++) {
			long member = participant(challenge, user, user == 1 ? "HOST" : "MEMBER", "ACTIVE", null, 5_000);
			approveDays(challenge, member, 20, user == 3 ? 19 : 26); // 3번은 한 번도 성공하지 못함
		}

		assertEquals(1, service(RECOVERY).runPointChallenges());

		// 팀 14/21 → 5,000 × 14/21 = 3,333.3 → 3,333 = 2,833P + 500장작, 1,667P 차감. 팀 결과라 3번도 같다.
		assertEquals(List.of("1:2833", "2:2833", "3:2833"), settleLedger("point"));
		assertEquals(List.of("1:500", "2:500", "3:500"), settleLedger("wood"));
		assertEquals(List.of(7_833L, 7_833L, 7_833L), balances("point"));
	}

	@Test
	void runningAgainPaysNothingMore() {
		long challenge = challenge("IN_PROGRESS", "2026-11-26", 5_000);
		long host = participant(challenge, 1, "HOST", "ACTIVE", null, 5_000);
		approveDays(challenge, host, 20, 26);

		assertEquals(1, service(RECOVERY).runPointChallenges());
		assertEquals(0, service(RECOVERY.plusSeconds(86_400)).runPointChallenges());
		assertFalse(service(REVIEW_AFTER_END).runAfterReview(challenge));

		assertEquals(List.of("1:4250"), settleLedger("point"));
		assertEquals(List.of("1:1750"), settleLedger("wood"));
		assertEquals(9_250L, balance("point", 1));
		assertEquals(1, finalized.size());
	}

	@Test
	void pendingCertificationLeavesTheChallengeFinalizingWithPointsHeld() {
		long challenge = challenge("IN_PROGRESS", "2026-11-26", 5_000);
		long host = participant(challenge, 1, "HOST", "ACTIVE", null, 5_000);
		approveDays(challenge, host, 20, 25);
		cert(challenge, host, 26, "PENDING"); // 운영진 검수 전이라 정산을 미룬다(§4.10)

		assertEquals(0, service(RECOVERY).runPointChallenges());

		assertEquals("FINALIZING", statusOf(challenge));
		assertEquals(List.of("1:ACTIVE:HELD"), members(challenge));
		assertEquals(List.of(), settleLedger("point"));
		assertEquals(List.of(), results(challenge));
	}

	@Test
	void challengeBeforeItsEndDateAndNonPointChallengeAreNotTouchedByTheRecoveryRun() {
		long running = challenge("IN_PROGRESS", "2026-11-27", 5_000);
		long host = participant(running, 1, "HOST", "ACTIVE", null, 5_000);
		approveDays(running, host, 20, 26);
		long free = challenge("IN_PROGRESS", "2026-11-26", 0);
		jdbc.sql("""
				INSERT INTO morak.participation (challenge_id, user_id, role, status, point_status, applied_at, joined_at)
				VALUES (:challengeId, 2, 'HOST', 'ACTIVE', 'NONE', now(), now())
				""").param("challengeId", free).update();

		assertEquals(0, service(RECOVERY).runPointChallenges());
		assertFalse(service(RECOVERY).runAfterReview(running));

		assertEquals("IN_PROGRESS", statusOf(running));
		assertEquals("IN_PROGRESS", statusOf(free));
		assertEquals(List.of("1:ACTIVE:HELD"), members(running));
	}

	@Test
	void lastReviewAfterTheEndDateSettlesImmediately() {
		long challenge = challenge("IN_PROGRESS", "2026-11-26", 5_000);
		long host = participant(challenge, 1, "HOST", "ACTIVE", null, 5_000);
		long member = participant(challenge, 2, "MEMBER", "ACTIVE", null, 5_000);
		approveDays(challenge, host, 20, 25);
		approveDays(challenge, member, 20, 25);
		long hostLast = cert(challenge, host, 26, "PENDING");
		long memberLast = cert(challenge, member, 26, "PENDING");
		CertificationReviewService review = review(REVIEW_AFTER_END);

		review.approve(ADMIN, hostLast);
		// 같은 날짜에 미판정이 남아 정산하지 않는다. 종료일이 지나 FINALIZING으로만 바뀐다.
		assertEquals("FINALIZING", statusOf(challenge));
		assertEquals(List.of(), settleLedger("point"));

		review.reject(ADMIN, memberLast, "사진이 흐려요");

		// 팀 13/14 = 92.9% → 전액 4,250P + 750장작
		assertEquals("ENDED", statusOf(challenge));
		assertEquals(List.of("1:4250", "2:4250"), settleLedger("point"));
		assertEquals(List.of("1:750", "2:750"), settleLedger("wood"));
		assertEquals("13/14", team(challenge));
	}

	@Test
	void earlyEndedChallengeSettlesEachRemainingMemberByPersonalRate() {
		// 11/24 12:05 조기 종료(종료일 11/24, FINALIZING). 11/23까지 4일이 의무다.
		long challenge = challenge("FINALIZING", "2026-11-24", 5_000);
		LocalDateTime endedAt = LocalDateTime.of(2026, 11, 24, 3, 5);
		long high = participant(challenge, 1, "HOST", "EARLY_ENDED", endedAt, 5_000);
		long low = participant(challenge, 2, "DEPUTY", "EARLY_ENDED", endedAt, 5_000);
		long expelled = participant(challenge, 3, "MEMBER", "EXPELLED", endedAt, 5_000);
		approveDays(challenge, high, 20, 23);
		approveDays(challenge, low, 20, 22);
		cert(challenge, low, 23, "FAILED");
		cert(challenge, expelled, 20, "FAILED");
		cert(challenge, expelled, 21, "FAILED");
		cert(challenge, high, 24, "PENDING"); // 조기 종료일 인증은 의무가 아니라 정산을 막지 않는다

		assertEquals(1, service(RECOVERY).runPointChallenges());

		// 팀 7/12(58%)가 아니라 개인 성공률: 4/4 → 5,000(상한 100%, 추가 보상 없음) = 4,250P + 750장작,
		// 3/4 → 3,750 = 3,188P(3,187.5 반올림) + 562장작, 1,250P 차감. 퇴장자 0.
		assertEquals("ENDED", statusOf(challenge));
		assertEquals(List.of("1:4250", "2:3188"), settleLedger("point"));
		assertEquals(List.of("1:750", "2:562"), settleLedger("wood"));
		assertEquals(List.of(9_250L, 8_188L, 5_000L), balances("point"));
		assertEquals(List.of("1:EARLY_ENDED:SETTLED", "2:EARLY_ENDED:SETTLED", "3:EXPELLED:SETTLED"),
				members(challenge));
		assertEquals(List.of("1:4/4:false", "2:3/4:false", "3:0/4:false"), results(challenge));
		assertEquals(List.of(), finalized.get(0).completedParticipationIds());
		assertEquals(List.of(), completionMedals());
	}

	@Test
	void reviewThatCausesAnEarlyEndSettlesTheSameDay() {
		long challenge = challenge("IN_PROGRESS", "2026-11-26", 5_000);
		long host = participant(challenge, 1, "HOST", "ACTIVE", null, 5_000);
		long deputy = participant(challenge, 2, "DEPUTY", "ACTIVE", null, 5_000);
		long member = participant(challenge, 3, "MEMBER", "ACTIVE", null, 5_000);
		approveDays(challenge, host, 20, 23);
		approveDays(challenge, deputy, 20, 21);
		cert(challenge, deputy, 22, "REJECTED");
		cert(challenge, deputy, 23, "APPROVED");
		approveDays(challenge, member, 20, 20);
		cert(challenge, member, 21, "FAILED");
		long last = cert(challenge, member, 23, "PENDING");

		// 퇴장 기준 2회(7일). 마지막 검수로 3번이 퇴장하고 2명이 남아 조기 종료되며, 같은 요청에서 정산한다.
		review(REVIEW_IN_PROGRESS).reject(ADMIN, last, "사진이 흐려요");

		assertEquals("ENDED", statusOf(challenge));
		assertEquals(List.of("1:EARLY_ENDED:SETTLED", "2:EARLY_ENDED:SETTLED", "3:EXPELLED:SETTLED"),
				members(challenge));
		// 방장 4/4 → 4,250P + 750장작, 부방장 3/4 → 3,188P + 562장작, 퇴장자 0
		assertEquals(List.of("1:4250", "2:3188"), settleLedger("point"));
		assertEquals(List.of("1:750", "2:562"), settleLedger("wood"));
		assertEquals(5_000L, balance("point", 3));
	}

	@Test
	void concurrentRunsSettleOnce() throws Exception {
		long challenge = challenge("IN_PROGRESS", "2026-11-26", 5_000);
		for (long user = 1; user <= 3; user++) {
			long member = participant(challenge, user, user == 1 ? "HOST" : "MEMBER", "ACTIVE", null, 5_000);
			approveDays(challenge, member, 20, 26);
		}
		FinalizeChallengesService service = service(REVIEW_AFTER_END);

		CountDownLatch start = new CountDownLatch(1);
		ExecutorService pool = Executors.newFixedThreadPool(2);
		int ended;
		try {
			Future<Integer> recovery = pool.submit(() -> {
				start.await();
				return service.runPointChallenges();
			});
			Future<Boolean> review = pool.submit(() -> {
				start.await();
				return service.runAfterReview(challenge);
			});
			start.countDown();
			ended = recovery.get() + (review.get() ? 1 : 0);
		} finally {
			pool.shutdown();
		}

		assertEquals(1, ended);
		assertEquals("ENDED", statusOf(challenge));
		assertEquals(List.of("1:4250", "2:4250", "3:4250"), settleLedger("point"));
		assertEquals(List.of("1:1750", "2:1750", "3:1750"), settleLedger("wood"));
		assertEquals(List.of(9_250L, 9_250L, 9_250L), balances("point"));
		assertEquals(1, finalized.size());
	}

	private FinalizeChallengesService service(Instant now) {
		return new FinalizeChallengesService(finalizeStore, finalizeTargets, finalizeNotices, recordingEvents(), transactionManager,
				Clock.fixed(now, ZoneOffset.UTC));
	}

	private CertificationReviewService review(Instant now) {
		Clock clock = Clock.fixed(now, ZoneOffset.UTC);
		ExpelFailedParticipantsService expel = new ExpelFailedParticipantsService(expelStore, expelTargets,
				expelNotices, transactionManager, clock);
		return new CertificationReviewService(reviewStore, judgeStore, judgeTargets, judgeNotices, events, imageUrls,
				expel, service(now), new TransactionTemplate(transactionManager), clock);
	}

	/** 결과 확정 이벤트를 기록하고 실제 리스너(메달)에도 넘긴다. */
	private ApplicationEventPublisher recordingEvents() {
		return event -> {
			if (event instanceof ChallengeFinalizedEvent finalizedEvent) {
				finalized.add(finalizedEvent);
			}
			events.publishEvent(event);
		};
	}

	private long challenge(String status, String endDate, int pointAmount) {
		return jdbc.sql("""
				INSERT INTO morak.challenge (owner_user_id, title, category, visibility, invite_code, status, start_date,
											end_date, duration_weeks, capacity, point_amount, created_at, updated_at)
				VALUES (1, :title, 'STUDY', 'PUBLIC', :code, :status, DATE '2026-11-20',
						CAST(:endDate AS date), 1, 10, :point, now(), now())
				RETURNING id
				""")
				.param("title", TITLE)
				.param("code", String.valueOf(INVITE_SEQ.incrementAndGet()))
				.param("status", status)
				.param("endDate", endDate)
				.param("point", pointAmount)
				.query(Long.class)
				.single();
	}

	/** 참여 포인트를 걸어 둔 참가자. 10,000P를 받고 지원 때처럼 원장에 걸기 기록(DEPOSIT:{participationId})을 남긴다. */
	private long participant(long challengeId, long userId, String role, String status, LocalDateTime endedAtUtc,
			int pointAmount) {
		LocalDateTime joined = LocalDateTime.of(2026, 11, 19, 0, 0).plusMinutes(userId);
		String endReason = switch (status) {
			case "EXPELLED" -> "FAIL_LIMIT";
			case "EARLY_ENDED" -> "EARLY_END";
			default -> null;
		};
		long participationId = jdbc.sql("""
				INSERT INTO morak.participation (challenge_id, user_id, role, status, point_status, deposit_amount,
												applied_at, joined_at, ended_at, end_reason)
				VALUES (:challengeId, :userId, :role, :status, 'HELD', :point, :joined, :joined, :endedAt, :endReason)
				RETURNING id
				""")
				.param("challengeId", challengeId)
				.param("userId", userId)
				.param("role", role)
				.param("status", status)
				.param("point", pointAmount)
				.param("joined", joined)
				.param("endedAt", endedAtUtc, java.sql.Types.TIMESTAMP)
				.param("endReason", endReason, java.sql.Types.VARCHAR)
				.query(Long.class)
				.single();
		points.grant(userId, PointGrantReason.SIGNUP_GIFT, 10_000, "SIGNUP:" + userId);
		points.deposit(userId, participationId, TITLE, pointAmount);
		return participationId;
	}

	private void approveDays(long challengeId, long participationId, int fromDay, int toDay) {
		for (int day = fromDay; day <= toDay; day++) {
			cert(challengeId, participationId, day, "APPROVED");
		}
	}

	private long cert(long challengeId, long participationId, int dayOfMonth, String status) {
		return jdbc.sql("""
				INSERT INTO morak.certification (challenge_id, participation_id, cert_date, status, submitted_at, updated_at)
				VALUES (:challengeId, :participationId, :day, :status, :submittedAt, now())
				RETURNING id
				""")
				.param("challengeId", challengeId)
				.param("participationId", participationId)
				.param("day", LocalDate.of(2026, 11, dayOfMonth))
				.param("status", status)
				.param("submittedAt", "FAILED".equals(status) ? null : LocalDateTime.of(2026, 11, dayOfMonth, 5, 0),
						java.sql.Types.TIMESTAMP)
				.query(Long.class)
				.single();
	}

	/** 정산 원장(SETTLE). 사용자:개수. {@code domain}은 point 또는 wood. */
	private List<String> settleLedger(String domain) {
		return jdbc.sql("SELECT a.user_id || ':' || t.amount FROM morak." + domain + "_transaction t JOIN morak."
				+ domain + "_account a ON a.id = t.account_id WHERE t.type = 'SETTLE' AND t.idempotency_key = "
				+ "'SETTLE:' || t.participation_id ORDER BY a.user_id").query(String.class).list();
	}

	private List<Long> balances(String domain) {
		return jdbc.sql("SELECT balance FROM morak." + domain + "_account ORDER BY user_id").query(Long.class).list();
	}

	private long balance(String domain, long userId) {
		return jdbc.sql("SELECT balance FROM morak." + domain + "_account WHERE user_id = :userId")
				.param("userId", userId).query(Long.class).single();
	}

	private int count(String fromWhere) {
		return jdbc.sql("SELECT count(*) FROM morak." + fromWhere).query(Integer.class).single();
	}

	/** 사용자:참가 상태:포인트 상태 */
	private List<String> members(long challengeId) {
		return jdbc.sql("""
				SELECT user_id || ':' || status || ':' || point_status
				FROM morak.participation WHERE challenge_id = :id ORDER BY user_id
				""").param("id", challengeId).query(String.class).list();
	}

	/** 사용자:승인/대상:완주 */
	private List<String> results(long challengeId) {
		return jdbc.sql("""
				SELECT user_id || ':' || approved_count || '/' || total_count || ':' || completed
				FROM morak.participation_result WHERE challenge_id = :id ORDER BY user_id
				""").param("id", challengeId).query(String.class).list();
	}

	/** 팀 달성률의 분자/분모(참가자별 결과의 합). */
	private String team(long challengeId) {
		return jdbc.sql("""
				SELECT sum(approved_count) || '/' || sum(total_count) FROM morak.participation_result
				WHERE challenge_id = :id
				""").param("id", challengeId).query(String.class).single();
	}

	/** 사용자:완주 메달 코드 */
	private List<String> completionMedals() {
		return jdbc.sql("""
				SELECT um.user_id || ':' || m.code FROM morak.user_medal um
				JOIN morak.medal m ON m.id = um.medal_id WHERE m.category = 'COMPLETION' ORDER BY um.user_id, m.code
				""").query(String.class).list();
	}

	private String statusOf(long challengeId) {
		return jdbc.sql("SELECT status FROM morak.challenge WHERE id = :id").param("id", challengeId)
				.query(String.class).single();
	}
}
