package com.morak.feature.wood.infrastructure.persistence;

import com.morak.feature.wood.domain.entity.WoodTransaction;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface JpaWoodTransactionRepository extends JpaRepository<WoodTransaction, Long> {

	Optional<WoodTransaction> findByIdempotencyKey(String idempotencyKey);

	@Query("select t from WoodTransaction t where t.accountId = :accountId order by t.id desc")
	List<WoodTransaction> findLatest(@Param("accountId") Long accountId, Pageable pageable);

	@Query("select t from WoodTransaction t where t.accountId = :accountId and t.id < :beforeId order by t.id desc")
	List<WoodTransaction> findBefore(
			@Param("accountId") Long accountId, @Param("beforeId") Long beforeId, Pageable pageable);
}
