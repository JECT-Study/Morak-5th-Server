package com.morak.feature.ad.presentation.dto.response;

import com.morak.feature.ad.application.dto.result.AdRemaining;
import io.swagger.v3.oas.annotations.media.Schema;

public record AdRemainingResponse(
		@Schema(description = "오늘(KST) 더 받을 수 있는 횟수", example = "3")
		int remainingToday,
		@Schema(description = "하루 최대 횟수", example = "5")
		int dailyLimit) {

	public static AdRemainingResponse from(AdRemaining remaining) {
		return new AdRemainingResponse(remaining.remainingToday(), remaining.dailyLimit());
	}
}
