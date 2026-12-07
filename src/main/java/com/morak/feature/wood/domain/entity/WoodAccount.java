package com.morak.feature.wood.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

/** 유저당 1개인 장작 계정(위키 §2 장작). 잔액은 동시성 때문에 엔티티가 아니라 조건부 UPDATE로만 바꾼다. */
@Entity
@Table(name = "wood_account")
public class WoodAccount {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	/** user 도메인이라 FK 없이 ID만 저장한다. (user_id)가 유니크다. */
	@Column(name = "user_id", nullable = false, unique = true)
	private Long userId;

	/** 장작 개수. DB에서 CHECK (balance >= 0)로 음수를 막는다. */
	@Column(nullable = false)
	private Long balance;

	/** UTC 시각 (백엔드 위키 §3: DATETIME은 UTC). */
	@Column(name = "created_at", nullable = false, updatable = false)
	private LocalDateTime createdAt;

	/** 잔액 변경 시각 (UTC). */
	@Column(name = "updated_at", nullable = false)
	private LocalDateTime updatedAt;

	protected WoodAccount() {}

	public Long getId() { return id; }
	public Long getUserId() { return userId; }
	public Long getBalance() { return balance; }
	public LocalDateTime getCreatedAt() { return createdAt; }
	public LocalDateTime getUpdatedAt() { return updatedAt; }
}
