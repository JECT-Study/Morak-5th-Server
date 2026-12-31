package com.morak.feature.report.domain.vo;

/** 신고 대상 종류. 대상 ID는 차례로 certificationId, 채팅 messageId, userId다. */
public enum ReportTargetType {
	CERTIFICATION,
	CHAT_MESSAGE,
	PROFILE
}
