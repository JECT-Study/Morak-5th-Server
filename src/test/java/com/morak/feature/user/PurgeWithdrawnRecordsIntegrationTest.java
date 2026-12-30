package com.morak.feature.user;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.morak.feature.certification.application.port.out.CertificationImageStorage;
import com.morak.feature.user.application.service.PurgeWithdrawnRecordsService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/** 실제 PostgreSQL로 탈퇴 3개월 뒤 삭제를 검증한다. Docker가 필요하다. */
@SpringBootTest(properties = {
		"morak.auth.jwt.secret=integration-test-secret-integration-test-secret",
		"morak.auth.refresh-token-cleanup.cron=-",
		"morak.user.withdrawn-purge.cron=-"
})
class PurgeWithdrawnRecordsIntegrationTest {

	private static final long EXPIRED = 1L;
	private static final long RECENT = 2L;
	private static final long ACTIVE = 3L;

	@TestConfiguration(proxyBeanMethods = false)
	static class Containers {
		@Bean
		@ServiceConnection
		PostgreSQLContainer postgres() {
			return new PostgreSQLContainer(DockerImageName.parse("postgres:latest"));
		}
	}

	@Autowired private JdbcClient jdbc;
	@Autowired private PurgeWithdrawnRecordsService purge;
	@MockitoBean private CertificationImageStorage storage;

	@BeforeEach
	void setUp() {
		jdbc.sql("TRUNCATE morak.users, morak.social_account, morak.participation, morak.certification, "
				+ "morak.chat_message, morak.notification CASCADE").update();
		insertUser(EXPIRED, "WITHDRAWN", "now() - interval '4 months'");
		insertUser(RECENT, "WITHDRAWN", "now() - interval '2 months'");
		insertUser(ACTIVE, "ACTIVE", "NULL");
		for (long id : new long[] {EXPIRED, RECENT, ACTIVE}) {
			insertRecords(id);
		}
	}

	@Test
	void deletesOnlyRecordsPastRetentionAndIsSafeToRepeat() {
		assertEquals(1, purge.purgeExpired());
		assertEquals(0, purge.purgeExpired());

		verify(storage).delete("photo-1");
		verify(storage, never()).delete("photo-2");
		verify(storage, never()).delete("photo-3");
		for (String table : new String[] {"certification_image", "chat_message", "social_account", "notification"}) {
			assertEquals(2L, count("SELECT count(*) FROM morak." + table), table);
		}
		assertNull(jdbc.sql("SELECT content FROM morak.certification WHERE id = 1").query().singleRow().get("content"));
		assertNull(jdbc.sql("SELECT apply_message FROM morak.participation WHERE id = 1").query().singleRow()
				.get("apply_message"));
		assertEquals(3L, count("SELECT count(*) FROM morak.certification"));
		assertEquals(3L, count("SELECT count(*) FROM morak.participation"));
	}

	@Test
	void keepsRecordsWhenPhotoDeletionFailsSoTheNextRunRetries() {
		doThrow(new IllegalStateException("storage down")).when(storage).delete(anyString());

		assertEquals(0, purge.purgeExpired());

		assertEquals(3L, count("SELECT count(*) FROM morak.certification_image"));
		assertEquals(3L, count("SELECT count(*) FROM morak.chat_message"));
		assertEquals(3L, count("SELECT count(*) FROM morak.users WHERE records_purged_at IS NULL"));
	}

	private void insertUser(long id, String status, String deletedAt) {
		jdbc.sql("INSERT INTO morak.users (id, status, created_at, updated_at, deleted_at) "
				+ "OVERRIDING SYSTEM VALUE VALUES (" + id + ", '" + status + "', now(), now(), " + deletedAt + ")")
				.update();
	}

	/** 사용자 번호를 참가·인증 번호로 같이 쓴다. */
	private void insertRecords(long id) {
		run("INSERT INTO morak.social_account (user_id, provider, provider_user_id, created_at) "
				+ "VALUES (:id, 'KAKAO', 'kakao-' || :id, now())", id);
		run("INSERT INTO morak.participation (id, challenge_id, user_id, status, apply_message, applied_at) "
				+ "OVERRIDING SYSTEM VALUE VALUES (:id, 1, :id, 'COMPLETED', 'hello', now())", id);
		run("INSERT INTO morak.certification (id, challenge_id, participation_id, cert_date, content, status, "
				+ "submitted_at, updated_at) OVERRIDING SYSTEM VALUE "
				+ "VALUES (:id, 1, :id, current_date, 'done', 'APPROVED', now(), now())", id);
		run("INSERT INTO morak.certification_image (certification_id, image_key) VALUES (:id, 'photo-' || :id)", id);
		run("INSERT INTO morak.chat_message (challenge_id, participation_id, content, created_at) "
				+ "VALUES (1, :id, 'hi', now())", id);
		run("INSERT INTO morak.notification (recipient_user_id, type, title, body, created_at) "
				+ "VALUES (:id, 'TEST', 't', 'b', now())", id);
	}

	private void run(String sql, long id) {
		jdbc.sql(sql).param("id", id).update();
	}

	private long count(String sql) {
		return jdbc.sql(sql).query(Long.class).single();
	}
}
