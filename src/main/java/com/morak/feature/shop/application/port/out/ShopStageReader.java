package com.morak.feature.shop.application.port.out;

/** 상점의 모락이 표정에 쓰는 개인 인증률 단계. */
public interface ShopStageReader {

	/** 인증 기록이 없으면 null. */
	Integer morakiStage(long userId);
}
