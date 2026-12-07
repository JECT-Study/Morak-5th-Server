package com.morak.feature.wood.infrastructure.persistence;

import com.morak.feature.wood.domain.entity.WoodTransaction;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface JpaWoodTransactionRepository extends JpaRepository<WoodTransaction, Long> {

	Optional<WoodTransaction> findByIdempotencyKey(String idempotencyKey);
}
