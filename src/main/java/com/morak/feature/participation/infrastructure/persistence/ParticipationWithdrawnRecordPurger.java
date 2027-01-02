package com.morak.feature.participation.infrastructure.persistence;

import com.morak.feature.user.application.port.out.WithdrawnRecordPurger;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** 탈퇴 사용자가 직접 쓴 지원 메시지와 그에 대한 거절 사유를 지운다. 참여 이력 자체는 남긴다. */
@Component
class ParticipationWithdrawnRecordPurger implements WithdrawnRecordPurger {

	private final JdbcClient jdbc;

	ParticipationWithdrawnRecordPurger(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	@Override
	public void deleteRecords(long userId) {
		jdbc.sql("UPDATE morak.participation SET apply_message = NULL, reject_reason = NULL WHERE user_id = :userId")
				.param("userId", userId)
				.update();
	}
}
