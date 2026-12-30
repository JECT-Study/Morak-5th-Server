package com.morak.feature.shop.presentation.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * @param price 화면에서 본 가격
 * @param requestId 데려오기를 누를 때마다 앱이 새로 만든 번호. 결과를 못 받아 다시 보낼 때는 같은 번호
 */
public record PurchaseRequest(
		@NotBlank String itemCode,
		@NotNull Long price,
		@NotBlank @Size(max = 64) String requestId) {}
