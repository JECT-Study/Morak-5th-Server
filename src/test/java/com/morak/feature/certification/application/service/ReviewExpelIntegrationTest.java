package com.morak.feature.certification.application.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.morak.common.exception.BusinessException;
import com.morak.feature.certification.application.port.out.CertificationExpelNotices;
import com.morak.feature.certification.application.port.out.CertificationExpelStore;
import com.morak.feature.certification.application.port.out.CertificationExpelTargets;
import com.morak.feature.certification.application.port.out.CertificationFinalizeStore;
import com.morak.feature.certification.application.port.out.CertificationFinalizeTargets;
import com.morak.feature.certification.application.port.out.CertificationImageUrls;
import com.morak.feature.certification.application.port.out.CertificationJudgeNotices;
import com.morak.feature.certification.application.port.out.CertificationJudgeStore;
import com.morak.feature.certification.application.port.out.CertificationJudgeTargets;
import org.springframework.context.ApplicationEventPublisher;
import com.morak.feature.certification.application.port.out.CertificationReviewStore;
import com.morak.feature.certification.domain.exception.CertificationErrorCode;
import com.morak.feature.point.application.service.PointService;
import com.morak.feature.point.domain.entity.PointGrantReason;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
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
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * 운영진 검수 완료 시 퇴장 판정(위키 §4.9 ⑦, D-4, D-48)을 실제 PostgreSQL과 참가 도메인 트랜잭션으로 검증한다. Docker가 실행 중이어야
 * 한다. 7일 포인트 공개 챌린지(11/20~11/26, 1,000P)라 퇴장 기준은 2회이고, 검수 시각은 11/24 10:00 KST다. 참가자는 모두 1,000P를
 * 걸어 두고, 조기 종료되면 같은 검수 요청에서 정산까지 한다(§4.5).
 */
@SpringBootTest(properties = "morak.auth.jwt.secret=integration-test-secret-integration-test-secret")
class ReviewExpelIntegrationTest {

	private static final Instant NOW = Instant.parse("2026-11-24T01:00:00Z");
	private static final long ADMIN = 99;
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
	@Autowired private CertificationExpelStore expelStore;
	@Autowired private CertificationExpelTargets expelTargets;
	@Autowired private CertificationExpelNotices expelNotices;
	@Autowired private CertificationReviewStore reviewStore;
	@Autowired private CertificationJudgeStore judgeStore;
	@Autowired private CertificationJudgeTargets judgeTargets;
	@Autowired private CertificationJudgeNotices judgeNotices;
	@Autowired private ApplicationEventPublisher events;
	@Autowired private CertificationImageUrls imageUrls;
	@Autowired private CertificationFinalizeStore finalizeStore;
	@Autowired private CertificationFinalizeTargets finalizeTargets;
	@Autowired private PointService points;
	@Autowired private PlatformTransactionManager transactionManager;

	private CertificationReviewService review;

	@BeforeEach
	void setUp() {
		jdbc.sql("DELETE FROM morak.user_medal").update();
		jdbc.sql("DELETE FROM morak.notification").update();
		jdbc.sql("DELETE FROM morak.participation_result").update();
		jdbc.sql("DELETE FROM morak.point_transaction").update();
		jdbc.sql("DELETE FROM morak.point_account").update();
		jdbc.sql("DELETE FROM morak.wood_transaction").update();
		jdbc.sql("DELETE FROM morak.wood_account").update();
		jdbc.sql("DELETE FROM morak.certification_image").update();
		jdbc.sql("DELETE FROM morak.certification").update();
		jdbc.sql("DELETE FROM morak.participation").update();
		jdbc.sql("DELETE FROM morak.challenge").update();
		Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
		ExpelFailedParticipantsService expel = new ExpelFailedParticipantsService(expelStore, expelTargets,
				expelNotices, transactionManager, clock);
		FinalizeChallengesService finalize = new FinalizeChallengesService(finalizeStore, finalizeTargets, events,
				transactionManager, clock);
		review = new CertificationReviewService(reviewStore, judgeStore, judgeTargets, judgeNotices, events, imageUrls,
				expel, finalize, new TransactionTemplate(transactionManager), clock);
	}

	@Test
	void partialReviewDoesNotJudgeAndTheLastReviewExpelsWithPointSentence() {
		long challenge = challenge();
		participant(challenge, 1, "HOST");
		participant(challenge, 2, "DEPUTY");
		long member = participant(challenge, 3, "MEMBER");
		long other = participant(challenge, 4, "MEMBER");
		cert(challenge, member, "2026-11-21", "FAILED");
		long memberCert = cert(challenge, member, "2026-11-23", "PENDING");
		long otherCert = cert(challenge, other, "2026-11-23", "PENDING");

		review.reject(ADMIN, memberCert, "사진이 흐려요");
		assertEquals("ACTIVE", statusOf(member)); // 같은 날짜에 미판정이 남았다(D-4)

		review.approve(ADMIN, otherCert);

		assertEquals("EXPELLED", statusOf(member));
		assertEquals("IN_PROGRESS", challengeStatus(challenge));
		List<String> notices = expelNotifications();
		assertEquals(List.of("3:EXPELLED:EXPELLED:" + member), notices);
		assertTrue(expelBody(member).contains("1,000P는 전액 차감"));
	}

	@Test
	void earlierDateStillPendingHoldsJudgmentUntilItIsReviewed() {
		long challenge = challenge();
		participant(challenge, 1, "HOST");
		participant(challenge, 2, "DEPUTY");
		long member = participant(challenge, 3, "MEMBER");
		long other = participant(challenge, 4, "MEMBER");
		long earlier = cert(challenge, other, "2026-11-22", "PENDING");
		cert(challenge, member, "2026-11-22", "FAILED");
		long memberCert = cert(challenge, member, "2026-11-23", "PENDING");

		review.reject(ADMIN, memberCert, "사진이 흐려요");
		assertEquals("ACTIVE", statusOf(member)); // 11/22가 끝나지 않아 11/23까지 판정하지 않는다

		review.approve(ADMIN, earlier);

		assertEquals("EXPELLED", statusOf(member));
	}

	@Test
	void expelledMembersUnreviewedCertificationDoesNotHoldLaterJudgment() {
		long challenge = challenge();
		participant(challenge, 1, "HOST");
		participant(challenge, 2, "DEPUTY");
		participant(challenge, 3, "MEMBER");
		long expelled = participant(challenge, 4, "MEMBER");
		long member = participant(challenge, 5, "MEMBER");
		jdbc.sql("UPDATE morak.participation SET status = 'EXPELLED' WHERE id = :id").param("id", expelled).update();
		cert(challenge, expelled, "2026-11-22", "PENDING"); // 퇴장일 인증, 집계 제외(D-12)
		cert(challenge, member, "2026-11-21", "FAILED");
		long memberCert = cert(challenge, member, "2026-11-23", "PENDING");

		review.reject(ADMIN, memberCert, "사진이 흐려요");

		assertEquals("EXPELLED", statusOf(member));
	}

	@Test
	void reviewingTodaysCertificationDoesNotJudge() {
		long challenge = challenge();
		participant(challenge, 1, "HOST");
		participant(challenge, 2, "DEPUTY");
		long member = participant(challenge, 3, "MEMBER");
		participant(challenge, 4, "MEMBER");
		cert(challenge, member, "2026-11-21", "FAILED");
		long today = cert(challenge, member, "2026-11-24", "PENDING");

		review.reject(ADMIN, today, "사진이 흐려요");

		assertEquals("ACTIVE", statusOf(member)); // 오늘 인증은 세지 않는다(D-12)
	}

	/**
	 * 두 검수가 동시에 끝나도 퇴장·조기 종료·정산은 한 번이다. 조기 종료일(11/24) 전날까지가 의무라 방장·부방장은 4일 중 1일 성공(25%)으로
	 * 1,000P × 1/4 = 250 = 213P + 37장작을 받고, 퇴장자는 0이다(개인 성공률, §4.5 조기 종료 정산).
	 */
	@Test
	void concurrentLastTwoReviewsJudgeOnceAndEndThePublicChallengeEarly() throws Exception {
		long challenge = challenge();
		participant(challenge, 1, "HOST");
		participant(challenge, 2, "DEPUTY");
		long member = participant(challenge, 3, "MEMBER");
		cert(challenge, member, "2026-11-21", "FAILED");
		cert(challenge, member, "2026-11-23", "REJECTED");
		long hostCert = cert(challenge, participationOf(challenge, 1), "2026-11-23", "PENDING");
		long deputyCert = cert(challenge, participationOf(challenge, 2), "2026-11-23", "PENDING");

		CountDownLatch start = new CountDownLatch(1);
		ExecutorService pool = Executors.newFixedThreadPool(2);
		try {
			Future<?> first = pool.submit(() -> {
				start.await();
				return review.approve(ADMIN, hostCert);
			});
			Future<?> second = pool.submit(() -> {
				start.await();
				return review.approve(ADMIN + 1, deputyCert);
			});
			start.countDown();
			first.get();
			second.get();
		} finally {
			pool.shutdown();
		}

		assertEquals("EXPELLED", statusOf(member));
		assertEquals("ENDED", challengeStatus(challenge));
		assertEquals(List.of("1:SETTLE:213", "2:SETTLE:213"), ledger("point_transaction"));
		assertEquals(List.of("1:SETTLE:37", "2:SETTLE:37"), ledger("wood_transaction"));
		assertEquals(List.of("1:EARLY_ENDED:EARLY_ENDED:" + challenge + ":1",
				"2:EARLY_ENDED:EARLY_ENDED:" + challenge + ":2", "3:EXPELLED:EXPELLED:" + member),
				expelNotifications());
	}

	@Test
	void adminCannotReviewOwnCertificationButAnotherAdminCan() {
		long challenge = challenge();
		participant(challenge, 1, "HOST");
		long own = cert(challenge, participant(challenge, ADMIN, "MEMBER"), "2026-11-24", "PENDING");

		assertSelfReviewForbidden(() -> review.approve(ADMIN, own));
		assertSelfReviewForbidden(() -> review.reject(ADMIN, own, "사진이 흐려요"));
		assertEquals("PENDING", certificationStatus(own));

		review.approve(ADMIN + 1, own);
		assertEquals("APPROVED", certificationStatus(own));
	}

	private static void assertSelfReviewForbidden(Runnable action) {
		BusinessException error = assertThrows(BusinessException.class, action::run);
		assertEquals(CertificationErrorCode.SELF_REVIEW_FORBIDDEN, error.getErrorCode());
	}

	private String certificationStatus(long certificationId) {
		return jdbc.sql("SELECT status FROM morak.certification WHERE id = :id").param("id", certificationId)
				.query(String.class).single();
	}

	private long challenge() {
		return jdbc.sql("""
				INSERT INTO morak.challenge (owner_user_id, title, category, visibility, invite_code, status, start_date,
											end_date, duration_weeks, capacity, point_amount, created_at, updated_at)
				VALUES (1, '포인트 챌린지', 'STUDY', 'PUBLIC', :code, 'IN_PROGRESS', DATE '2026-11-20',
						DATE '2026-11-26', 1, 10, 1000, now(), now())
				RETURNING id
				""")
				.param("code", String.valueOf(INVITE_SEQ.incrementAndGet()))
				.query(Long.class)
				.single();
	}

	/** 사용자 번호 순서로 합류한다. 1,000P를 걸어 둔다(원장에 걸기 기록). */
	private long participant(long challengeId, long userId, String role) {
		LocalDateTime joined = LocalDateTime.of(2026, 11, 19, 0, 0).plusMinutes(userId);
		long participationId = jdbc.sql("""
				INSERT INTO morak.participation (challenge_id, user_id, role, status, point_status, deposit_amount,
												applied_at, joined_at)
				VALUES (:challengeId, :userId, :role, 'ACTIVE', 'HELD', 1000, :joined, :joined)
				RETURNING id
				""")
				.param("challengeId", challengeId)
				.param("userId", userId)
				.param("role", role)
				.param("joined", joined)
				.query(Long.class)
				.single();
		points.grant(userId, PointGrantReason.SIGNUP_GIFT, 10_000, "SIGNUP:" + userId);
		points.deposit(userId, participationId, "포인트 챌린지", 1_000);
		return participationId;
	}

	/** 정산 원장. 사용자:종류:개수 */
	private List<String> ledger(String table) {
		return jdbc.sql("SELECT a.user_id || ':' || t.type || ':' || t.amount FROM morak." + table + " t JOIN morak."
				+ table.replace("transaction", "account") + " a ON a.id = t.account_id WHERE t.type = 'SETTLE'"
				+ " ORDER BY a.user_id").query(String.class).list();
	}

	private long cert(long challengeId, long participationId, String day, String status) {
		return jdbc.sql("""
				INSERT INTO morak.certification (challenge_id, participation_id, cert_date, status, submitted_at, updated_at)
				VALUES (:challengeId, :participationId, CAST(:day AS date), :status, :submittedAt, now())
				RETURNING id
				""")
				.param("challengeId", challengeId)
				.param("participationId", participationId)
				.param("day", day)
				.param("status", status)
				.param("submittedAt", "FAILED".equals(status) ? null : LocalDateTime.of(2026, 11, 20, 5, 0),
						java.sql.Types.TIMESTAMP)
				.query(Long.class)
				.single();
	}

	private long participationOf(long challengeId, long userId) {
		return jdbc.sql("SELECT id FROM morak.participation WHERE challenge_id = :c AND user_id = :u")
				.param("c", challengeId).param("u", userId).query(Long.class).single();
	}

	private String statusOf(long participationId) {
		return jdbc.sql("SELECT status FROM morak.participation WHERE id = :id").param("id", participationId)
				.query(String.class).single();
	}

	private String challengeStatus(long challengeId) {
		return jdbc.sql("SELECT status FROM morak.challenge WHERE id = :id").param("id", challengeId)
				.query(String.class).single();
	}

	private List<String> expelNotifications() {
		return jdbc.sql("""
				SELECT recipient_user_id || ':' || type || ':' || dedup_key FROM morak.notification
				WHERE type IN ('EXPELLED', 'EARLY_ENDED') ORDER BY recipient_user_id, type
				""").query(String.class).list();
	}

	private String expelBody(long participationId) {
		return jdbc.sql("SELECT body FROM morak.notification WHERE dedup_key = :key")
				.param("key", "EXPELLED:" + participationId).query(String.class).single();
	}
}
