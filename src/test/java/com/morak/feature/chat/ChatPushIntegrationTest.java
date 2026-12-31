package com.morak.feature.chat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.morak.feature.chat.application.service.ChatMessageService;
import com.morak.feature.notification.application.dto.PushMessage;
import com.morak.feature.notification.application.dto.PushTicket;
import com.morak.feature.notification.application.port.out.PushGateway;
import com.morak.feature.notification.application.service.PushTokenService;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/** 채팅 전송이 커밋된 뒤 같은 팀의 참여 중인 다른 사람에게만 푸시가 나가는지 확인한다. Docker가 실행 중이어야 한다. */
@SpringBootTest(
		properties = {
			"morak.auth.jwt.secret=integration-test-secret-integration-test-secret",
			"morak.push.expo.enabled=true"
		})
class ChatPushIntegrationTest {

	@TestConfiguration(proxyBeanMethods = false)
	static class Containers {

		@Bean
		@ServiceConnection
		PostgreSQLContainer postgres() {
			return new PostgreSQLContainer(DockerImageName.parse("postgres:latest"));
		}
	}

	@Autowired
	private ChatMessageService chatMessageService;

	@Autowired
	private PushTokenService pushTokenService;

	@Autowired
	private JdbcClient jdbc;

	@MockitoBean
	private PushGateway gateway;

	@Test
	void pushesToOtherActiveMembersOnlyWithPreviewAndChatPath() {
		long challengeId = challenge();
		participant(challengeId, 101L, "ACTIVE");
		participant(challengeId, 102L, "ACTIVE");
		participant(challengeId, 103L, "EXPELLED");
		participant(challengeId, 104L, "PENDING");
		for (long userId = 101; userId <= 104; userId++) {
			pushTokenService.register(userId, "ExponentPushToken[u" + userId + "]", null);
		}
		when(gateway.send(any())).thenReturn(List.of(PushTicket.accepted("t1")));
		UUID clientMessageId = UUID.randomUUID();

		chatMessageService.send(challengeId, 101L, clientMessageId, "가".repeat(101), null);
		chatMessageService.send(challengeId, 101L, clientMessageId, "가".repeat(101), null);

		@SuppressWarnings("unchecked")
		ArgumentCaptor<List<PushMessage>> captor = ArgumentCaptor.forClass(List.class);
		verify(gateway, timeout(5_000)).send(captor.capture());
		assertEquals(
				List.of(new PushMessage(
						"ExponentPushToken[u102]",
						"채팅 푸시",
						"팀원: " + "가".repeat(100) + "…",
						"/challenges/" + challengeId + "/chat")),
				captor.getValue());
		verify(gateway, after(1_000).times(1)).send(any());
	}

	private long challenge() {
		return jdbc.sql("""
				INSERT INTO morak.challenge (owner_user_id, title, category, visibility, invite_code, status, start_date,
											end_date, duration_weeks, capacity, point_amount, created_at, updated_at)
				VALUES (101, '채팅 푸시', 'STUDY', 'PUBLIC', 'PUSH01', 'IN_PROGRESS', CURRENT_DATE,
						CURRENT_DATE + 13, 2, 10, 0, now(), now())
				RETURNING id
				""").query(Long.class).single();
	}

	private void participant(long challengeId, long userId, String status) {
		jdbc.sql("""
				INSERT INTO morak.participation (challenge_id, user_id, role, status, point_status, applied_at, joined_at)
				VALUES (:challengeId, :userId, 'MEMBER', :status, 'NONE', now(), now())
				""")
				.param("challengeId", challengeId)
				.param("userId", userId)
				.param("status", status)
				.update();
	}
}
