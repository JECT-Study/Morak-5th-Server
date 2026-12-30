package com.morak.feature.wood.domain.entity;

public enum WoodTransactionType {
	/** 챌린지 정산 적립. 원금 반환의 장작 몫과 기간별 추가 보상을 합친 한 건이다(위키 §4.5). */
	SETTLE,
	/** 상점 구매(위키 §4.11). 개수는 음수다. */
	PURCHASE
}
