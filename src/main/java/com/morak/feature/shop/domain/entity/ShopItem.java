package com.morak.feature.shop.domain.entity;

/** 상점 상품. onSale이 false면 안 산 사람에게 숨긴다. */
public record ShopItem(long id, String code, String name, ShopSlot slot, long price, boolean onSale) {}
