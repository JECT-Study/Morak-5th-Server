package com.morak.feature.chat.infrastructure.persistence;

import com.morak.feature.user.application.port.out.WithdrawnRecordPurger;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** 탈퇴 사용자가 보낸 메시지(스토리 답글 포함)와 읽음 위치를 지운다. 다른 사람의 메시지는 남긴다. */
@Component
class ChatWithdrawnRecordPurger implements WithdrawnRecordPurger {

	private final JdbcClient jdbc;

	ChatWithdrawnRecordPurger(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	@Override
	public void deleteRecords(long userId) {
		jdbc.sql("""
				DELETE FROM morak.chat_message
				WHERE participation_id IN (SELECT id FROM morak.participation WHERE user_id = :userId)
				""")
				.param("userId", userId)
				.update();
		jdbc.sql("DELETE FROM morak.chat_read_cursor WHERE user_id = :userId")
				.param("userId", userId)
				.update();
	}
}
