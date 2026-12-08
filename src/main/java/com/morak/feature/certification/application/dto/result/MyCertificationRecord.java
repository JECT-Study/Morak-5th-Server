package com.morak.feature.certification.application.dto.result;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * 한 챌린지 안의 내 인증 기록(Figma "내 인증 기록"). TODO(D-58): 응답 필드는 프론트와 확정 전 제안값이다.
 *
 * @param certificationRate 내 인증률(정수 %, 소수 첫째 자리 half-up). 시작일~어제 중 판정 대기를 뺀 날 기준이고, 대상이 없으면 null
 * @param failCount 누적 실패 수(거절·미제출, 어제까지). 퇴장 판정과 같은 기준이다
 * @param expelThreshold 퇴장 기준 실패 수 {@code (N*15+99)/100}
 * @param days 시작일부터 오늘(끝난 챌린지는 마지막 의무일)까지 하루 1칸, 최신 날짜부터(내림차순)
 */
public record MyCertificationRecord(LocalDate startDate, LocalDate endDate, Integer certificationRate, int failCount, int expelThreshold,
		List<Day> days) {

	/**
	 * @param status PENDING / APPROVED / AUTO_APPROVED / REJECTED / FAILED(미제출), 인증 행이 없으면 NOT_SUBMITTED(오늘 아직
	 *     제출 전)
	 * @param certificationId 인증 행이 없으면 null
	 * @param imageUrl 열람용 서명 주소(300초). 사진이 없거나 서명에 실패하면 null
	 * @param submittedAt 제출하지 않았으면 null
	 */
	public record Day(LocalDate certDate, String status, Long certificationId, String imageUrl, Instant submittedAt) {}
}
