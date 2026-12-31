package com.morak.feature.report;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.morak.common.exception.BusinessException;
import com.morak.common.exception.ErrorCode;
import com.morak.feature.chat.application.service.ChatMessageService;
import com.morak.feature.report.application.dto.result.ReportView.Detail;
import com.morak.feature.report.application.service.ReadReportService;
import com.morak.feature.report.application.service.SubmitReportService;
import com.morak.feature.report.domain.exception.ReportErrorCode;
import com.morak.feature.report.domain.vo.ReportReason;
import com.morak.feature.report.domain.vo.ReportTargetType;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/** 위키 §4.12 신고 접수·운영진 조회. Docker가 실행 중이어야 한다. */
@SpringBootTest(properties = "morak.auth.jwt.secret=integration-test-secret-integration-test-secret")
class ReportIntegrationTest {

	@TestConfiguration(proxyBeanMethods = false)
	static class Containers {

		@Bean
		@ServiceConnection
		PostgreSQLContainer postgres() {
			return new PostgreSQLContainer(DockerImageName.parse("postgres:latest"));
		}
	}

	@Autowired
	private SubmitReportService submit;

	@Autowired
	private ReadReportService read;

	@Autowired
	private ChatMessageService chat;

	@Autowired
	private JdbcClient jdbc;

	@Test
	void storesSnapshotOfEachTargetAndRejectsUnviewableOnes() {
		long reporter = user("신고자");
		long author = user("작성자");
		long outsider = user("외부인");
		long challengeId = challenge();
		participant(challengeId, reporter);
		long authorParticipation = participant(challengeId, author);
		long approved = certification(challengeId, authorParticipation, 0, "APPROVED");
		long pending = certification(challengeId, authorParticipation, 1, "PENDING");
		long messageId = chat.send(challengeId, author, UUID.randomUUID(), "됐다!!!!", approved).id();

		UUID requestId = UUID.randomUUID();
		long certReport = submit.submit(reporter, requestId, ReportTargetType.CERTIFICATION, approved,
				ReportReason.SPAM, "  ");
		assertEquals(certReport, submit.submit(reporter, requestId, ReportTargetType.CERTIFICATION, approved,
				ReportReason.SPAM, null));
		long chatReport = submit.submit(reporter, UUID.randomUUID(), ReportTargetType.CHAT_MESSAGE, messageId,
				ReportReason.ABUSE, "가".repeat(300));
		long profileReport = submit.submit(outsider, UUID.randomUUID(), ReportTargetType.PROFILE, author,
				ReportReason.ETC, null);

		jdbc.sql("UPDATE morak.users SET nickname = '바뀐이름' WHERE id = :id").param("id", author).update();

		Detail cert = read.detail(certReport);
		assertEquals("작성자", cert.targetNickname());
		assertEquals("신고 챌린지", cert.challengeTitle());
		assertEquals("인증 글", cert.content());
		assertNull(cert.detail());
		Detail message = read.detail(chatReport);
		assertEquals("됐다!!!!", message.content());
		assertEquals(approved, message.certificationId());
		assertNull(read.detail(profileReport).challengeId());
		assertEquals(3, read.list(null, null).totalCount());
		assertEquals(chatReport, read.list(ReportTargetType.CHAT_MESSAGE, null).items().get(0).reportId());
		assertEquals(certReport, read.list(null, chatReport).items().get(0).reportId());

		assertRejected(ReportErrorCode.TARGET_NOT_FOUND, outsider, ReportTargetType.CERTIFICATION, approved);
		assertRejected(ReportErrorCode.TARGET_NOT_FOUND, outsider, ReportTargetType.CHAT_MESSAGE, messageId);
		assertRejected(ReportErrorCode.TARGET_NOT_FOUND, reporter, ReportTargetType.CERTIFICATION, pending);
		assertRejected(ReportErrorCode.TARGET_NOT_FOUND, reporter, ReportTargetType.PROFILE, 999_999L);
		assertRejected(ReportErrorCode.SELF_REPORT, author, ReportTargetType.CHAT_MESSAGE, messageId);
		assertRejected(ReportErrorCode.SELF_REPORT, author, ReportTargetType.CERTIFICATION, pending);
		assertRejected(ReportErrorCode.SELF_REPORT, author, ReportTargetType.PROFILE, author);
	}

	private void assertRejected(ErrorCode expected, long reporter, ReportTargetType type, long targetId) {
		BusinessException exception = assertThrows(BusinessException.class,
				() -> submit.submit(reporter, UUID.randomUUID(), type, targetId, ReportReason.ETC, null));
		assertEquals(expected, exception.getErrorCode());
	}

	private long user(String nickname) {
		return jdbc.sql("""
				INSERT INTO morak.users (nickname, status, onboarded_at, created_at, updated_at)
				VALUES (:nickname, 'ACTIVE', now(), now(), now())
				RETURNING id
				""").param("nickname", nickname).query(Long.class).single();
	}

	private long challenge() {
		return jdbc.sql("""
				INSERT INTO morak.challenge (owner_user_id, title, category, visibility, invite_code, status, start_date,
						end_date, duration_weeks, capacity, point_amount, created_at, updated_at)
				VALUES (1, '신고 챌린지', 'STUDY', 'PUBLIC', 'RPRT01', 'IN_PROGRESS', CURRENT_DATE,
						CURRENT_DATE + 13, 2, 10, 0, now(), now())
				RETURNING id
				""").query(Long.class).single();
	}

	private long participant(long challengeId, long userId) {
		return jdbc.sql("""
				INSERT INTO morak.participation (challenge_id, user_id, role, status, point_status, applied_at, joined_at)
				VALUES (:challengeId, :userId, 'MEMBER', 'ACTIVE', 'NONE', now(), now())
				RETURNING id
				""").param("challengeId", challengeId).param("userId", userId).query(Long.class).single();
	}

	private long certification(long challengeId, long participationId, int day, String status) {
		return jdbc.sql("""
				INSERT INTO morak.certification (challenge_id, participation_id, cert_date, content, status, submitted_at,
						updated_at)
				VALUES (:challengeId, :participationId, CURRENT_DATE + :day, '인증 글', :status, now(), now())
				RETURNING id
				""")
				.param("challengeId", challengeId)
				.param("participationId", participationId)
				.param("day", day)
				.param("status", status)
				.query(Long.class)
				.single();
	}
}
