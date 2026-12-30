package com.morak.feature.wood.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

/** 장작 거래 원장. 추가만 하고 수정·삭제하지 않는다. */
@Entity
@Table(name = "wood_transaction")
public class WoodTransaction {

	public static final int MAX_CHALLENGE_TITLE_LENGTH = 50;
	public static final int MAX_IDEMPOTENCY_KEY_LENGTH = 100;

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "account_id", nullable = false, updatable = false)
	private Long accountId;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20, updatable = false)
	private WoodTransactionType type;

	/** 변동 개수. 적립은 +이고 0은 DB CHECK로 막는다. */
	@Column(nullable = false, updatable = false)
	private Long amount;

	@Column(name = "balance_after", nullable = false, updatable = false)
	private Long balanceAfter;

	/** 정산한 참가자 ID. participation 도메인이라 FK 없이 ID만 저장한다. */
	@Column(name = "participation_id", updatable = false)
	private Long participationId;

	/** 내역 표시용 거래 당시 챌린지 이름. 이후 이름이 바뀌어도 갱신하지 않는다. */
	@Column(name = "challenge_title", length = MAX_CHALLENGE_TITLE_LENGTH, updatable = false)
	private String challengeTitle;

	/** 같은 거래를 두 번 처리하지 않도록 유니크로 막는 키 (예: SETTLE:{participationId}). */
	@Column(name = "idempotency_key", nullable = false, unique = true, length = MAX_IDEMPOTENCY_KEY_LENGTH, updatable = false)
	private String idempotencyKey;

	/** UTC 시각 (백엔드 위키 §3: DATETIME은 UTC). */
	@Column(name = "created_at", nullable = false, updatable = false)
	private LocalDateTime createdAt;

	protected WoodTransaction() {}

	private WoodTransaction(
			Long accountId,
			WoodTransactionType type,
			Long amount,
			Long balanceAfter,
			Long participationId,
			String challengeTitle,
			String idempotencyKey,
			LocalDateTime createdAt) {
		this.accountId = accountId;
		this.type = type;
		this.amount = amount;
		this.balanceAfter = balanceAfter;
		this.participationId = participationId;
		this.challengeTitle = challengeTitle;
		this.idempotencyKey = idempotencyKey;
		this.createdAt = createdAt;
	}

	/** 정산 적립. amount는 양수로 받는다. 참가자당 한 건이다. */
	public static WoodTransaction settle(
			Long accountId,
			Long participationId,
			String challengeTitle,
			long amount,
			long balanceAfter,
			LocalDateTime createdAtUtc) {
		return new WoodTransaction(
				accountId,
				WoodTransactionType.SETTLE,
				amount,
				balanceAfter,
				participationId,
				challengeTitle,
				settleKey(participationId),
				createdAtUtc);
	}

	/** 상점 구매. price는 양수로 받아 음수로 남긴다. */
	public static WoodTransaction purchase(
			Long accountId, Long userId, String requestId, long price, long balanceAfter, LocalDateTime createdAtUtc) {
		return new WoodTransaction(accountId, WoodTransactionType.PURCHASE, -price, balanceAfter, null, null,
				"PURCHASE:" + userId + ":" + requestId, createdAtUtc);
	}

	/** 정산 적립의 멱등키. 포인트 원장의 정산 키와 같은 모양이고 원장 테이블이 달라 겹치지 않는다. */
	public static String settleKey(Long participationId) {
		return "SETTLE:" + participationId;
	}

	public Long getId() { return id; }
	public Long getAccountId() { return accountId; }
	public WoodTransactionType getType() { return type; }
	public Long getAmount() { return amount; }
	public Long getBalanceAfter() { return balanceAfter; }
	public Long getParticipationId() { return participationId; }
	public String getChallengeTitle() { return challengeTitle; }
	public String getIdempotencyKey() { return idempotencyKey; }
	public LocalDateTime getCreatedAt() { return createdAt; }
}
