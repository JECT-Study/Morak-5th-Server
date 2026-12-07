package com.morak.feature.participation.application.port.out;

/**
 * 정산 반환을 포인트·장작으로 지급한다(위키 §4.5). 모두 호출한 쪽의 트랜잭션에 참여한다. 참가자당 한 번만 반영된다(멱등키
 * SETTLE:{participationId}).
 */
public interface SettlementPayouts {

	/** 반환량 중 포인트 몫을 돌려준다. 걸어 둔 포인트 이하만 가능하다. 포인트 계정은 이미 잠겨 있어야 한다(락 순서). */
	void payPoint(long userId, long participationId, String challengeTitle, int amount);

	/** 반환량 중 장작 몫(원금 반환의 장작 몫 + 기간별 추가 보상)을 적립한다. 장작 계정은 참가자 행을 잠근 뒤 여기서 잠근다. */
	void payWood(long userId, long participationId, String challengeTitle, int amount);
}
