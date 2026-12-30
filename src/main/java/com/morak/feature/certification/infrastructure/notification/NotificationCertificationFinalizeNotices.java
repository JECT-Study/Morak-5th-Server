package com.morak.feature.certification.infrastructure.notification;

import com.morak.feature.certification.application.port.out.CertificationFinalizeNotices;
import com.morak.feature.notification.application.dto.NotificationContent;
import com.morak.feature.notification.application.dto.NotifyCommand;
import com.morak.feature.notification.application.service.NotificationService;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
class NotificationCertificationFinalizeNotices implements CertificationFinalizeNotices {

	private final NotificationService notifications;
	private final JdbcClient jdbc;

	NotificationCertificationFinalizeNotices(NotificationService notifications, JdbcClient jdbc) {
		this.notifications = notifications;
		this.jdbc = jdbc;
	}

	@Override
	public void ended(long challengeId) {
		jdbc.sql("""
				SELECT p.id, p.user_id, ch.title
				FROM morak.participation p
				JOIN morak.challenge ch ON ch.id = p.challenge_id
				WHERE p.challenge_id = :id AND p.status IN ('COMPLETED', 'EARLY_ENDED')
				ORDER BY p.id
				""")
				.param("id", challengeId)
				.query((rs, rowNum) -> new NotifyCommand(rs.getLong("user_id"),
						new NotificationContent.ChallengeEnded(rs.getString("title")), "CHALLENGE", challengeId,
						"CHALLENGE_ENDED:" + rs.getLong("id")))
				.list()
				.forEach(notifications::notify);
	}
}
