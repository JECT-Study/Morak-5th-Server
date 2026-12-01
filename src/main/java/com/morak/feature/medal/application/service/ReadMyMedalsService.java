package com.morak.feature.medal.application.service;

import com.morak.feature.medal.application.query.MedalQuery;
import com.morak.feature.medal.application.query.MedalQuery.MedalInfo;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 내 프로필의 메달. 타인 프로필과 같은 기준(종류별 최고 레벨, 획득 순)으로 보여 준다. */
@Service
public class ReadMyMedalsService {

	private final MedalQuery medals;

	public ReadMyMedalsService(MedalQuery medals) {
		this.medals = medals;
	}

	@Transactional(readOnly = true)
	public List<MedalInfo> read(long userId) {
		return medals.findEarnedByUserIds(Set.of(userId)).getOrDefault(userId, List.of());
	}
}
