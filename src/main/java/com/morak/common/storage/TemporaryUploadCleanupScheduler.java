package com.morak.common.storage;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 직접 업로드 URL만 받고 저장하지 않은 tmp/ 사진을 지운다(D-61). 업로드 URL은 2시간 유효하므로 하루 지난 것만 지운다.
 * 여러 번 돌아도 결과가 같다. 한 버킷이 실패해도 다른 버킷은 정리한다.
 */
// TODO(D-61): 04:30 KST·하루 보관은 PM 확인 전 제안값이다.
@Component
class TemporaryUploadCleanupScheduler {

	static final Duration KEEP = Duration.ofDays(1);
	private static final Logger log = LoggerFactory.getLogger(TemporaryUploadCleanupScheduler.class);

	private final List<DirectUploadStorage> storages;
	private final Clock clock;

	TemporaryUploadCleanupScheduler(List<DirectUploadStorage> storages, Clock clock) {
		this.storages = storages;
		this.clock = clock;
	}

	@Scheduled(cron = "${morak.storage.tmp-cleanup.cron:0 30 4 * * *}", zone = "Asia/Seoul")
	void cleanUp() {
		Instant cutoff = clock.instant().minus(KEEP);
		for (DirectUploadStorage storage : storages) {
			try {
				int deleted = storage.deleteTemporaryBefore(cutoff);
				log.info("Removed unconfirmed uploads storage={} count={}", storage.getClass().getSimpleName(), deleted);
			} catch (RuntimeException exception) {
				log.warn("Could not remove unconfirmed uploads storage={}", storage.getClass().getSimpleName(), exception);
			}
		}
	}
}
