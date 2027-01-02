package com.morak.feature.report.application.dto.result;

import com.morak.feature.report.application.port.out.ReportStore.Summary;
import com.morak.feature.report.domain.vo.ReportReason;
import com.morak.feature.report.domain.vo.ReportTargetType;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** 운영진 신고 화면 응답. TODO(D-72): 필드는 프론트와 확정 전 제안값이다. */
public final class ReportView {

	private ReportView() {}

	/** @param totalCount 조건(targetType)에 맞는 전체 건수 */
	public record Page(List<Summary> items, int totalCount) {

		public static final int LIMIT = 100;
	}

	/**
	 * 신고 상세. 대상 정보(닉네임·내용·사진·챌린지명)는 신고 시점의 것이다.
	 *
	 * @param targetId targetType에 따라 certificationId / 채팅 messageId / userId
	 * @param content 메시지 원문 / 인증 글 / 한 줄 소개
	 * @param imageUrl 인증 사진(300초 서명 주소) 또는 프로필 사진. 없거나 서명에 실패하면 null
	 * @param certificationId 신고한 인증 또는 채팅 답글의 원본 인증
	 */
	public record Detail(long reportId, ReportTargetType targetType, long targetId, ReportReason reason,
			String detail, long reporterUserId, String reporterNickname, long targetUserId, String targetNickname,
			Long challengeId, String challengeTitle, String content, String imageUrl, Instant targetAt,
			LocalDate certDate, Long certificationId, Instant createdAt) {}
}
