package com.morak.feature.shop.domain.exception;

import com.morak.common.exception.ErrorCode;
import org.springframework.http.HttpStatus;

public enum ShopErrorCode implements ErrorCode {
	ITEM_NOT_FOUND("SHOP_001", "상품을 찾을 수 없습니다.", HttpStatus.NOT_FOUND),
	ALREADY_OWNED("SHOP_002", "이미 가지고 있는 상품이에요.", HttpStatus.CONFLICT),
	NOT_ON_SALE("SHOP_003", "판매가 끝난 상품이에요.", HttpStatus.CONFLICT),
	PRICE_CHANGED("SHOP_004", "가격이 바뀌었어요. 다시 확인해 주세요.", HttpStatus.CONFLICT),
	NOT_ENOUGH_WOOD("SHOP_005", "장작이 모자라요.", HttpStatus.CONFLICT),
	REQUEST_ID_CONFLICT("SHOP_006", "같은 요청 번호가 다른 상품에 이미 쓰였습니다.", HttpStatus.CONFLICT),
	NOT_OWNED("SHOP_007", "가지고 있지 않은 상품입니다.", HttpStatus.CONFLICT),
	SLOT_MISMATCH("SHOP_008", "이 자리에 놓을 수 없는 상품입니다.", HttpStatus.BAD_REQUEST);

	private final String code;
	private final String message;
	private final HttpStatus status;

	ShopErrorCode(String code, String message, HttpStatus status) {
		this.code = code;
		this.message = message;
		this.status = status;
	}

	@Override public String code() { return code; }
	@Override public String message() { return message; }
	@Override public HttpStatus status() { return status; }
}
