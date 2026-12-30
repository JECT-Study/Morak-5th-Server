package com.morak.feature.participation.domain.policy;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/**
 * 포인트 챌린지에서 참가자 한 명의 정산(위키 §4.5). 모든 계산은 정수이고 반올림은 소수 첫째 자리 half-up이다. 성공률은 표시용 비율이
 * 아니라 원래 횟수로 비교한다.
 *
 * <p>정상 종료({@link #byTeamRate}): 팀 달성률 = 팀 성공 수 ÷ 팀 대상 수(참가자별 합).
 * <ul>
 *   <li>95% 이상: 기간별 총 반환율(7~29일 120%, 30~59일 150%, 60~89일 200%, 90일 이상 300%, 원래 포인트 포함)
 *   <li>90% 이상 95% 미만: 원래 포인트 전액
 *   <li>90% 미만: 원래 포인트 × 성공 ÷ 대상, half-up {@code (2*P*s + r) / (2*r)}
 * </ul>
 *
 * <p>조기 종료({@link #byPersonalRate}): 남은 사람 각자의 개인 성공률(본인 성공 ÷ 본인 대상, 종료 전날까지). 90% 이상이면 전액, 90%
 * 미만이면 위와 같은 비례 반환이고 상한 100%, 추가 보상은 없다. 팀 달성률과 다른 챌린지는 쓰지 않는다.
 *
 * <p>퇴장자({@link #expelled})는 팀 결과와 무관하게 0이다.
 *
 * <p>반환량 중 원래 포인트까지(원금 반환)는 85%를 포인트(half-up), 나머지를 장작으로 주고, 원래 포인트를 넘는 기간별 추가 보상은
 * 전부 장작으로 준다. 차감 = 원래 포인트 − 원금 반환이며 저장하지 않는다.
 *
 * @param pointAmount 걸어 둔 참여 포인트
 * @param principalReturn 원래 포인트 중 돌려주는 양
 * @param bonus 원래 포인트를 넘는 기간별 추가 보상. 장작으로만 준다
 */
public record PointSettlement(int pointAmount, int principalReturn, int bonus) {

	/** 원금 반환 중 장작으로 주는 비율(%). 베타 운영 결과로 조정할 수 있어 이 상수 한 곳에서 관리한다(위키 §4.5). */
	public static final int WOOD_PERCENT = 15;
	/** 성공률이 이 비율(%) 이상이면 원래 포인트를 전액 돌려준다. */
	static final int FULL_RETURN_PERCENT = 90;
	/** 팀 달성률이 이 비율(%) 이상이면 기간별 추가 보상을 준다(D-66). */
	static final int BONUS_PERCENT = 95;
	/** 챌린지 최소 기간(위키 §4.2). 기간별 반환율은 이 일수부터 정해져 있다. */
	static final int MIN_PERIOD_DAYS = 7;

	/**
	 * 정상 종료한 챌린지의 완주자 정산. 팀 달성률로 정한다.
	 *
	 * @param periodDays 챌린지 기간(시작일·종료일 포함). {@link #periodDays}로 구한다
	 * @throws IllegalArgumentException 팀 대상 수가 0이거나(팀 달성률을 구할 수 없음) 성공 수가 대상 수를 넘거나, 팀 95% 이상인데 기간이
	 *     최소 기간보다 짧을 때. 위키에 없는 경우라 정하지 않고 거절한다
	 */
	public static PointSettlement byTeamRate(int pointAmount, long teamSuccessCount, long teamTargetCount,
			long periodDays) {
		requirePositive(pointAmount);
		requireRate("팀", teamSuccessCount, teamTargetCount);
		if (teamSuccessCount * 100 >= teamTargetCount * BONUS_PERCENT) {
			int total = (int) ((pointAmount * (long) totalReturnPercent(periodDays) + 50) / 100);
			return new PointSettlement(pointAmount, pointAmount, total - pointAmount);
		}
		return new PointSettlement(pointAmount, principalReturn(pointAmount, teamSuccessCount, teamTargetCount), 0);
	}

	/**
	 * 조기 종료한 챌린지에서 남은 사람의 정산. 본인의 개인 성공률로 정하고 상한 100%, 추가 보상은 없다.
	 *
	 * @throws IllegalArgumentException 본인 대상 수가 0이거나(개인 성공률을 구할 수 없음) 성공 수가 대상 수를 넘을 때. 위키에 없는
	 *     경우라 정하지 않고 거절한다
	 */
	public static PointSettlement byPersonalRate(int pointAmount, long successCount, long targetCount) {
		requirePositive(pointAmount);
		requireRate("개인", successCount, targetCount);
		return new PointSettlement(pointAmount, principalReturn(pointAmount, successCount, targetCount), 0);
	}

	/** 퇴장자의 정산. 팀 결과와 무관하게 0을 돌려주고 전액 차감한다. */
	public static PointSettlement expelled(int pointAmount) {
		requirePositive(pointAmount);
		return new PointSettlement(pointAmount, 0, 0);
	}

	/** 챌린지 기간 일수. 시작일과 종료일을 모두 센다. */
	public static long periodDays(LocalDate startDate, LocalDate endDate) {
		return ChronoUnit.DAYS.between(startDate, endDate) + 1;
	}

	/** 팀 95% 이상일 때 기간별 총 반환율(%, 원래 포인트 포함). */
	static int totalReturnPercent(long periodDays) {
		if (periodDays >= 90) {
			return 300;
		}
		if (periodDays >= 60) {
			return 200;
		}
		if (periodDays >= 30) {
			return 150;
		}
		if (periodDays >= MIN_PERIOD_DAYS) {
			return 120;
		}
		throw new IllegalArgumentException("기간별 반환율이 없는 기간입니다: periodDays=" + periodDays);
	}

	/** 90% 이상이면 전액, 아니면 {@code (2*P*s + r) / (2*r)}. 추가 보상은 따로 더한다. */
	private static int principalReturn(int pointAmount, long successCount, long targetCount) {
		if (successCount * 100 >= targetCount * FULL_RETURN_PERCENT) {
			return pointAmount;
		}
		long numerator = 2L * pointAmount * successCount + targetCount;
		return (int) (numerator / (2 * targetCount));
	}

	/** 포인트로 돌려주는 양: 원금 반환의 85%, half-up. */
	public int point() {
		return (principalReturn * (100 - WOOD_PERCENT) + 50) / 100;
	}

	/** 장작으로 주는 양: 원금 반환에서 포인트 몫을 뺀 나머지 + 기간별 추가 보상. */
	public int wood() {
		return principalReturn - point() + bonus;
	}

	/** 총 반환량(포인트 + 장작). */
	public int totalReturn() {
		return principalReturn + bonus;
	}

	/** 차감 = 원래 포인트 − 원금 반환. */
	public int deducted() {
		return pointAmount - principalReturn;
	}

	private static void requirePositive(int pointAmount) {
		if (pointAmount <= 0) {
			throw new IllegalArgumentException("참여 포인트가 없는 참가자는 정산하지 않습니다: pointAmount=" + pointAmount);
		}
	}

	private static void requireRate(String scope, long successCount, long targetCount) {
		if (targetCount <= 0 || successCount < 0 || successCount > targetCount) {
			throw new IllegalArgumentException(scope + " 성공률을 구할 수 없습니다: success=" + successCount + ", target="
					+ targetCount);
		}
	}
}
