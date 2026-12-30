package com.morak.feature.shop.infrastructure.participation;

import com.morak.feature.participation.application.port.out.EquippedOutfitReader;
import com.morak.feature.shop.application.port.out.ShopStore;
import com.morak.feature.shop.domain.entity.ShopSlot;
import org.springframework.stereotype.Component;

/** ShopService를 거치면 내 기록과 순환 참조가 생겨 저장소를 바로 읽는다. */
@Component
class ShopOutfitReader implements EquippedOutfitReader {

	private final ShopStore store;

	ShopOutfitReader(ShopStore store) {
		this.store = store;
	}

	@Override
	public String outfitOf(long userId) {
		return store.findEquipped(userId).get(ShopSlot.OUTFIT);
	}
}
