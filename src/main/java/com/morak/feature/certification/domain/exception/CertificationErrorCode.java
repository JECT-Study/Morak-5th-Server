package com.morak.feature.certification.domain.exception;

import com.morak.common.exception.ErrorCode;
import org.springframework.http.HttpStatus;

public enum CertificationErrorCode implements ErrorCode {
	REVIEW_NOT_FOUND(HttpStatus.NOT_FOUND, "검수할 인증을 찾을 수 없습니다."),
	ALREADY_JUDGED(HttpStatus.CONFLICT, "이미 처리된 인증입니다. 최신 결과를 확인해 주세요."),
	REJECT_REASON_REQUIRED(HttpStatus.BAD_REQUEST, "거절 사유를 입력해 주세요."),
	REJECT_REASON_TOO_LONG(HttpStatus.BAD_REQUEST, "거절 사유는 200자 이하로 입력해 주세요."),
	CHALLENGE_NOT_IN_PROGRESS(HttpStatus.CONFLICT, "진행 중인 챌린지에서만 인증할 수 있습니다."),
	NOT_ACTIVE_PARTICIPANT(HttpStatus.FORBIDDEN, "참여 중인 챌린지에서만 인증할 수 있습니다."),
	ALREADY_SUBMITTED(HttpStatus.CONFLICT, "오늘은 이미 인증했습니다."),
	DATE_MISMATCH(HttpStatus.CONFLICT, "인증 마감 시간이 지났습니다. 오늘 날짜로 다시 인증해 주세요."),
	CONTENT_TOO_LONG(HttpStatus.BAD_REQUEST, "인증 글은 500자 이하로 입력해 주세요."),
	INVALID_IMAGE(HttpStatus.BAD_REQUEST, "JPEG, PNG, WebP 사진을 선택해 주세요."),
	IMAGE_TOO_LARGE(HttpStatus.valueOf(413), "인증 사진은 5MB 이하로 줄여 주세요."),
	IMAGE_STORAGE_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "사진을 처리할 수 없습니다. 다시 시도해 주세요."),
	FEED_NOT_MEMBER(HttpStatus.FORBIDDEN, "참여한 챌린지의 인증만 볼 수 있습니다."),
	NOT_FOUND(HttpStatus.NOT_FOUND, "인증을 찾을 수 없습니다."),
	LIKE_NOT_MEMBER(HttpStatus.FORBIDDEN, "참여한 챌린지의 인증에만 좋아요를 누를 수 있습니다."),
	LIKE_TARGET_NOT_FOUND(HttpStatus.NOT_FOUND, "좋아요를 누를 수 있는 인증을 찾을 수 없습니다."),
	JUDGMENT_NOT_FOUND(HttpStatus.NOT_FOUND, "판정할 인증을 찾을 수 없습니다."),
	NOT_JUDGE(HttpStatus.FORBIDDEN, "이 인증을 판정할 권한이 없습니다."),
	JUDGE_DUE_PASSED(HttpStatus.CONFLICT, "판정 마감 시간이 지났습니다.");

	private final HttpStatus status;
	private final String message;

	CertificationErrorCode(HttpStatus status, String message) {
		this.status = status;
		this.message = message;
	}

	@Override
	public String code() { return "CERTIFICATION_" + name(); }

	@Override
	public String message() { return message; }

	@Override
	public HttpStatus status() { return status; }
}
