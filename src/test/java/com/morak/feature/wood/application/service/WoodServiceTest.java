package com.morak.feature.wood.application.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.morak.common.exception.BusinessException;
import com.morak.feature.wood.application.dto.WoodChangeResult;
import com.morak.feature.wood.domain.entity.WoodTransaction;
import com.morak.feature.wood.domain.entity.WoodTransactionType;
import com.morak.feature.wood.domain.exception.WoodErrorCode;
import com.morak.feature.wood.domain.repository.WoodAccountRepository;
import com.morak.feature.wood.domain.repository.WoodTransactionRepository;
import java.lang.reflect.Field;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.springframework.dao.DataIntegrityViolationException;

/** 장작 정산 적립(위키 §4.5). 실제 DB 락·유니크 제약은 정산 통합 테스트에서 확인한다. */
class WoodServiceTest {

	private static final Long USER = 10L;
	private static final Long OTHER_USER = 20L;
	private static final String TITLE = "매일 아침 러닝";

	private final FakeAccountRepository accounts = new FakeAccountRepository();
	private final FakeTransactionRepository transactions = new FakeTransactionRepository();
	private final WoodService service = new WoodService(
			accounts, transactions, Clock.fixed(Instant.parse("2026-11-27T15:10:00.123456789Z"), ZoneOffset.UTC));

	@Test
	void settleCreditsWoodWithSettleKey() {
		WoodChangeResult result = service.settle(USER, 7L, TITLE, 1_750);

		assertEquals(1_750, result.amount());
		assertEquals(1_750, result.balanceAfter());
		WoodTransaction saved = transactions.saved.get(0);
		assertEquals(WoodTransactionType.SETTLE, saved.getType());
		assertEquals(accounts.accountIdOf(USER), saved.getAccountId());
		assertEquals(7L, saved.getParticipationId());
		assertEquals(TITLE, saved.getChallengeTitle());
		assertEquals("SETTLE:7", saved.getIdempotencyKey());
		assertEquals(LocalDateTime.of(2026, 11, 27, 15, 10, 0, 123_456_000), saved.getCreatedAt());
	}

	@Test
	void settlementsOfDifferentParticipationsAddUp() {
		service.settle(USER, 7L, TITLE, 750);

		assertEquals(1_500, service.settle(USER, 8L, TITLE, 750).balanceAfter());
		assertEquals(1_500, accounts.balanceOf(USER));
	}

	@Test
	void sameParticipationIsCreditedOnlyOnce() {
		WoodChangeResult first = service.settle(USER, 7L, TITLE, 750);
		WoodChangeResult second = service.settle(USER, 7L, TITLE, 750);

		assertEquals(first, second);
		assertEquals(750, accounts.balanceOf(USER));
		assertEquals(1, transactions.saved.size());
	}

	@Test
	void sameKeyWithDifferentAmountOrUserIsConflict() {
		service.settle(USER, 7L, TITLE, 750);

		assertRejected(WoodErrorCode.IDEMPOTENCY_KEY_CONFLICT, () -> service.settle(USER, 7L, TITLE, 600));
		assertRejected(WoodErrorCode.IDEMPOTENCY_KEY_CONFLICT, () -> service.settle(OTHER_USER, 7L, TITLE, 750));
		assertEquals(750, accounts.balanceOf(USER));
		assertEquals(0, accounts.balanceOf(OTHER_USER));
	}

	@Test
	void duplicateKeyAtSaveIsTranslatedToConflict() {
		transactions.failNextSave = true;

		assertRejected(WoodErrorCode.IDEMPOTENCY_KEY_CONFLICT, () -> service.settle(USER, 7L, TITLE, 750));
	}

	@Test
	void invalidInputIsRejectedWithoutChanges() {
		assertRejected(WoodErrorCode.INVALID_AMOUNT, () -> service.settle(USER, 7L, TITLE, 0));
		assertRejected(WoodErrorCode.INVALID_AMOUNT, () -> service.settle(USER, 7L, TITLE, -1));
		assertRejected(WoodErrorCode.MISSING_REQUIRED_VALUE, () -> service.settle(null, 7L, TITLE, 750));
		assertRejected(WoodErrorCode.MISSING_REQUIRED_VALUE, () -> service.settle(USER, null, TITLE, 750));
		assertRejected(WoodErrorCode.INVALID_CHALLENGE_TITLE, () -> service.settle(USER, 7L, null, 750));
		assertRejected(WoodErrorCode.INVALID_CHALLENGE_TITLE, () -> service.settle(USER, 7L, "가".repeat(51), 750));
		assertEquals(0, transactions.saved.size());
		service.settle(USER, 7L, "가".repeat(50), 750);
	}

	private static void assertRejected(WoodErrorCode expected, Executable action) {
		assertEquals(expected, assertThrows(BusinessException.class, action).getErrorCode());
	}

	/** 실제 DB 락은 없다. */
	private static class FakeAccountRepository implements WoodAccountRepository {

		private final Map<Long, Long> accountIds = new HashMap<>();
		private final Map<Long, Long> balances = new HashMap<>();

		@Override
		public Long lockForUpdate(Long userId, LocalDateTime nowUtc) {
			Long accountId = accountIds.computeIfAbsent(userId, id -> (long) accountIds.size() + 1);
			balances.putIfAbsent(accountId, 0L);
			return accountId;
		}

		@Override
		public long increase(Long accountId, long amount, LocalDateTime nowUtc) {
			return balances.merge(accountId, amount, Long::sum);
		}

		Long accountIdOf(Long userId) { return accountIds.get(userId); }
		long balanceOf(Long userId) { return balances.getOrDefault(accountIds.get(userId), 0L); }
	}

	private static class FakeTransactionRepository implements WoodTransactionRepository {

		private final List<WoodTransaction> saved = new ArrayList<>();
		/** 다른 유저가 같은 키로 동시에 저장해 유니크 제약에 걸린 상황을 흉내 낸다. */
		private boolean failNextSave;

		@Override
		public WoodTransaction save(WoodTransaction transaction) {
			if (failNextSave) {
				failNextSave = false;
				throw new DataIntegrityViolationException("uk_wood_transaction_idempotency");
			}
			setField(transaction, "id", (long) saved.size() + 1);
			saved.add(transaction);
			return transaction;
		}

		@Override
		public Optional<WoodTransaction> findByIdempotencyKey(String idempotencyKey) {
			return saved.stream().filter(t -> t.getIdempotencyKey().equals(idempotencyKey)).findFirst();
		}
	}

	private static void setField(Object target, String name, Object value) {
		try {
			Field field = target.getClass().getDeclaredField(name);
			field.setAccessible(true);
			field.set(target, value);
		} catch (ReflectiveOperationException exception) {
			throw new IllegalStateException(exception);
		}
	}
}
