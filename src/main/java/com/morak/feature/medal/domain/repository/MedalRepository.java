package com.morak.feature.medal.domain.repository;

import com.morak.feature.medal.domain.entity.Medal;
import java.util.List;

public interface MedalRepository {

	/** 모든 메달. 순서는 보장하지 않는다. */
	List<Medal> findAll();
}
