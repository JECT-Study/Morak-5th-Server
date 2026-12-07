package com.morak.feature.wood.application.dto;

import com.morak.feature.wood.domain.entity.WoodTransaction;
import com.morak.feature.wood.domain.entity.WoodTransactionType;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

/**
 * 장작 잔액과 거래 내역. 포인트 원장({@code PointLedgerResult})과 같은 모양이고, 장작은 지급 사유가 없어 reason만 없다.
 *
 * @param transactions 최신순
 * @param nextCursor 다음 페이지 요청 시 before로 넘길 값. 마지막 페이지면 null
 */
public record WoodLedgerResult(long balance, List<Entry> transactions, Long nextCursor) {

	public static WoodLedgerResult of(long balance, List<WoodTransaction> transactions, Long nextCursor) {
		return new WoodLedgerResult(balance, transactions.stream().map(Entry::from).toList(), nextCursor);
	}

	public static WoodLedgerResult empty() {
		return new WoodLedgerResult(0, List.of(), null);
	}

	/**
	 * @param challengeTitle 거래 당시 챌린지 이름. 정산 적립(SETTLE)에 있다
	 * @param amount 적립은 +
	 */
	public record Entry(
			Long id,
			WoodTransactionType type,
			String challengeTitle,
			long amount,
			long balanceAfter,
			Instant createdAt) {

		static Entry from(WoodTransaction transaction) {
			return new Entry(
					transaction.getId(),
					transaction.getType(),
					transaction.getChallengeTitle(),
					transaction.getAmount(),
					transaction.getBalanceAfter(),
					transaction.getCreatedAt().toInstant(ZoneOffset.UTC));
		}
	}
}
