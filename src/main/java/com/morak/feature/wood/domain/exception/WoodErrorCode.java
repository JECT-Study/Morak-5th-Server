package com.morak.feature.wood.domain.exception;

import com.morak.common.exception.ErrorCode;
import org.springframework.http.HttpStatus;

public enum WoodErrorCode implements ErrorCode {
	INVALID_AMOUNT("WOOD_001", "장작 개수는 1 이상이어야 합니다.", HttpStatus.BAD_REQUEST),
	MISSING_REQUIRED_VALUE("WOOD_002", "장작 처리에 필요한 값이 없습니다.", HttpStatus.BAD_REQUEST),
	INVALID_CHALLENGE_TITLE("WOOD_003", "챌린지 이름은 1자 이상 50자 이하여야 합니다.", HttpStatus.BAD_REQUEST),
	IDEMPOTENCY_KEY_CONFLICT("WOOD_004", "같은 키로 다른 내용의 장작 거래가 이미 처리되었습니다.", HttpStatus.CONFLICT),
	INVALID_CURSOR("WOOD_005", "before는 1 이상이어야 합니다.", HttpStatus.BAD_REQUEST);

	private final String code;
	private final String message;
	private final HttpStatus status;

	WoodErrorCode(String code, String message, HttpStatus status) {
		this.code = code;
		this.message = message;
		this.status = status;
	}

	@Override public String code() { return code; }
	@Override public String message() { return message; }
	@Override public HttpStatus status() { return status; }
}
