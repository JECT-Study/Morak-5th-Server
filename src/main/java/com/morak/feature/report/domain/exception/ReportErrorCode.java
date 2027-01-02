package com.morak.feature.report.domain.exception;

import com.morak.common.exception.ErrorCode;
import org.springframework.http.HttpStatus;

public enum ReportErrorCode implements ErrorCode {
	/** 없는 대상과 볼 수 없는 대상을 구분해 알리지 않는다. */
	TARGET_NOT_FOUND(HttpStatus.NOT_FOUND, "신고 대상을 확인할 수 없어요. 화면을 새로 확인해주세요."),
	SELF_REPORT(HttpStatus.BAD_REQUEST, "본인은 신고할 수 없어요."),
	DETAIL_TOO_LONG(HttpStatus.BAD_REQUEST, "추가 설명은 300자 이하로 입력해 주세요."),
	NOT_FOUND(HttpStatus.NOT_FOUND, "신고를 찾을 수 없습니다.");

	private final HttpStatus status;
	private final String message;

	ReportErrorCode(HttpStatus status, String message) {
		this.status = status;
		this.message = message;
	}

	@Override
	public String code() { return "REPORT_" + name(); }

	@Override
	public String message() { return message; }

	@Override
	public HttpStatus status() { return status; }
}
