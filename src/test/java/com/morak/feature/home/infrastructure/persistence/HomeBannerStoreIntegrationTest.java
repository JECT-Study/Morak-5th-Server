package com.morak.feature.home.infrastructure.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.morak.feature.home.application.port.out.HomeBannerStore;
import com.morak.feature.home.application.port.out.HomeBannerStore.News;
import com.morak.feature.home.application.port.out.HomeBannerStore.TodayChallenge;
import java.time.LocalDate;
import java.time.LocalDateTime;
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

/** 홈 알림 칸 조회(D-69)를 실제 PostgreSQL로 검증한다. Docker가 실행 중이어야 한다. */
@SpringBootTest(properties = "morak.auth.jwt.secret=integration-test-secret-integration-test-secret")
class HomeBannerStoreIntegrationTest {

	private static final LocalDate TODAY = LocalDate.of(2026, 11, 10);
	private static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 10, 3, 0);
	private static final long ME = 910_001;

	@TestConfiguration(proxyBeanMethods = false)
	static class Containers {

		@Bean
		@ServiceConnection
		PostgreSQLContainer postgres() {
			return new PostgreSQLContainer(DockerImageName.parse("postgres:latest"));
		}
	}

	@Autowired private JdbcClient jdbc;
	@Autowired private HomeBannerStore store;

	private long seq = 300_000;

	@BeforeEach
	void setUp() {
		jdbc.sql("DELETE FROM morak.notification").update();
		jdbc.sql("DELETE FROM morak.certification_image").update();
		jdbc.sql("DELETE FROM morak.certification").update();
		jdbc.sql("DELETE FROM morak.participation").update();
		jdbc.sql("DELETE FROM morak.challenge").update();
	}

	@Test
	void unreadNewsKeepsOnlyRecentBannerTypesAndReadsCertificationIdAndMyPoint() {
		long challenge = challenge("IN_PROGRESS", TODAY.minusDays(3));
		participant(challenge, ME, "MEMBER", "ACTIVE", 1500);
		notification(challenge, "CERTIFICATION_REJECTED", "CERTIFICATION_REJECTED:42", NOW, false);
		notification(challenge, "EXPELLED", "EXPELLED:1", NOW, true);
		notification(challenge, "CHALLENGE_ENDED", "CHALLENGE_ENDED:1", NOW.minusDays(8), false);
		notification(challenge, "PARTICIPATION_APPROVED", "PARTICIPATION_APPROVED:1", NOW, false);

		var news = store.findUnreadNews(ME, NOW.minusDays(7));

		assertEquals(1, news.size());
		News rejected = news.getFirst();
		assertEquals("CERTIFICATION_REJECTED", rejected.type());
		assertEquals(42L, rejected.certificationId());
		assertEquals(1500, rejected.pointAmount());
	}

	@Test
	void todayChallengesMarkSubmissionAndLastChance() {
		// 14일 챌린지의 퇴장 기준은 3회라, 2회 실패하면 마지막 기회다.
		long challenge = challenge("IN_PROGRESS", TODAY.minusDays(3));
		long mine = participant(challenge, ME, "MEMBER", "ACTIVE", 0);
		certification(challenge, mine, TODAY.minusDays(2), "FAILED");

		TodayChallenge oneFail = store.findTodayChallenges(ME, TODAY).getFirst();
		assertEquals(false, oneFail.submitted());
		assertEquals(false, oneFail.lastChance());

		certification(challenge, mine, TODAY.minusDays(1), "REJECTED");
		certification(challenge, mine, TODAY, "PENDING");

		TodayChallenge twoFails = store.findTodayChallenges(ME, TODAY).getFirst();
		assertTrue(twoFails.submitted());
		assertTrue(twoFails.lastChance());
	}

	@Test
	void pendingApplicationsAreCountedForHostAndUpcomingIsSoonestStart() {
		long later = challenge("RECRUITING", TODAY.plusDays(5));
		long sooner = challenge("RECRUITING", TODAY.plusDays(3));
		participant(later, ME, "HOST", "ACTIVE", 0);
		participant(sooner, ME, "MEMBER", "ACTIVE", 0);
		participant(later, ++seq, "MEMBER", "PENDING", 0);
		participant(later, ++seq, "MEMBER", "PENDING", 0);
		participant(sooner, ++seq, "MEMBER", "PENDING", 0);

		var pending = store.findPendingApplications(ME).orElseThrow();
		assertEquals(later, pending.challengeId());
		assertEquals(2, pending.count());
		assertEquals(sooner, store.findUpcoming(ME, TODAY).orElseThrow().challengeId());
	}

	private long challenge(String status, LocalDate start) {
		return jdbc.sql("""
				INSERT INTO morak.challenge (owner_user_id, title, category, invite_code, status, start_date, end_date,
											duration_weeks, capacity, point_amount, created_at, updated_at)
				VALUES (1, '테스트 챌린지', 'STUDY', :code, :status, :start, :end, 2, 5, 0, now(), now())
				RETURNING id
				""")
				.param("code", String.valueOf(++seq))
				.param("status", status)
				.param("start", start)
				.param("end", start.plusDays(13))
				.query(Long.class)
				.single();
	}

	private long participant(long challengeId, long userId, String role, String status, int pointAmount) {
		return jdbc.sql("""
				INSERT INTO morak.participation (challenge_id, user_id, role, status, point_amount, applied_at, joined_at)
				VALUES (:challengeId, :userId, :role, :status, :point, now(), now())
				RETURNING id
				""")
				.param("challengeId", challengeId)
				.param("userId", userId)
				.param("role", role)
				.param("status", status)
				.param("point", pointAmount)
				.query(Long.class)
				.single();
	}

	private void certification(long challengeId, long participationId, LocalDate day, String status) {
		jdbc.sql("""
				INSERT INTO morak.certification (challenge_id, participation_id, cert_date, status, submitted_at, updated_at)
				VALUES (:challengeId, :participationId, :day, :status, :submittedAt, now())
				""")
				.param("challengeId", challengeId)
				.param("participationId", participationId)
				.param("day", day)
				.param("status", status)
				.param("submittedAt", status.equals("FAILED") ? null : day.atTime(1, 0), java.sql.Types.TIMESTAMP)
				.update();
	}

	private void notification(long challengeId, String type, String dedupKey, LocalDateTime createdAt, boolean read) {
		jdbc.sql("""
				INSERT INTO morak.notification
					(recipient_user_id, type, title, body, target_type, target_id, dedup_key, read_at, created_at)
				VALUES (:userId, :type, '제목', '본문', 'CHALLENGE', :challengeId, :dedupKey, :readAt, :createdAt)
				""")
				.param("userId", ME)
				.param("type", type)
				.param("challengeId", challengeId)
				.param("dedupKey", dedupKey)
				.param("readAt", read ? createdAt : null, java.sql.Types.TIMESTAMP)
				.param("createdAt", createdAt)
				.update();
	}
}
