package com.morak.feature.user.application.service;

import com.morak.feature.user.application.port.out.WithdrawnRecordPurger;
import com.morak.feature.user.application.port.out.WithdrawnUserStore;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 탈퇴일부터 3개월이 지난 사용자의 인증 사진·채팅·개인 기록·재가입 확인 정보를 지운다(약관의 보관 기간).
 * 사용자마다 따로 처리해 한 명이 실패해도 나머지는 지우고, 실패한 사람은 다음 실행에서 다시 시도한다.
 *
 * <p>TODO(D-68): 삭제 범위(남기는 숫자 기록 포함)는 PM 확인 전이다.
 */
@Service
public class PurgeWithdrawnRecordsService {

	static final int RETENTION_MONTHS = 3;

	private static final Logger log = LoggerFactory.getLogger(PurgeWithdrawnRecordsService.class);

	private final WithdrawnUserStore users;
	private final List<WithdrawnRecordPurger> purgers;
	private final TransactionTemplate transaction;
	private final Clock clock;

	public PurgeWithdrawnRecordsService(WithdrawnUserStore users, List<WithdrawnRecordPurger> purgers,
			TransactionTemplate transaction, Clock clock) {
		this.users = users;
		this.purgers = purgers;
		this.transaction = transaction;
		this.clock = clock;
	}

	/** @return 이번에 삭제를 마친 사용자 수 */
	public int purgeExpired() {
		LocalDateTime now = LocalDateTime.now(clock);
		int purged = 0;
		for (long userId : users.findPurgeTargets(now.minusMonths(RETENTION_MONTHS))) {
			try {
				purgers.forEach(purger -> purger.deleteFiles(userId));
				transaction.executeWithoutResult(status -> {
					purgers.forEach(purger -> purger.deleteRecords(userId));
					users.markPurged(userId, now);
				});
				purged++;
			} catch (RuntimeException exception) {
				log.error("탈퇴 사용자 기록 삭제 실패. userId={}", userId, exception);
			}
		}
		return purged;
	}
}
