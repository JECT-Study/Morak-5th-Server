package com.morak.feature.certification.application.dto.result;

import java.time.LocalDate;

/**
 * 팀원 현황 목록의 한 줄. 수치의 기준은 팀원 기록 패널({@link MemberRecord})과 같다.
 *
 * @param role HOST / DEPUTY / MEMBER
 * @param certificationRate 개인 인증률(정수 %, 소수 첫째 자리 half-up). 판정이 끝난 의무일이 아직 없으면 null
 * @param approvedCount 인증 완료 수
 * @param totalCount 판정이 끝난 의무 일수
 * @param currentStreak 연속 인증 일수
 * @param lastCertifiedDate 마지막으로 승인(자동 승인 포함)된 인증 날짜(KST). 없으면 null
 */
public record MemberRecordSummary(
		long userId,
		String nickname,
		String profileImageUrl,
		String role,
		Integer certificationRate,
		int approvedCount,
		int totalCount,
		int currentStreak,
		LocalDate lastCertifiedDate) {}
