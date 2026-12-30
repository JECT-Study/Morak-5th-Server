package com.morak.feature.user.application.port.out;

import java.time.LocalDateTime;
import java.util.List;

public interface WithdrawnUserStore {

	/** 탈퇴 시각(UTC)이 cutoff 이전이고 아직 기록을 지우지 않은 사용자. */
	List<Long> findPurgeTargets(LocalDateTime cutoff);

	void markPurged(long userId, LocalDateTime purgedAt);
}
