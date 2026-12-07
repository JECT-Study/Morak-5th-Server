package com.morak.feature.wood.domain.repository;

import com.morak.feature.wood.domain.entity.WoodTransaction;
import java.util.List;
import java.util.Optional;

public interface WoodTransactionRepository {

	WoodTransaction save(WoodTransaction transaction);

	/** 이미 처리한 거래인지 확인할 때 쓴다. idempotency_key는 유니크다. */
	Optional<WoodTransaction> findByIdempotencyKey(String idempotencyKey);

	/** 계정의 거래를 id 내림차순으로 limit개. beforeId가 있으면 그보다 작은 id만. */
	List<WoodTransaction> findByAccountId(Long accountId, Long beforeId, int limit);
}
