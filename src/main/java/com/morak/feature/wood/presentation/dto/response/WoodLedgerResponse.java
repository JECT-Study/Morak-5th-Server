package com.morak.feature.wood.presentation.dto.response;

import com.morak.feature.wood.application.dto.WoodLedgerResult;
import com.morak.feature.wood.domain.entity.WoodTransactionType;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;

/** 포인트 원장 응답({@code PointLedgerResponse})과 같은 모양이다. 장작은 지급 사유가 없어 reason만 없다. */
public record WoodLedgerResponse(
		@Schema(description = "현재 장작 잔액", example = "1750")
		long balance,
		@Schema(description = "거래 내역 (최신순)")
		List<TransactionResponse> transactions,
		@Schema(description = "다음 페이지 요청 시 before로 넘길 값. 마지막 페이지면 null", nullable = true, example = "31")
		Long nextCursor) {

	public static WoodLedgerResponse from(WoodLedgerResult result) {
		return new WoodLedgerResponse(
				result.balance(),
				result.transactions().stream().map(TransactionResponse::from).toList(),
				result.nextCursor());
	}

	public record TransactionResponse(
			@Schema(description = "거래 ID", example = "42")
			Long id,
			@Schema(description = "SETTLE: 챌린지 결과 정산으로 장작 적립, PURCHASE: 상점 구매")
			WoodTransactionType type,
			@Schema(description = "거래 당시 챌린지 이름. 정산 적립(SETTLE)일 때 있다", nullable = true, example = "매일 아침 러닝")
			String challengeTitle,
			@Schema(description = "변동 장작. 적립은 +, 사용은 -", example = "1750")
			long amount,
			@Schema(description = "거래 후 잔액", example = "1750")
			long balanceAfter,
			@Schema(description = "거래 시각 (UTC, 화면에는 KST로 변환)", example = "2026-12-06T15:10:00Z")
			Instant createdAt) {

		static TransactionResponse from(WoodLedgerResult.Entry entry) {
			return new TransactionResponse(
					entry.id(),
					entry.type(),
					entry.challengeTitle(),
					entry.amount(),
					entry.balanceAfter(),
					entry.createdAt());
		}
	}
}
