package com.morak.feature.auth.infrastructure.persistence;

import com.morak.feature.user.application.port.out.WithdrawnRecordPurger;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** 재가입 확인용으로 보관하던 소셜 식별자와 남은 세션을 지운다. 이후 같은 계정은 새 회원으로 가입한다. */
@Component
class AuthWithdrawnRecordPurger implements WithdrawnRecordPurger {

	private final JdbcClient jdbc;

	AuthWithdrawnRecordPurger(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	@Override
	public void deleteRecords(long userId) {
		jdbc.sql("DELETE FROM morak.social_account WHERE user_id = :userId").param("userId", userId).update();
		jdbc.sql("DELETE FROM morak.refresh_token WHERE user_id = :userId").param("userId", userId).update();
	}
}
