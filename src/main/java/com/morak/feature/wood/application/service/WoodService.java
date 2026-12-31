package com.morak.feature.wood.application.service;

import com.morak.common.exception.BusinessException;
import com.morak.feature.wood.application.dto.WoodChangeResult;
import com.morak.feature.wood.application.dto.WoodLedgerResult;
import com.morak.feature.wood.domain.entity.WoodAccount;
import com.morak.feature.wood.domain.entity.WoodTransaction;
import com.morak.feature.wood.domain.entity.WoodTransactionType;
import com.morak.feature.wood.domain.exception.WoodErrorCode;
import com.morak.feature.wood.domain.repository.WoodAccountRepository;
import com.morak.feature.wood.domain.repository.WoodTransactionRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 장작 적립과 잔액·원장 조회(위키 §2 장작, §4.5 포인트·장작 분할, §4.6). 장작은 정산에서 적립하고 상점에서 쓰며 포인트로 바꿀 수 없다.
 * 잔액 변경과 원장 기록은 한 트랜잭션이라 둘 중 하나만 반영되는 일이 없다. 원장 조회는 포인트 원장과 같은 방식이다.
 *
 * <p>장작 계정 잠금은 락 순서의 마지막이다: 포인트 계정 → 챌린지 → 참가자 → 장작 계정. 정산은 그 사용자의 포인트 계정을 잠근 채
 * 호출하고, 상점 구매는 장작 계정만 잠근다.
 *
 * <p>거절할 때는 판단 근거를 BusinessException의 detail에 담는다. 성공한 적립은 원장 자체가 기록이므로 따로 로그를 남기지 않는다.
 *
 * <p>TODO(O-20): 장작 원장·잔액 설계가 위키에 없어 포인트 원장과 같은 구조(계정 + 추가만 하는 원장, 멱등키 SETTLE:{participationId})로
 * 둔 임시 설계다.
 */
@Service
public class WoodService {

	public static final int DEFAULT_LIMIT = 20;
	public static final int MAX_LIMIT = 100;

	private final WoodAccountRepository accountRepository;
	private final WoodTransactionRepository transactionRepository;
	private final Clock clock;

	public WoodService(WoodAccountRepository accountRepository, WoodTransactionRepository transactionRepository,
			Clock clock) {
		this.accountRepository = accountRepository;
		this.transactionRepository = transactionRepository;
		this.clock = clock;
	}

	/**
	 * 챌린지 정산으로 장작을 적립한다. 원금 반환의 장작 몫과 기간별 추가 보상을 합쳐 참가자당 한 건이다 (키: SETTLE:{participationId}).
	 * 같은 키로 다시 호출하면 잔액을 바꾸지 않고 처음 결과를 돌려준다. challengeTitle은 내역 표시용으로 거래 당시 이름을 그대로 남긴다.
	 */
	@Transactional
	public WoodChangeResult settle(Long userId, Long participationId, String challengeTitle, long amount) {
		Command command = new Command(WoodTransactionType.SETTLE, userId, amount,
				WoodTransaction.settleKey(participationId));
		require(command, "userId", userId);
		require(command, "participationId", participationId);
		validateChallengeTitle(command, challengeTitle);
		if (amount <= 0) {
			throw rejected(WoodErrorCode.INVALID_AMOUNT, command.describe());
		}
		LocalDateTime now = now();
		Long accountId = accountRepository.lockForUpdate(userId, now);
		Optional<WoodTransaction> processed = transactionRepository.findByIdempotencyKey(command.idempotencyKey());
		if (processed.isPresent()) {
			return replay(command, accountId, processed.get());
		}
		long balanceAfter = accountRepository.increase(accountId, amount, now);
		return WoodChangeResult.from(save(command,
				WoodTransaction.settle(accountId, participationId, challengeTitle, amount, balanceAfter, now)));
	}

	/** 장작 계정을 잠그고 잔액을 돌려준다. 잠금은 부른 쪽 트랜잭션이 끝날 때까지다. */
	@Transactional(propagation = Propagation.MANDATORY)
	public long lockBalance(Long userId) {
		return accountRepository.readBalance(accountRepository.lockForUpdate(userId, now()));
	}

	/** 상점 구매로 장작을 쓴다(위키 §4.11). 구매와 함께 저장돼야 해서 부른 쪽 트랜잭션 안에서만 쓴다. */
	@Transactional(propagation = Propagation.MANDATORY)
	public long spend(Long userId, String requestId, long amount) {
		if (amount <= 0) {
			throw rejected(WoodErrorCode.INVALID_AMOUNT, "userId=" + userId + " amount=" + amount);
		}
		LocalDateTime now = now();
		Long accountId = accountRepository.lockForUpdate(userId, now);
		long balanceAfter = accountRepository.increase(accountId, -amount, now);
		transactionRepository.save(
				WoodTransaction.purchase(accountId, userId, requestId, amount, balanceAfter, now));
		return balanceAfter;
	}

	/** 현재 장작 잔액. 계정이 없으면(아직 적립받은 적 없음) 0이다. */
	@Transactional(readOnly = true)
	public long getBalance(Long userId) {
		return accountRepository.findByUserId(userId).map(WoodAccount::getBalance).orElse(0L);
	}

	/**
	 * 현재 잔액과 거래 내역 (id 내림차순 = 최신순). before가 있으면 그 id보다 오래된 거래부터.
	 * REPEATABLE READ로 두 조회가 같은 시점을 보게 해, 그 사이 적립이 커밋돼도 잔액과 내역이 어긋나지 않는다.
	 * 계정이 없으면 잔액 0, 내역 없음. limit은 1~100으로 맞춘다. 포인트 원장 조회({@code PointService.getLedger})와 같다.
	 */
	@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
	public WoodLedgerResult getLedger(Long userId, Long before, Integer limit) {
		if (before != null && before <= 0) {
			throw rejected(WoodErrorCode.INVALID_CURSOR, "userId=" + userId + " before=" + before);
		}
		int size = limit == null ? DEFAULT_LIMIT : Math.max(1, Math.min(limit, MAX_LIMIT));
		return accountRepository.findByUserId(userId)
				.map(account -> {
					// 한 개 더 읽어 다음 페이지가 있는지 판단한다.
					List<WoodTransaction> rows = transactionRepository.findByAccountId(account.getId(), before, size + 1);
					boolean hasNext = rows.size() > size;
					List<WoodTransaction> page = hasNext ? rows.subList(0, size) : rows;
					Long nextCursor = hasNext ? page.get(page.size() - 1).getId() : null;
					return WoodLedgerResult.of(account.getBalance(), page, nextCursor);
				})
				.orElseGet(WoodLedgerResult::empty);
	}

	/** PostgreSQL은 마이크로초까지만 저장하므로 미리 잘라 응답과 DB 값을 맞춘다. */
	private LocalDateTime now() {
		return LocalDateTime.now(clock).truncatedTo(ChronoUnit.MICROS);
	}

	/** 이미 처리한 키면 처음 결과를 돌려준다. 계정·종류·개수가 다르면 호출한 쪽이 키를 잘못 만든 것이라 거절한다. */
	private WoodChangeResult replay(Command command, Long accountId, WoodTransaction processed) {
		boolean sameRequest = processed.getAccountId().equals(accountId)
				&& processed.getType() == command.type()
				&& processed.getAmount() == command.amount();
		if (!sameRequest) {
			throw rejected(WoodErrorCode.IDEMPOTENCY_KEY_CONFLICT, command.describe()
					+ " accountId=" + accountId
					+ " | existing transactionId=" + processed.getId()
					+ " accountId=" + processed.getAccountId()
					+ " type=" + processed.getType()
					+ " amount=" + processed.getAmount());
		}
		return WoodChangeResult.from(processed);
	}

	/** 다른 유저가 같은 키로 동시에 저장하면 유니크 제약에 걸린다. 정상 흐름에서는 생기지 않아 키 충돌로 알린다. */
	private WoodTransaction save(Command command, WoodTransaction transaction) {
		try {
			return transactionRepository.save(transaction);
		} catch (DataIntegrityViolationException exception) {
			throw new BusinessException(WoodErrorCode.IDEMPOTENCY_KEY_CONFLICT,
					"같은 idempotencyKey가 동시에 저장됨 " + command.describe() + " accountId=" + transaction.getAccountId(),
					exception);
		}
	}

	private static void require(Command command, String name, Object value) {
		if (value == null) {
			throw rejected(WoodErrorCode.MISSING_REQUIRED_VALUE, command.describe() + " missing=" + name);
		}
	}

	private static void validateChallengeTitle(Command command, String challengeTitle) {
		if (challengeTitle == null
				|| challengeTitle.isBlank()
				|| challengeTitle.length() > WoodTransaction.MAX_CHALLENGE_TITLE_LENGTH) {
			throw rejected(WoodErrorCode.INVALID_CHALLENGE_TITLE, command.describe()
					+ " challengeTitleLength=" + (challengeTitle == null ? "null" : challengeTitle.length()));
		}
	}

	private static BusinessException rejected(WoodErrorCode errorCode, String detail) {
		return new BusinessException(errorCode, detail);
	}

	/** 로그와 중복 요청 비교에 쓰는 요청 요약. */
	private record Command(WoodTransactionType type, Long userId, long amount, String idempotencyKey) {

		String describe() {
			return "type=" + type + " userId=" + userId + " amount=" + amount + " idempotencyKey=" + idempotencyKey;
		}
	}
}
