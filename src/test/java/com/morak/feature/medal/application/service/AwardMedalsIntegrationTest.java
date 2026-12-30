package com.morak.feature.medal.application.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.morak.feature.certification.application.dto.event.CertificationApprovedEvent;
import com.morak.feature.certification.application.port.out.CertificationFinalizeStore;
import com.morak.feature.certification.application.port.out.CertificationFinalizeTargets;
import com.morak.feature.certification.application.port.out.CertificationImageUrls;
import com.morak.feature.certification.application.port.out.CertificationJudgeNotices;
import com.morak.feature.certification.application.port.out.CertificationJudgeStore;
import com.morak.feature.certification.application.port.out.CertificationJudgeTargets;
import com.morak.feature.certification.application.service.FinalizeChallengesService;
import com.morak.feature.certification.application.service.JudgeCertificationService;
import com.morak.feature.medal.application.port.out.UserMedalStore;
import com.morak.feature.participation.application.query.ParticipationQuery;
import com.morak.feature.participation.application.query.ParticipationQuery.CompletionCounts;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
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
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * 메달 지급(위키 §4.1, D-54)을 실제 결과 확정·인증 승인 흐름과 PostgreSQL로 검증한다. 메달은 각 흐름이 커밋된 뒤 리스너가 같은
 * 스레드에서 주므로 흐름이 끝나면 바로 보인다. 메달 25개는 마이그레이션이 넣은 행을 쓴다. Docker가 실행 중이어야 한다.
 * 7일 챌린지(11/20~11/26)이고 정상 종료 확정 시각은 종료일 다음 날 11/27 12:05 KST다.
 */
@SpringBootTest(properties = "morak.auth.jwt.secret=integration-test-secret-integration-test-secret")
class AwardMedalsIntegrationTest {

	private static final Instant DAY_AFTER_END = Instant.parse("2026-11-27T03:05:00Z");
	private static final LocalDateTime EXPELLED_AT = LocalDateTime.of(2026, 11, 22, 3, 5); // 11/22 12:05 KST
	private static final AtomicInteger INVITE_SEQ = new AtomicInteger(900_000);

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
	@Autowired private CertificationFinalizeStore finalizeStore;
	@Autowired private CertificationFinalizeTargets finalizeTargets;
	@Autowired private CertificationJudgeTargets judgeTargets;
	@Autowired private CertificationJudgeStore judgeStore;
	@Autowired private CertificationJudgeNotices judgeNotices;
	@Autowired private CertificationImageUrls imageUrls;
	@Autowired private ApplicationEventPublisher events;
	@Autowired private AwardMedalsService awardMedals;
	@Autowired private UserMedalStore userMedalStore;
	@Autowired private ParticipationQuery participationQuery;
	@Autowired private PlatformTransactionManager transactionManager;

	@BeforeEach
	void setUp() {
		jdbc.sql("DELETE FROM morak.user_medal").update();
		jdbc.sql("DELETE FROM morak.notification").update();
		jdbc.sql("DELETE FROM morak.participation_result").update();
		jdbc.sql("DELETE FROM morak.certification_image").update();
		jdbc.sql("DELETE FROM morak.certification").update();
		jdbc.sql("DELETE FROM morak.participation").update();
		jdbc.sql("DELETE FROM morak.challenge").update();
	}

	@Test
	void normalEndWithFiveFinishersGivesCompletionGroupHostAndPerfectMedals() {
		long challenge = challenge("IN_PROGRESS", "2026-11-26");
		long host = participant(challenge, 1, "HOST", "ACTIVE", null);
		long deputy = participant(challenge, 2, "DEPUTY", "ACTIVE", null);
		for (long user = 3; user <= 5; user++) {
			participant(challenge, user, "MEMBER", "ACTIVE", null);
		}
		participant(challenge, 6, "MEMBER", "EXPELLED", EXPELLED_AT);
		for (int d = 20; d <= 26; d++) {
			cert(challenge, host, d, d % 2 == 0 ? "APPROVED" : "AUTO_APPROVED");
			cert(challenge, deputy, d, d == 23 ? "FAILED" : "APPROVED");
		}

		assertEquals(1, finalizeService().run());

		assertEquals(List.of("COMPLETION_1", "GROUP_COMPLETION_1", "HOST_1", "PERFECT_COMPLETION_1"), medals(1));
		// 인증률 6/7은 100% 완주가 아니다
		assertEquals(List.of("COMPLETION_1", "GROUP_COMPLETION_1"), medals(2));
		assertEquals(List.of("COMPLETION_1", "GROUP_COMPLETION_1"), medals(5));
		assertEquals(List.of(), medals(6));
		assertEquals(List.of(challenge), medalChallenges());
	}

	@Test
	void fourFinishersGetNoGroupMedalAndEarlyEndedChallengeGivesNothing() {
		// 참여자는 5명이었지만 한 명이 퇴장해 종료 시점에 4명이 남았다.
		long normal = challenge("IN_PROGRESS", "2026-11-26");
		participant(normal, 1, "HOST", "ACTIVE", null);
		for (long user = 2; user <= 4; user++) {
			participant(normal, user, "MEMBER", "ACTIVE", null);
		}
		participant(normal, 5, "MEMBER", "EXPELLED", EXPELLED_AT);
		// 11/24 조기 종료로 남은 두 사람은 완주가 아니다.
		long earlyEnded = challenge("FINALIZING", "2026-11-24");
		LocalDateTime endedAt = LocalDateTime.of(2026, 11, 24, 3, 5);
		participant(earlyEnded, 11, "HOST", "EARLY_ENDED", endedAt);
		participant(earlyEnded, 12, "DEPUTY", "EARLY_ENDED", endedAt);

		assertEquals(2, finalizeService().run());

		assertEquals(List.of("COMPLETION_1", "HOST_1"), medals(1));
		assertEquals(List.of("COMPLETION_1"), medals(2));
		assertEquals(List.of(), medals(11));
		assertEquals(List.of(), medals(12));
	}

	@Test
	void inheritedHostGetsHostMedalAndEarlierCompletionsCount() {
		// 메달 기능 전에 팀원으로 완주한 챌린지 2개(방장 횟수에는 들지 않는다)
		for (int i = 0; i < 2; i++) {
			long earlier = challenge("ENDED", "2026-11-07");
			participant(earlier, 7, "MEMBER", "COMPLETED", LocalDateTime.of(2026, 11, 8, 3, 5));
		}
		// 처음 개설자(8)가 퇴장해 부방장(7)이 방장을 이어받았다. 떠난 사람은 MEMBER로 내려간다.
		long challenge = challenge("IN_PROGRESS", "2026-11-26");
		participant(challenge, 8, "MEMBER", "EXPELLED", EXPELLED_AT);
		participant(challenge, 7, "HOST", "ACTIVE", null);
		participant(challenge, 9, "DEPUTY", "ACTIVE", null);

		finalizeService().run();

		// 3회째 완주라 Lv.1·Lv.2를 함께 받는다(배포 때 일괄 지급은 없다).
		assertEquals(List.of("COMPLETION_1", "COMPLETION_2", "HOST_1"), medals(7));
		assertEquals(List.of(), medals(8));
		assertEquals(List.of("COMPLETION_1"), medals(9));
		assertEquals(new CompletionCounts(3, 0, 1, 0),
				participationQuery.findCompletionCountsByUserIds(List.of(7L), 5).get(7L));
	}

	@Test
	void hostApprovingTheTenthCertificationGivesCertificationMedalOnce() {
		// 다른 챌린지에서 승인 5회
		long earlier = challenge("ENDED", "2026-11-07");
		long earlierMember = participant(earlier, 3, "MEMBER", "COMPLETED", LocalDateTime.of(2026, 11, 8, 3, 5));
		for (int d = 1; d <= 5; d++) {
			cert(earlier, earlierMember, d, "APPROVED");
		}
		long challenge = challenge("IN_PROGRESS", "2026-11-26");
		participant(challenge, 1, "HOST", "ACTIVE", null);
		long member = participant(challenge, 3, "MEMBER", "ACTIVE", null);
		for (int d = 20; d <= 23; d++) {
			cert(challenge, member, d, d == 21 ? "AUTO_APPROVED" : "APPROVED");
		}
		long pending = pendingCert(challenge, member, 24);
		Instant now = Instant.parse("2026-11-25T01:00:00Z"); // 11/25 10:00 KST, 판정 마감 전

		JudgeCertificationService judge = new JudgeCertificationService(judgeTargets, judgeStore, judgeNotices, events,
				imageUrls, Clock.fixed(now, ZoneOffset.UTC));
		// 빈으로 부를 때의 @Transactional과 같게 트랜잭션 안에서 승인한다. 메달은 커밋 뒤에 준다.
		new TransactionTemplate(transactionManager).executeWithoutResult(
				status -> judge.approve(1L, challenge, pending));

		assertEquals(List.of("CERTIFICATION_1"), medals(3));
		assertEquals(List.of(challenge), medalChallenges());
		// 다시 불러도 같은 메달을 또 주지 않는다.
		Integer awardedAgain = new TransactionTemplate(transactionManager)
				.execute(status -> awardMedals.awardForCertification(challenge, List.of(3L), now));
		assertEquals(0, awardedAgain);
		assertEquals(List.of("CERTIFICATION_1"), medals(3));
	}

	@Test
	void rolledBackApprovalGivesNoMedalAndEventOutsideTransactionIsHandledAtOnce() {
		long challenge = challenge("IN_PROGRESS", "2026-11-26");
		long earlier = challenge("ENDED", "2026-11-07");
		long member = participant(challenge, 3, "MEMBER", "ACTIVE", null);
		long earlierMember = participant(earlier, 3, "MEMBER", "COMPLETED", LocalDateTime.of(2026, 11, 8, 3, 5));
		for (int d = 1; d <= 7; d++) {
			cert(earlier, earlierMember, d, "APPROVED");
		}
		for (int d = 20; d <= 22; d++) {
			cert(challenge, member, d, "APPROVED");
		}
		CertificationApprovedEvent approved = new CertificationApprovedEvent(challenge, List.of(member), DAY_AFTER_END);

		new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
			events.publishEvent(approved);
			status.setRollbackOnly();
		});
		assertEquals(List.of(), medals(3));

		events.publishEvent(approved);
		assertEquals(List.of("CERTIFICATION_1"), medals(3));
	}

	@Test
	void sameMedalIsStoredOncePerUser() {
		long medalId = jdbc.sql("SELECT id FROM morak.medal WHERE code = 'HOST_1'").query(Long.class).single();

		assertTrue(userMedalStore.save(1L, medalId, 100L, DAY_AFTER_END));
		assertFalse(userMedalStore.save(1L, medalId, 200L, DAY_AFTER_END));
	}

	@Test
	void awardingJoinsTheCallersTransaction() {
		assertThrows(IllegalTransactionStateException.class,
				() -> awardMedals.awardForCompletion(1L, List.of(1L), DAY_AFTER_END));
	}

	private FinalizeChallengesService finalizeService() {
		return new FinalizeChallengesService(finalizeStore, finalizeTargets, finalizeNotices, events, transactionManager,
				Clock.fixed(DAY_AFTER_END, ZoneOffset.UTC));
	}

	private long challenge(String status, String endDate) {
		LocalDate end = LocalDate.parse(endDate);
		return jdbc.sql("""
				INSERT INTO morak.challenge (owner_user_id, title, category, visibility, invite_code, status, start_date,
											end_date, duration_weeks, capacity, point_amount, created_at, updated_at)
				VALUES (1, '테스트 챌린지', 'STUDY', 'PUBLIC', :code, :status, :startDate, :endDate, 1, 10, 0, now(), now())
				RETURNING id
				""")
				.param("code", String.valueOf(INVITE_SEQ.incrementAndGet()))
				.param("status", status)
				.param("startDate", end.minusDays(6))
				.param("endDate", end)
				.query(Long.class)
				.single();
	}

	private long participant(long challengeId, long userId, String role, String status, LocalDateTime endedAtUtc) {
		LocalDateTime joined = LocalDateTime.of(2026, 11, 1, 0, 0).plusMinutes(userId);
		String endReason = switch (status) {
			case "EXPELLED" -> "FAIL_LIMIT";
			case "EARLY_ENDED" -> "EARLY_END";
			case "COMPLETED" -> "COMPLETED";
			default -> null;
		};
		return jdbc.sql("""
				INSERT INTO morak.participation (challenge_id, user_id, role, status, point_status, applied_at, joined_at,
												ended_at, end_reason)
				VALUES (:challengeId, :userId, :role, :status, 'NONE', :joined, :joined, :endedAt, :endReason)
				RETURNING id
				""")
				.param("challengeId", challengeId)
				.param("userId", userId)
				.param("role", role)
				.param("status", status)
				.param("joined", joined)
				.param("endedAt", endedAtUtc, java.sql.Types.TIMESTAMP)
				.param("endReason", endReason, java.sql.Types.VARCHAR)
				.query(Long.class)
				.single();
	}

	private void cert(long challengeId, long participationId, int dayOfMonth, String status) {
		jdbc.sql("""
				INSERT INTO morak.certification (challenge_id, participation_id, cert_date, status, submitted_at, updated_at)
				VALUES (:challengeId, :participationId, :day, :status, :submittedAt, now())
				""")
				.param("challengeId", challengeId)
				.param("participationId", participationId)
				.param("day", LocalDate.of(2026, 11, dayOfMonth))
				.param("status", status)
				.param("submittedAt", "FAILED".equals(status) ? null : LocalDateTime.of(2026, 11, dayOfMonth, 5, 0),
						java.sql.Types.TIMESTAMP)
				.update();
	}

	/** 판정 대기 인증. 판정 마감은 다음 날 12:00 KST다. */
	private long pendingCert(long challengeId, long participationId, int dayOfMonth) {
		return jdbc.sql("""
				INSERT INTO morak.certification (challenge_id, participation_id, cert_date, status, submitted_at,
												judge_due_at, updated_at)
				VALUES (:challengeId, :participationId, :day, 'PENDING', :submittedAt, :due, now())
				RETURNING id
				""")
				.param("challengeId", challengeId)
				.param("participationId", participationId)
				.param("day", LocalDate.of(2026, 11, dayOfMonth))
				.param("submittedAt", LocalDateTime.of(2026, 11, dayOfMonth, 5, 0))
				.param("due", LocalDateTime.of(2026, 11, dayOfMonth + 1, 3, 0))
				.query(Long.class)
				.single();
	}

	private List<String> medals(long userId) {
		return jdbc.sql("""
				SELECT m.code FROM morak.user_medal um JOIN morak.medal m ON m.id = um.medal_id
				WHERE um.user_id = :userId ORDER BY m.code
				""").param("userId", userId).query(String.class).list();
	}

	private List<Long> medalChallenges() {
		return jdbc.sql("SELECT DISTINCT challenge_id FROM morak.user_medal").query(Long.class).list();
	}
}
