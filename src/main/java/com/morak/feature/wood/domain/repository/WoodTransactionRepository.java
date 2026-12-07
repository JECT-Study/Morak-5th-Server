package com.morak.feature.wood.domain.repository;

import com.morak.feature.wood.domain.entity.WoodTransaction;
import java.util.Optional;

public interface WoodTransactionRepository {

	WoodTransaction save(WoodTransaction transaction);

	/** 이미 처리한 거래인지 확인할 때 쓴다. idempotency_key는 유니크다. */
	Optional<WoodTransaction> findByIdempotencyKey(String idempotencyKey);
}
