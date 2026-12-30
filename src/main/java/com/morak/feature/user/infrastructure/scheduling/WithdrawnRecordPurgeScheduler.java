package com.morak.feature.user.infrastructure.scheduling;

import com.morak.feature.user.application.service.PurgeWithdrawnRecordsService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 매일 04:00 KST 보관 기간이 끝난 탈퇴 사용자의 기록을 지운다(D-68). cron 값이 '-'면 실행하지 않는다. */
@Component
public class WithdrawnRecordPurgeScheduler {

	private static final Logger log = LoggerFactory.getLogger(WithdrawnRecordPurgeScheduler.class);

	private final PurgeWithdrawnRecordsService purge;

	public WithdrawnRecordPurgeScheduler(PurgeWithdrawnRecordsService purge) {
		this.purge = purge;
	}

	@Scheduled(cron = "${morak.user.withdrawn-purge.cron:0 0 4 * * *}", zone = "Asia/Seoul")
	public void run() {
		int purged = purge.purgeExpired();
		if (purged > 0) {
			log.info("탈퇴 사용자 기록 삭제 완료. users={}", purged);
		}
	}
}
