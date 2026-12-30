package com.morak.feature.shop.presentation.dto;

import com.morak.feature.shop.domain.entity.ShopSlot;
import jakarta.validation.constraints.NotNull;

/** @param itemCode null이면 그 자리를 비운다 */
public record EquipRequest(@NotNull ShopSlot slot, String itemCode) {}
