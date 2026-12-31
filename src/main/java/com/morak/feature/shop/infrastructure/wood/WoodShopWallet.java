package com.morak.feature.shop.infrastructure.wood;

import com.morak.feature.shop.application.port.out.ShopWallet;
import com.morak.feature.wood.application.service.WoodService;
import org.springframework.stereotype.Component;

@Component
class WoodShopWallet implements ShopWallet {

	private final WoodService woods;

	WoodShopWallet(WoodService woods) {
		this.woods = woods;
	}

	@Override
	public long balance(long userId) {
		return woods.getBalance(userId);
	}

	@Override
	public long lockBalance(long userId) {
		return woods.lockBalance(userId);
	}

	@Override
	public long spend(long userId, String requestId, long amount) {
		return woods.spend(userId, requestId, amount);
	}
}
