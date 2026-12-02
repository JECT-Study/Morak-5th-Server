package com.morak.feature.chat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.morak.feature.certification.application.port.out.CertificationMemberRecordStore;
import com.morak.feature.chat.application.port.out.ChatRoomStore;
import com.morak.feature.chat.domain.repository.ChatMessageRepository;
import com.morak.feature.medal.application.port.out.MedalStore;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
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

/**
 * 채팅방 목록용 집계·읽음 위치, 퇴장 시각 이전 메시지 조회, 메달 조회·지급, 팀원 기록 조회의 SQL을 실제 PostgreSQL로 검증한다.
 * Docker가 실행 중이어야 한다.
 */
@SpringBootTest(properties = "morak.auth.jwt.secret=integration-test-secret-integration-test-secret")
class ChatRoomStoreIntegrationTest {

	private long challenge;
	private long mine;
	private long other;
	private static final Instant JOINED = Instant.parse("2026-12-01T00:00:00Z");

	@TestConfiguration(proxyBeanMethods = false)
	static class Containers {

		@Bean
		@ServiceConnection
		PostgreSQLContainer postgres() {
			return new PostgreSQLContainer(DockerImageName.parse("postgres:latest"));
		}
	}

	@Autowired private JdbcClient jdbc;
	@Autowired private ChatRoomStore roomStore;
	@Autowired private ChatMessageRepository messages;
	@Autowired private MedalStore medalStore;
	@Autowired private CertificationMemberRecordStore memberRecordStore;

	@BeforeEach
	void setUp() {
		jdbc.sql("DELETE FROM morak.chat_read_cursor").update();
		jdbc.sql("DELETE FROM morak.chat_message").update();
		jdbc.sql("DELETE FROM morak.user_medal").update();
		jdbc.sql("DELETE FROM morak.certification_image").update();
		jdbc.sql("DELETE FROM morak.certification").update();
		jdbc.sql("DELETE FROM morak.participation").update();
		jdbc.sql("DELETE FROM morak.challenge").update();
		challenge = jdbc.sql("""
				INSERT INTO morak.challenge (owner_user_id, title, category, visibility, invite_code, status, start_date,
											end_date, duration_weeks, capacity, point_amount, created_at, updated_at)
				VALUES (10, '채팅 테스트', 'STUDY', 'PUBLIC', 'CHAT01', 'IN_PROGRESS', DATE '2026-12-01',
						DATE '2026-12-14', 2, 10, 0, now(), now())
				RETURNING id
				""").query(Long.class).single();
		mine = participant(10);
		other = participant(20);
	}

	private long participant(long userId) {
		return jdbc.sql("""
				INSERT INTO morak.participation (challenge_id, user_id, role, status, point_status, applied_at, joined_at)
				VALUES (:challengeId, :userId, 'MEMBER', 'ACTIVE', 'NONE', :joined, :joined)
				RETURNING id
				""")
				.param("challengeId", challenge)
				.param("userId", userId)
				.param("joined", LocalDateTime.of(2026, 12, 1, 0, 0))
				.query(Long.class)
				.single();
	}

	@Test
	void lastMessageAndUnreadCountFollowTheReadCursor() {
		long before = userMessage(other, "합류 전", "2026-11-30T23:00:00");
		long first = userMessage(other, "남1", "2026-12-01T01:00:00");
		long own = userMessage(mine, "내 것", "2026-12-01T02:00:00");
		long system = systemMessage("경고 안내", "2026-12-01T03:00:00");

		var last = roomStore.findLastMessage(challenge, null).orElseThrow();
		assertEquals(system, last.id());
		assertEquals("경고 안내", last.content());
		assertEquals(Instant.parse("2026-12-01T03:00:00Z"), last.createdAt());
		assertEquals(first, roomStore.findLastMessage(challenge, Instant.parse("2026-12-01T01:30:00Z")).orElseThrow().id());

		// 합류 전 메시지·내가 보낸 메시지는 빼고 시스템 메시지는 센다.
		assertEquals(2, roomStore.countUnread(challenge, 10L, mine, JOINED));

		roomStore.advanceReadCursor(challenge, 10L, first, Instant.parse("2026-12-02T00:00:00Z"));
		assertEquals(1, roomStore.countUnread(challenge, 10L, mine, JOINED));

		// 읽음 위치는 앞으로만 간다.
		roomStore.advanceReadCursor(challenge, 10L, before, Instant.parse("2026-12-02T00:01:00Z"));
		assertEquals(1, roomStore.countUnread(challenge, 10L, mine, JOINED));

		roomStore.advanceReadCursor(challenge, 10L, system, Instant.parse("2026-12-02T00:02:00Z"));
		assertEquals(0, roomStore.countUnread(challenge, 10L, mine, JOINED));
		assertTrue(own > first);
	}

	@Test
	void lastIdAtOrBeforeCutsMessagesAtTheExpelTime() {
		long a = userMessage(other, "a", "2026-12-01T01:00:00");
		long b = userMessage(other, "b", "2026-12-01T02:00:00");
		userMessage(other, "c", "2026-12-01T03:00:00");

		assertEquals(Optional.of(b), messages.findLastIdAtOrBefore(challenge, LocalDateTime.parse("2026-12-01T02:00:00")));
		assertEquals(Optional.of(a), messages.findLastIdAtOrBefore(challenge, LocalDateTime.parse("2026-12-01T01:59:59")));
		assertEquals(Optional.empty(), messages.findLastIdAtOrBefore(challenge, LocalDateTime.parse("2026-12-01T00:00:00")));
	}

	@Test
	void medalsListAllSevenWithEarnedTimeAndInsertIsIdempotentPerMedal() {
		medalStore.insertEarned(10L, "COMPLETE_1", 1L, Instant.parse("2026-12-02T03:05:00Z"));
		medalStore.insertEarned(10L, "COMPLETE_1", 2L, Instant.parse("2026-12-03T03:05:00Z"));

		List<MedalStore.MedalRow> rows = medalStore.findAllWithEarned(10L);
		assertEquals(7, rows.size());

		assertEquals(7, rows.size());
		rows = rows.stream().sorted(java.util.Comparator.comparing(MedalStore.MedalRow::code)).toList();
		assertEquals("COMPLETE_1", rows.get(0).code());
		assertEquals(Instant.parse("2026-12-02T03:05:00Z"), rows.get(0).earnedAt());
		assertEquals(null, rows.get(1).earnedAt());
		assertEquals(1, medalStore.findEarnedCodes(10L).size());
		assertEquals(0, medalStore.findEarnedCodes(11L).size());
	}

	@Test
	void memberRecordRowsComeWithTheFirstImageNewestFirst() {
		long older = certification(other, "2026-11-30", "APPROVED");
		long newer = certification(other, "2026-12-01", "AUTO_APPROVED");
		certification(other, "2026-11-29", "FAILED");
		jdbc.sql("INSERT INTO morak.certification_image (certification_id, image_key, sort_order) VALUES (:id, :key, 0)")
				.param("id", newer).param("key", "k-new").update();

		List<CertificationMemberRecordStore.Row> rows = memberRecordStore.findByParticipation(other);

		assertEquals(List.of(newer, older, rows.get(2).certificationId()),
				rows.stream().map(CertificationMemberRecordStore.Row::certificationId).toList());
		assertEquals(LocalDate.of(2026, 12, 1), rows.get(0).certDate());
		assertEquals("k-new", rows.get(0).imageKey());
		assertEquals(null, rows.get(1).imageKey());
		assertEquals("FAILED", rows.get(2).status());
	}

	private long userMessage(long participationId, String content, String createdAtUtc) {
		return insertMessage(participationId, "USER", content, createdAtUtc);
	}

	private long systemMessage(String content, String createdAtUtc) {
		return insertMessage(null, "SYSTEM", content, createdAtUtc);
	}

	private long insertMessage(Long participationId, String type, String content, String createdAtUtc) {
		return jdbc.sql("""
				INSERT INTO morak.chat_message (challenge_id, participation_id, message_type, content, created_at)
				VALUES (:challengeId, :participationId, :type, :content, :createdAt)
				RETURNING id
				""")
				.param("challengeId", challenge)
				.param("participationId", participationId, java.sql.Types.BIGINT)
				.param("type", type)
				.param("content", content)
				.param("createdAt", LocalDateTime.parse(createdAtUtc))
				.query(Long.class)
				.single();
	}

	private long certification(long participationId, String certDate, String status) {
		return jdbc.sql("""
				INSERT INTO morak.certification (challenge_id, participation_id, cert_date, status, submitted_at, updated_at)
				VALUES (:challengeId, :participationId, CAST(:certDate AS date), :status, :submittedAt, now())
				RETURNING id
				""")
				.param("challengeId", challenge)
				.param("participationId", participationId)
				.param("certDate", certDate)
				.param("status", status)
				.param("submittedAt", "FAILED".equals(status) ? null : LocalDateTime.parse(certDate + "T05:00:00"),
						java.sql.Types.TIMESTAMP)
				.query(Long.class)
				.single();
	}
}
