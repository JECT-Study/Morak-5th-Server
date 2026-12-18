package com.morak.feature.certification.application.dto.result;

import java.time.Instant;
import java.time.LocalDate;

/**
 * 판정이 끝난 인증 한 건(인증관리 "처리완료" 탭). TODO(D-63): 경로·필드·포함 범위는 제안값이다.
 *
 * @param role 제출자의 HOST / DEPUTY / MEMBER
 * @param status APPROVED / REJECTED(내가 판정) 또는 AUTO_APPROVED(내 담당이었는데 마감까지 판정하지 않아 자동 승인)
 * @param judgedAt 판정·자동 승인 시각
 * @param rejectReason 거절 사유. 거절이 아니면 null
 * @param imageUrl 열람용 서명 주소(300초). 서명에 실패하면 null
 * @param content 인증 글. 없으면 null
 */
public record ProcessedJudgment(long certificationId, long userId, String nickname, String profileImageUrl, String role,
		LocalDate certDate, Instant submittedAt, String status, Instant judgedAt, String rejectReason, String imageUrl,
		String content) {}
