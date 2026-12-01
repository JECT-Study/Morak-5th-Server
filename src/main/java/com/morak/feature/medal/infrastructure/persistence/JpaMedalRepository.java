package com.morak.feature.medal.infrastructure.persistence;

import com.morak.feature.medal.domain.entity.Medal;
import org.springframework.data.jpa.repository.JpaRepository;

interface JpaMedalRepository extends JpaRepository<Medal, Long> {}
