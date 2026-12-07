package com.morak.feature.wood.application.dto;

import com.morak.feature.wood.domain.entity.WoodTransaction;

/** @param amount 변동 개수. 적립은 + */
public record WoodChangeResult(Long transactionId, long amount, long balanceAfter) {

	public static WoodChangeResult from(WoodTransaction transaction) {
		return new WoodChangeResult(transaction.getId(), transaction.getAmount(), transaction.getBalanceAfter());
	}
}
