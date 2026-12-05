package com.morak.feature.medal.infrastructure.persistence;

import com.morak.feature.medal.domain.entity.Medal;
import com.morak.feature.medal.domain.repository.MedalRepository;
import java.util.List;
import org.springframework.stereotype.Repository;

@Repository
class MedalRepositoryAdapter implements MedalRepository {

	private final JpaMedalRepository jpa;

	MedalRepositoryAdapter(JpaMedalRepository jpa) {
		this.jpa = jpa;
	}

	@Override
	public List<Medal> findAll() {
		return jpa.findAll();
	}
}
