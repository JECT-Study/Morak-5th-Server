package com.morak.feature.challenge.application.dto.result;

import com.morak.feature.challenge.domain.enums.ChallengeCategory;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * 내 챌린지 목록 한 행. 홈 카드 한 장을 이 값만으로 그릴 수 있게 한다.
 *
 * <p>TODO(D-23): 필드명은 프론트와 확정 전 제안값이다. 팀 달성률은 시작 전·첫날처럼 어제까지의 의무가 없으면 null, 오늘 팀원 인증 현황은
 * 오늘 인증 의무가 없는 날(시작 전·종료 후)이면 null이다(D-44).
 *
 * @param visibility PUBLIC 또는 PRIVATE
 * @param description 한 줄 소개
 * @param progressDay 진행 일차(1부터). 진행 중·정산 대기일 때만 값이 있다
 * @param startHeld 시작 보류(START_HELD) 안내. 그 외 상태면 null
 * @param todayTeamCertifications 오늘 인증한 팀원 현황
 * @param replyDeadline 승인 대기 카드의 "○월 ○일까지 알려드려요" 날짜(KST, 그 날 23:59까지). 내 신청이 대기 중이 아니면 null
 */
public record MyChallengeItem(long participationId, long challengeId, String title, String description,
		ChallengeCategory category, String visibility, String coverImageUrl, LocalDate startDate, LocalDate endDate,
		int pointAmount, String myRole, String myStatus, String challengeStatus, int currentCount, int capacity,
		Integer progressDay, StartHeld startHeld, BigDecimal teamAchievementRate,
		TodayTeamCertifications todayTeamCertifications, String myTodayStatus, Integer pendingJudgeCount,
		LocalDate replyDeadline) {

	/**
	 * 시작 보류 안내(위키 §4.2).
	 *
	 * @param minCount 시작에 필요한 최소 인원(공개 3, 비공개 2, 방장 포함)
	 * @param recruitDeadline 추가 모집 마감 = 예정 시작일 + 2일 23:59:59 KST. 방장이 기간 재설정·폐기를 고를 수 있는 기한이기도 하다
	 */
	public record StartHeld(int currentCount, int minCount, OffsetDateTime recruitDeadline) {}

	/**
	 * 오늘 인증한 팀원 현황. 빈 칸 수는 targetCount − photos 개수다.
	 *
	 * @param certifiedCount 오늘 인증을 제출한 팀원 수
	 * @param targetCount 오늘 인증해야 하는 팀원 수
	 * @param photos 오늘 승인된 인증 사진. 제출 시각 순
	 * @param members 오늘 인증해야 하는 팀원 전원(방장 먼저, 합류 순). 홈 카드 "인증 전·검수 중·인증 시각" 표시용
	 */
	public record TodayTeamCertifications(int certifiedCount, int targetCount, List<Photo> photos,
			List<Member> members) {}

	/**
	 * 팀원 한 명의 오늘 인증 상태. TODO(D-64): 값과 순서는 프론트와 확정 전 제안값이다.
	 *
	 * @param status NOT_SUBMITTED(인증 전) / PENDING(검수 중) / APPROVED(자동 승인 포함) / REJECTED
	 * @param thumbnailUrl APPROVED일 때만 있다. 판정 전 사진은 피드처럼 보여 주지 않는다
	 * @param submittedAt 제출 전이면 null. KST(+09:00)
	 */
	public record Member(long userId, String nickname, String profileImageUrl, String status, String thumbnailUrl,
			OffsetDateTime submittedAt) {}

	/** 인증 사진 한 장. submittedAt은 KST(+09:00)로 내려준다. */
	public record Photo(long userId, String thumbnailUrl, OffsetDateTime submittedAt) {}
}
