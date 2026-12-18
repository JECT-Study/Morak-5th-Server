package com.morak.feature.challenge.application.port.out;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/** 내 챌린지 목록에 필요한 인증 집계를 certification 도메인에서 읽는 포트. */
public interface ChallengeCertificationReader {

	/**
	 * participationId -> 인증 집계. 집계할 수 없는 참가는 결과에 없고, 응답에서는 해당 필드를 null로 내려준다.
	 *
	 * <p>홈 카드 여러 장을 한 번에 그리므로 구현은 참가 수만큼 따로 조회하지 말고 묶어서 조회한다.
	 *
	 * @param today 집계 기준일(KST)
	 */
	Map<Long, CertificationStats> findStats(Collection<Long> participationIds, LocalDate today);

	/**
	 * 참가 한 건의 인증 집계.
	 *
	 * <p>TODO(D-23): 필드 구성은 프론트와 확정 전 제안값이다. 팀 달성률은 위키 §4.5 FRD 식 (대상 − 실패) ÷ 대상이고, 대상은 어제(KST)까지의
	 * 인증 의무 횟수로 센다.
	 *
	 * @param teamAchievementRate 팀 달성률(0~100, 소수 첫째 자리). 집계 대상이 없으면 null
	 * @param todayTeam 오늘 팀원 인증 현황
	 * @param myTodayStatus 오늘 내 인증 상태(certification.status). 제출 전이면 null
	 * @param pendingJudgeCount 내가 판정해야 하는 미처리 인증 수(홈 '판정하기'). 판정 권한이 없으면 0
	 */
	record CertificationStats(BigDecimal teamAchievementRate, TodayTeam todayTeam, String myTodayStatus,
			Integer pendingJudgeCount) {}

	/**
	 * 오늘 팀원 인증 현황(홈 카드 "오늘 인증한 팀원").
	 *
	 * <p>TODO(D-23): photos에는 승인(APPROVED, AUTO_APPROVED)된 인증만 넣는다(위키 §4.4 "피드에는 승인된 사진만"). 판정 전 사진 노출은 PM 확인 전이다.
	 *
	 * @param certifiedCount 오늘 인증을 제출한 팀원 수
	 * @param targetCount 오늘 인증 의무가 있는 팀원 수
	 * @param photos 오늘 승인된 인증의 대표 사진. 제출 시각 순
	 * @param members 오늘 인증 의무가 있는 팀원 전원과 오늘 상태(방장 먼저, 합류 순)
	 */
	record TodayTeam(int certifiedCount, int targetCount, List<TodayPhoto> photos, List<TodayMember> members) {}

	/** @param status NOT_SUBMITTED / PENDING / APPROVED / REJECTED. thumbnailUrl은 APPROVED일 때만 있다 */
	record TodayMember(long userId, String nickname, String profileImageUrl, String status, String thumbnailUrl,
			Instant submittedAt) {}

	/** 오늘 인증 사진 한 장. thumbnailUrl은 바로 내려줄 수 있는 서명된 주소다. */
	record TodayPhoto(long userId, String thumbnailUrl, Instant submittedAt) {}
}
