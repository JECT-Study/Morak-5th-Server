package com.morak.feature.shop.application.dto;

import com.morak.feature.shop.domain.entity.ShopSlot;
import java.util.List;
import java.util.Map;

/** 구매 뒤의 상태. 화면은 계산하지 않고 이 값으로 바꾼다. */
public record PurchaseResult(long woodBalance, List<String> ownedItemCodes, Map<ShopSlot, String> equipped) {}
