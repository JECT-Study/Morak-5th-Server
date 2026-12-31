package com.morak.feature.shop.application.port.out;

import com.morak.feature.shop.domain.entity.ShopItem;
import com.morak.feature.shop.domain.entity.ShopSlot;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

public interface ShopStore {

	/** 판매가 끝난 것까지 모든 상품. 진열 순서대로. */
	List<ShopItem> findItems();

	Optional<ShopItem> findItem(String code);

	Set<Long> findOwnedItemIds(long userId);

	/** 이 요청 번호로 산 상품 ID. */
	Optional<Long> findPurchasedItemId(long userId, String requestId);

	void addOwnership(long userId, ShopItem item, String requestId, LocalDateTime nowUtc);

	/** 자리 → 꾸미고 있는 상품 code. */
	Map<ShopSlot, String> findEquipped(long userId);

	void equip(long userId, ShopItem item, LocalDateTime nowUtc);

	void unequip(long userId, ShopSlot slot);
}
