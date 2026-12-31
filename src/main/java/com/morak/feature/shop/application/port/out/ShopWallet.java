package com.morak.feature.shop.application.port.out;

/** 상점이 쓰는 장작 기능. */
public interface ShopWallet {

	long balance(long userId);

	/** 장작 계정을 트랜잭션이 끝날 때까지 잠그고 잔액을 돌려준다. 같은 사람의 구매를 줄 세운다. */
	long lockBalance(long userId);

	/** 잠근 뒤에 호출한다. 쓰고 남은 잔액을 돌려준다. */
	long spend(long userId, String requestId, long amount);
}
