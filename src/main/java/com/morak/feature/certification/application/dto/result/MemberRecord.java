package com.morak.feature.certification.application.dto.result;

import java.time.LocalDate;
import java.util.List;

/**
 * 팀원 기록 패널(채팅에서 팀원을 눌렀을 때 뜨는 바텀시트). 그 챌린지 안에서의 기록이다.
 *
 * @param certificationRate 개인 인증률(정수 %, 소수 첫째 자리 half-up). 판정이 끝난 의무일이 아직 없으면 null
 * @param approvedCount 인증 완료 수("11 / 12"의 11)
 * @param totalCount 판정이 끝난 의무 일수("11 / 12"의 12). 시작일~어제 중 판정 대기를 뺀 날수
 * @param currentStreak 연속 인증 일수. 오늘 인증이 아직 없어도 끊기지 않는다
 * @param weeklyCount 이번 주(월~일, KST) 인증 완료 수
 * @param recent 최근 인증 사진 최대 5장, 인증 날짜 내림차순
 */
public record MemberRecord(
		long userId,
		String nickname,
		String profileImageUrl,
		String role,
		Integer certificationRate,
		int approvedCount,
		int totalCount,
		int currentStreak,
		int weeklyCount,
		List<Recent> recent) {

	/** @param imageUrl 열람용 서명 주소. 서명에 실패하면 null */
	public record Recent(long certificationId, LocalDate certDate, String imageUrl) {}
}
