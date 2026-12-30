package com.morak.feature.notification.infrastructure.persistence;

import com.morak.feature.user.application.port.out.WithdrawnRecordPurger;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** 탈퇴 사용자가 받은 알림과 푸시 구독(토큰은 함께 삭제)을 지운다. */
@Component
class NotificationWithdrawnRecordPurger implements WithdrawnRecordPurger {

	private final JdbcClient jdbc;

	NotificationWithdrawnRecordPurger(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	@Override
	public void deleteRecords(long userId) {
		jdbc.sql("DELETE FROM morak.notification WHERE recipient_user_id = :userId").param("userId", userId).update();
		jdbc.sql("DELETE FROM morak.push_subscription WHERE user_id = :userId").param("userId", userId).update();
	}
}
