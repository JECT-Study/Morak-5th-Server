package com.morak.feature.participation.domain.policy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

/** 위키 §7 "정산 (정상 종료)"·"조기 종료 (개인 성공률)" 케이스와 반올림·기간 경계. */
class PointSettlementTest {

	@Test
	void team100PercentFor14DaysReturns120PercentWithTheExtraAllAsWood() {
		// 5명 × 14일, 70/70, 5,000P → 6,000 = 4,250P + 1,750장작(원금 5,000 → 4,250P + 750장작, 추가 1,000 → 1,000장작)
		assertSettlement(PointSettlement.byTeamRate(5_000, 70, 70, 14), 6_000, 4_250, 1_750, 0);
	}

	@Test
	void team90PercentReturnsThePrincipalInFull() {
		// 63/70 = 90% → 5,000 = 4,250P + 750장작
		assertSettlement(PointSettlement.byTeamRate(5_000, 63, 70, 14), 5_000, 4_250, 750, 0);
	}

	@Test
	void prdExampleWith3500PointsAt90Percent() {
		// 63/70, 3,500P → 3,500 = 2,975P + 525장작
		assertSettlement(PointSettlement.byTeamRate(3_500, 63, 70, 14), 3_500, 2_975, 525, 0);
	}

	@Test
	void team100PercentFor35DaysReturns150Percent() {
		// 3명 × 35일, 105/105, 3,500P → 5,250 = 2,975P + 2,275장작
		assertSettlement(PointSettlement.byTeamRate(3_500, 105, 105, 35), 5_250, 2_975, 2_275, 0);
	}

	@Test
	void belowNinetyPercentReturnsProportionallyAndDeductsTheRest() {
		// 90/105 = 85.71% → 3,500 × 90/105 = 3,000 = 2,550P + 450장작, 500P 차감
		assertSettlement(PointSettlement.byTeamRate(3_500, 90, 105, 35), 3_000, 2_550, 450, 500);
	}

	@Test
	void expelledMemberGetsNothingWhileTheRestGetTheTeamResult() {
		// 5명 × 14일, A가 4일차에 퇴장: 대상 59, 성공 56(94.92%) → 남은 4명 5,000(4,250P + 750장작), A 0P, 추가 보상 없음
		assertSettlement(PointSettlement.byTeamRate(5_000, 56, 59, 14), 5_000, 4_250, 750, 0);
		assertSettlement(PointSettlement.expelled(5_000), 0, 0, 0, 5_000);
	}

	@Test
	void pointShareOfTheSplitIsRoundedHalfUp() {
		// 85%(17/20) → 반환 4,250 → 4,250 × 85% = 3,612.5 → 3,613P + 637장작
		assertSettlement(PointSettlement.byTeamRate(5_000, 17, 20, 14), 4_250, 3_613, 637, 750);
	}

	@Test
	void proportionalReturnIsRoundedHalfUpAtTheFirstDecimal() {
		assertEquals(1_025, PointSettlement.byTeamRate(2_049, 1, 2, 14).totalReturn()); // 1,024.5 → 1,025
		assertEquals(1_025, PointSettlement.byTeamRate(5_123, 1, 5, 14).totalReturn()); // 1,024.6 → 1,025
		assertEquals(1_024, PointSettlement.byTeamRate(5_122, 1, 5, 14).totalReturn()); // 1,024.4 → 1,024
	}

	@Test
	void ratesAreComparedWithRawCountsNotARoundedDisplayRate() {
		// 899/1000 = 89.9%는 표시 비율로 90%지만 전액이 아니다.
		assertEquals(4_495, PointSettlement.byTeamRate(5_000, 899, 1_000, 14).principalReturn());
		assertEquals(5_000, PointSettlement.byTeamRate(5_000, 900, 1_000, 14).principalReturn());
		assertEquals(5_000, PointSettlement.byTeamRate(5_000, 949, 1_000, 14).totalReturn()); // 95% 미만은 추가 보상 없음
		assertEquals(6_000, PointSettlement.byTeamRate(5_000, 950, 1_000, 14).totalReturn()); // 정확히 95%부터 추가 보상
	}

	@Test
	void periodBoundariesChooseTheTotalReturnRate() {
		assertEquals(6_000, PointSettlement.byTeamRate(5_000, 7, 7, 7).totalReturn());
		assertEquals(6_000, PointSettlement.byTeamRate(5_000, 29, 29, 29).totalReturn());
		assertEquals(7_500, PointSettlement.byTeamRate(5_000, 30, 30, 30).totalReturn());
		assertEquals(7_500, PointSettlement.byTeamRate(5_000, 59, 59, 59).totalReturn());
		assertEquals(10_000, PointSettlement.byTeamRate(5_000, 60, 60, 60).totalReturn());
		assertEquals(10_000, PointSettlement.byTeamRate(5_000, 89, 89, 89).totalReturn());
		assertEquals(15_000, PointSettlement.byTeamRate(5_000, 90, 90, 90).totalReturn());
		assertEquals(15_000, PointSettlement.byTeamRate(5_000, 365, 365, 365).totalReturn());
	}

	@Test
	void bonusAboveThePrincipalIsAllWood() {
		PointSettlement result = PointSettlement.byTeamRate(5_000, 90, 90, 90);

		assertEquals(4_250, result.point());
		assertEquals(750 + 10_000, result.wood());
		assertEquals(0, result.deducted());
	}

	@Test
	void periodCountsBothTheStartAndTheEndDate() {
		assertEquals(7, PointSettlement.periodDays(LocalDate.of(2026, 11, 20), LocalDate.of(2026, 11, 26)));
		assertEquals(30, PointSettlement.periodDays(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30)));
	}

	@Test
	void earlyEndUsesThePersonalRateWithNoBonus() {
		// 조기 종료, 각 의무 10회, 5,000P
		assertSettlement(PointSettlement.byPersonalRate(5_000, 10, 10), 5_000, 4_250, 750, 0); // 100%도 상한 100%
		assertSettlement(PointSettlement.byPersonalRate(5_000, 9, 10), 5_000, 4_250, 750, 0); // 90% → 전액
		assertSettlement(PointSettlement.byPersonalRate(5_000, 8, 10), 4_000, 3_400, 600, 1_000); // 80% → 1,000P 차감
	}

	@Test
	void personalRateIsRoundedHalfUpLikeTheTeamRate() {
		assertEquals(1_025, PointSettlement.byPersonalRate(2_049, 1, 2).totalReturn());
		assertEquals(1_667, PointSettlement.byPersonalRate(5_000, 1, 3).totalReturn()); // 1,666.7 → 1,667
	}

	@Test
	void undefinedInputsAreRejectedInsteadOfGuessed() {
		// 대상 0(성공률 없음), 성공 > 대상, 7일 미만 100%는 위키에 규칙이 없다.
		assertThrows(IllegalArgumentException.class, () -> PointSettlement.byTeamRate(5_000, 0, 0, 14));
		assertThrows(IllegalArgumentException.class, () -> PointSettlement.byTeamRate(5_000, 8, 7, 14));
		assertThrows(IllegalArgumentException.class, () -> PointSettlement.byTeamRate(5_000, 6, 6, 6));
		assertThrows(IllegalArgumentException.class, () -> PointSettlement.byPersonalRate(5_000, 0, 0));
		assertThrows(IllegalArgumentException.class, () -> PointSettlement.expelled(0));
	}

	@Test
	void woodShareIsTheSingleFifteenPercentConstant() {
		assertEquals(15, PointSettlement.WOOD_PERCENT);
	}

	private static void assertSettlement(PointSettlement result, int totalReturn, int point, int wood, int deducted) {
		assertEquals(totalReturn, result.totalReturn(), "총 반환");
		assertEquals(point, result.point(), "포인트");
		assertEquals(wood, result.wood(), "장작");
		assertEquals(deducted, result.deducted(), "차감");
		assertEquals(totalReturn, result.point() + result.wood(), "포인트 + 장작 = 총 반환");
	}
}
