package com.morak.feature.participation.infrastructure.settlement;

import com.morak.feature.participation.application.port.out.SettlementPayouts;
import com.morak.feature.point.application.service.PointService;
import com.morak.feature.wood.application.service.WoodService;
import org.springframework.stereotype.Component;

/** 정산 반환 포트를 포인트·장작 모듈의 공개 서비스로 연결한다. */
@Component
class PointWoodSettlementPayouts implements SettlementPayouts {

	private final PointService points;
	private final WoodService wood;

	PointWoodSettlementPayouts(PointService points, WoodService wood) {
		this.points = points;
		this.wood = wood;
	}

	@Override
	public void payPoint(long userId, long participationId, String challengeTitle, int amount) {
		points.settle(userId, participationId, challengeTitle, amount);
	}

	@Override
	public void payWood(long userId, long participationId, String challengeTitle, int amount) {
		wood.settle(userId, participationId, challengeTitle, amount);
	}
}
