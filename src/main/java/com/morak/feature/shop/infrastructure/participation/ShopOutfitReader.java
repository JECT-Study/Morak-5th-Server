package com.morak.feature.shop.infrastructure.participation;

import com.morak.feature.participation.application.port.out.EquippedOutfitReader;
import com.morak.feature.shop.application.port.out.ShopStore;
import com.morak.feature.shop.application.service.ShopImages;
import com.morak.feature.shop.domain.entity.ShopSlot;
import org.springframework.stereotype.Component;

/** ShopService를 거치면 내 기록과 순환 참조가 생겨 저장소를 바로 읽는다. */
@Component
class ShopOutfitReader implements EquippedOutfitReader {

	private final ShopStore store;

	private final ShopImages images;

	ShopOutfitReader(ShopStore store, ShopImages images) {
		this.store = store;
		this.images = images;
	}

	@Override
	public String outfitImageUrlOf(long userId) {
		String code = store.findEquipped(userId).get(ShopSlot.OUTFIT);
		return code == null ? null : images.url(code);
	}
}
