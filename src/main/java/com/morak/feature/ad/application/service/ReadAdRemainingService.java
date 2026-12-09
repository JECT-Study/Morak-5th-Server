package com.morak.feature.ad.application.service;

import com.morak.feature.ad.application.dto.result.AdRemaining;
import com.morak.feature.ad.application.port.out.AdRewardPoints;
import com.morak.feature.ad.domain.policy.AdRewardPolicy;
import org.springframework.stereotype.Service;

/** 오늘 광고 보상을 몇 번 더 받을 수 있는지 읽기만 한다. 토큰을 발급하거나 횟수를 바꾸지 않는다. */
@Service
public class ReadAdRemainingService {

	private final AdRewardPoints points;

	public ReadAdRemainingService(AdRewardPoints points) {
		this.points = points;
	}

	public AdRemaining read(long userId) {
		int used = points.todayRewardCount(userId);
		return new AdRemaining(Math.max(0, AdRewardPolicy.DAILY_LIMIT - used), AdRewardPolicy.DAILY_LIMIT);
	}
}
