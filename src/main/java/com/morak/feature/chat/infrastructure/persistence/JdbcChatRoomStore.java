package com.morak.feature.chat.infrastructure.persistence;

import com.morak.feature.chat.application.port.out.ChatRoomStore;
import com.morak.feature.chat.domain.entity.ChatMessageType;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** 채팅방 목록용 집계와 읽음 위치(chat_read_cursor). 시각 컬럼은 UTC다(위키 §3). */
@Component
public class JdbcChatRoomStore implements ChatRoomStore {

	private static final LocalDateTime EPOCH = LocalDateTime.of(1970, 1, 1, 0, 0);

	private final JdbcClient jdbc;

	public JdbcChatRoomStore(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	@Override
	public Optional<LastMessage> findLastMessage(long challengeId, Instant until) {
		String untilClause = until == null ? "" : " AND created_at <= :until";
		var query = jdbc.sql("""
				SELECT id, message_type, content, created_at FROM morak.chat_message
				WHERE challenge_id = :challengeId%s
				ORDER BY id DESC LIMIT 1
				""".formatted(untilClause))
				.param("challengeId", challengeId);
		if (until != null) {
			query.param("until", toUtc(until));
		}
		return query.query((rs, rowNum) -> new LastMessage(
						rs.getLong("id"),
						ChatMessageType.valueOf(rs.getString("message_type")),
						rs.getString("content"),
						rs.getObject("created_at", LocalDateTime.class).toInstant(ZoneOffset.UTC)))
				.optional();
	}

	@Override
	public int countUnread(long challengeId, long userId, long participationId, Instant joinedAt) {
		return jdbc.sql("""
				SELECT COUNT(*) FROM (
					SELECT 1 FROM morak.chat_message m
					WHERE m.challenge_id = :challengeId
					AND m.id > COALESCE((
						SELECT c.last_read_message_id FROM morak.chat_read_cursor c
						WHERE c.challenge_id = :challengeId AND c.user_id = :userId), 0)
					AND m.created_at >= :joinedAt
					AND (m.participation_id IS NULL OR m.participation_id <> :participationId)
					LIMIT :max
				) unread
				""")
				.param("challengeId", challengeId)
				.param("userId", userId)
				.param("participationId", participationId)
				.param("joinedAt", joinedAt == null ? EPOCH : toUtc(joinedAt))
				.param("max", MAX_UNREAD)
				.query(Integer.class)
				.single();
	}

	@Override
	public void advanceReadCursor(long challengeId, long userId, long messageId, Instant now) {
		jdbc.sql("""
				INSERT INTO morak.chat_read_cursor (challenge_id, user_id, last_read_message_id, updated_at)
				VALUES (:challengeId, :userId, :messageId, :now)
				ON CONFLICT (challenge_id, user_id) DO UPDATE
				SET last_read_message_id = GREATEST(chat_read_cursor.last_read_message_id, EXCLUDED.last_read_message_id),
					updated_at = EXCLUDED.updated_at
				""")
				.param("challengeId", challengeId)
				.param("userId", userId)
				.param("messageId", messageId)
				.param("now", toUtc(now))
				.update();
	}

	private static LocalDateTime toUtc(Instant instant) {
		return LocalDateTime.ofInstant(instant, ZoneOffset.UTC);
	}
}
