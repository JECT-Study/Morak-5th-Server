package com.morak.feature.certification.application.dto.result;

import java.time.Instant;
import java.time.LocalDate;

/**
 * 참가자용 인증 상세(Figma 검수 중·성공·거절·미제출). TODO(D-57): 응답 필드는 프론트와 확정 전 제안값이다.
 *
 * @param status PENDING / APPROVED / AUTO_APPROVED / REJECTED / FAILED(미제출)
 * @param submittedAt 미제출(FAILED)이면 null
 * @param imageUrl 열람용 서명 주소(300초). 사진이 없거나 서명에 실패하면 null
 * @param mine 조회자 본인의 인증인지
 * @param judgedAt 판정·자동 승인 시각. 판정 전이면 null
 * @param judge 판정한 사람. 판정 전·자동 승인·미제출이면 null
 * @param rejectReason 거절 사유. 거절된 본인 인증에만 있다
 * @param content 인증 글. 없으면 null
 */
public record CertificationDetail(long certificationId, long userId, String nickname, String profileImageUrl,
		String role, LocalDate certDate, String status, Instant submittedAt, String imageUrl, boolean mine,
		Instant judgedAt, Judge judge, String rejectReason, String content) {

	/**
	 * 운영진이 판정했으면 role만 ADMIN이고 userId·nickname은 null이다(Figma에 운영진 닉네임 없음).
	 *
	 * @param role HOST / DEPUTY / ADMIN. 방장·부방장은 지금 역할이라 승계 뒤에는 판정 당시와 다를 수 있다
	 */
	public record Judge(Long userId, String nickname, String role) {}
}
