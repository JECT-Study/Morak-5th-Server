package com.morak.feature.chat.presentation.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;

public record ChatReadRequest(
		@Schema(description = "여기까지 읽었다는 메시지 ID. 없으면 지금 마지막 메시지까지 읽은 것으로 본다", example = "101", nullable = true)
		Long lastReadMessageId) {}
