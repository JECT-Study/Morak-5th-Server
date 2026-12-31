package com.morak.feature.wood.domain.repository;

import com.morak.feature.wood.domain.entity.WoodAccount;
import java.time.LocalDateTime;
import java.util.Optional;

public interface WoodAccountRepository {

	Optional<WoodAccount> findByUserId(Long userId);

	/**
	 * 유저의 계정 행을 잠그고 계정 ID를 돌려준다. 계정이 없으면 잔액 0으로 만든 뒤 잠근다 (UPSERT).
	 * 락은 트랜잭션이 끝날 때 풀리므로, 같은 유저의 잔액 변경은 한 번에 하나씩만 진행된다.
	 */
	Long lockForUpdate(Long userId, LocalDateTime nowUtc);

	/** 잠근 계정의 지금 잔액. */
	long readBalance(Long accountId);

	/** 잔액을 amount만큼 늘리고(음수면 줄인다) 바뀐 잔액을 돌려준다. */
	long increase(Long accountId, long amount, LocalDateTime nowUtc);
}
