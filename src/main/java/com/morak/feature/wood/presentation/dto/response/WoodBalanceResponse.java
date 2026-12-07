package com.morak.feature.wood.presentation.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;

public record WoodBalanceResponse(
		@Schema(description = "현재 장작 잔액. 적립받은 적이 없으면 0", example = "1750")
		long balance) {
}
