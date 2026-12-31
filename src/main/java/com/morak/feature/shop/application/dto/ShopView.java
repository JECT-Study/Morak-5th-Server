package com.morak.feature.shop.application.dto;

import com.morak.feature.shop.domain.entity.ShopSlot;
import java.util.List;
import java.util.Map;

/**
 * @param morakiStage 모락이 단계(1~5). 인증 기록이 없으면 null
 * @param items 판매 중인 상품과, 판매가 끝났지만 내가 가진 상품. 진열 순서
 * @param equipped 자리 → 꾸미고 있는 상품 code. 비어 있는 자리는 없다
 */
public record ShopView(long woodBalance, Integer morakiStage, List<Item> items, Map<ShopSlot, String> equipped) {

	public record Item(String code, String name, ShopSlot slot, long price, boolean owned, boolean onSale,
			String imageUrl) {}
}
