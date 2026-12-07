package com.morak.feature.wood.infrastructure.persistence;

import com.morak.feature.wood.domain.entity.WoodAccount;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface JpaWoodAccountRepository extends JpaRepository<WoodAccount, Long> {

	Optional<WoodAccount> findByUserId(Long userId);
}
