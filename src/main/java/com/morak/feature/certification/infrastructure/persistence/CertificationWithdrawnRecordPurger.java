package com.morak.feature.certification.infrastructure.persistence;

import com.morak.feature.certification.application.port.out.CertificationImageStorage;
import com.morak.feature.user.application.port.out.WithdrawnRecordPurger;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * 탈퇴 사용자의 인증 사진·글·링크·반려 사유·좋아요를 지운다. 인증 행(날짜·판정 결과)은 팀 달성률과 정산 기록이 달라지지
 * 않도록 남긴다.
 */
@Component
class CertificationWithdrawnRecordPurger implements WithdrawnRecordPurger {

	private static final String OWN_CERTIFICATIONS = """
			SELECT c.id FROM morak.certification c
			JOIN morak.participation p ON p.id = c.participation_id
			WHERE p.user_id = :userId
			""";

	private final JdbcClient jdbc;
	private final Optional<CertificationImageStorage> storage;

	CertificationWithdrawnRecordPurger(JdbcClient jdbc, Optional<CertificationImageStorage> storage) {
		this.jdbc = jdbc;
		this.storage = storage;
	}

	@Override
	public void deleteFiles(long userId) {
		List<String> keys = jdbc.sql("SELECT image_key FROM morak.certification_image WHERE certification_id IN ("
				+ OWN_CERTIFICATIONS + ")")
				.param("userId", userId)
				.query(String.class)
				.list();
		if (keys.isEmpty()) {
			return;
		}
		// 저장소가 꺼진 채로 키만 지우면 파일을 다시 찾을 수 없다.
		CertificationImageStorage bucket = storage.orElseThrow(
				() -> new IllegalStateException("인증 사진 저장소가 꺼져 있어 파일을 지울 수 없다"));
		keys.forEach(bucket::delete);
	}

	@Override
	public void deleteRecords(long userId) {
		update("DELETE FROM morak.certification_image WHERE certification_id IN (" + OWN_CERTIFICATIONS + ")", userId);
		update("DELETE FROM morak.certification_reaction WHERE user_id = :userId OR certification_id IN ("
				+ OWN_CERTIFICATIONS + ")", userId);
		update("UPDATE morak.certification SET content = NULL, link_url = NULL, reject_reason = NULL WHERE id IN ("
				+ OWN_CERTIFICATIONS + ")", userId);
	}

	private void update(String sql, long userId) {
		jdbc.sql(sql).param("userId", userId).update();
	}
}
