package com.morak.feature.home.application.dto;

import java.time.OffsetDateTime;

/**
 * 홈 알림 칸에 보여 줄 하나. 문구와 아이콘은 화면이 type으로 정하고, 서버는 이동할 대상과 문구에 넣을 값만 준다. 종류에 없는 값은 null이다.
 *
 * <p>TODO(D-69): 종류·필드 이름과 우선순위는 PM 확인 전 제안값이다.
 *
 * @param notificationId 소식(퇴장·반려·참여 실패·종료)일 때만 있다. 화면이 눌렀을 때 읽음 처리해야 다음부터 안 보인다
 * @param count 남은 오늘 인증 수(DEADLINE_SOON, TODO_TODAY) 또는 승인 대기 신청 수(PENDING_APPLICATIONS)
 * @param pointAmount NOT_JOINED에서 돌려받은 포인트. 포인트를 걸지 않았으면 null
 * @param daysLeft STARTS_SOON의 시작까지 남은 날
 * @param deadline DEADLINE_SOON의 오늘 인증 마감 시각(KST)
 */
public record HomeBanner(Type type, Long challengeId, String challengeTitle, Long certificationId, Long notificationId,
		Integer count, Integer pointAmount, Integer daysLeft, OffsetDateTime deadline) {

	/** 선언 순서가 우선순위다(Figma 홈 알림 칸 1~11번). */
	public enum Type {
		DEADLINE_SOON,
		EXPELLED,
		CERTIFICATION_REJECTED,
		LAST_CHANCE,
		NOT_JOINED,
		CHALLENGE_ENDED,
		PENDING_APPLICATIONS,
		TODO_TODAY,
		STARTS_SOON,
		ALL_DONE,
		BROWSE
	}
}
