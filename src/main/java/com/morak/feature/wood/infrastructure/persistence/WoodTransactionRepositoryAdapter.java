package com.morak.feature.wood.infrastructure.persistence;

import com.morak.feature.wood.domain.entity.WoodTransaction;
import com.morak.feature.wood.domain.repository.WoodTransactionRepository;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Repository;

@Repository
public class WoodTransactionRepositoryAdapter implements WoodTransactionRepository {

	private final JpaWoodTransactionRepository jpaRepository;

	public WoodTransactionRepositoryAdapter(JpaWoodTransactionRepository jpaRepository) {
		this.jpaRepository = jpaRepository;
	}

	@Override
	public WoodTransaction save(WoodTransaction transaction) {
		return jpaRepository.save(transaction);
	}

	@Override
	public Optional<WoodTransaction> findByIdempotencyKey(String idempotencyKey) {
		return jpaRepository.findByIdempotencyKey(idempotencyKey);
	}

	@Override
	public List<WoodTransaction> findByAccountId(Long accountId, Long beforeId, int limit) {
		PageRequest page = PageRequest.of(0, limit);
		return beforeId == null
				? jpaRepository.findLatest(accountId, page)
				: jpaRepository.findBefore(accountId, beforeId, page);
	}
}
