package com.morak.feature.shop.application.service;

import com.morak.common.exception.BusinessException;
import com.morak.feature.shop.application.dto.PurchaseResult;
import com.morak.feature.shop.application.dto.ShopView;
import com.morak.feature.shop.application.port.out.ShopStageReader;
import com.morak.feature.shop.application.port.out.ShopStore;
import com.morak.feature.shop.application.port.out.ShopWallet;
import com.morak.feature.shop.domain.entity.ShopItem;
import com.morak.feature.shop.domain.entity.ShopSlot;
import com.morak.feature.shop.domain.exception.ShopErrorCode;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** 장작 상점(위키 §4.11). TODO(D-68): 경로·응답·요청 번호 처리는 PM 확인 전 제안이다. */
@Service
public class ShopService {

	private final ShopStore store;
	private final ShopWallet wallet;
	private final ShopStageReader stages;
	private final ShopImages images;
	private final Clock clock;

	public ShopService(ShopStore store, ShopWallet wallet, ShopStageReader stages, ShopImages images, Clock clock) {
		this.store = store;
		this.wallet = wallet;
		this.stages = stages;
		this.images = images;
		this.clock = clock;
	}

	@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
	public ShopView read(long userId) {
		Set<Long> owned = store.findOwnedItemIds(userId);
		List<ShopView.Item> items = store.findItems().stream()
				.filter(item -> item.onSale() || owned.contains(item.id()))
				.map(item -> new ShopView.Item(item.code(), item.name(), item.slot(), item.price(),
						owned.contains(item.id()), item.onSale(), images.url(item.code())))
				.toList();
		return new ShopView(wallet.balance(userId), stages.morakiStage(userId), items, store.findEquipped(userId));
	}

	/**
	 * 장작 사용·보유·꾸미기를 한 트랜잭션으로 저장한다. 장작 계정을 먼저 잠가, 두 번 눌러도 늦은 요청은 앞 요청의 결과를 보고 판단한다.
	 *
	 * @param seenPrice 화면에서 본 가격. 지금 가격과 다르면 사지 않는다
	 */
	@Transactional
	public PurchaseResult purchase(long userId, String itemCode, long seenPrice, String requestId) {
		long balance = wallet.lockBalance(userId);
		ShopItem item = item(itemCode);
		Optional<Long> processed = store.findPurchasedItemId(userId, requestId);
		if (processed.isPresent()) {
			if (processed.get() != item.id()) {
				throw rejected(ShopErrorCode.REQUEST_ID_CONFLICT, userId, itemCode);
			}
			return result(userId, balance);
		}
		if (store.findOwnedItemIds(userId).contains(item.id())) {
			throw rejected(ShopErrorCode.ALREADY_OWNED, userId, itemCode);
		}
		if (!item.onSale()) {
			throw rejected(ShopErrorCode.NOT_ON_SALE, userId, itemCode);
		}
		if (item.price() != seenPrice) {
			throw rejected(ShopErrorCode.PRICE_CHANGED, userId, itemCode);
		}
		if (balance < item.price()) {
			throw rejected(ShopErrorCode.NOT_ENOUGH_WOOD, userId, itemCode);
		}
		long balanceAfter = wallet.spend(userId, requestId, item.price());
		LocalDateTime now = now();
		store.addOwnership(userId, item, requestId, now);
		store.equip(userId, item, now);
		return result(userId, balanceAfter);
	}

	/** 산 상품을 꾸미거나 뺀다. itemCode가 null이면 그 자리를 비운다. */
	@Transactional
	public Map<ShopSlot, String> changeEquip(long userId, ShopSlot slot, String itemCode) {
		if (itemCode == null) {
			store.unequip(userId, slot);
		} else {
			ShopItem item = item(itemCode);
			if (item.slot() != slot) {
				throw rejected(ShopErrorCode.SLOT_MISMATCH, userId, itemCode);
			}
			if (!store.findOwnedItemIds(userId).contains(item.id())) {
				throw rejected(ShopErrorCode.NOT_OWNED, userId, itemCode);
			}
			store.equip(userId, item, now());
		}
		return store.findEquipped(userId);
	}

	private PurchaseResult result(long userId, long balance) {
		Set<Long> owned = store.findOwnedItemIds(userId);
		List<String> codes = store.findItems().stream()
				.filter(item -> owned.contains(item.id()))
				.map(ShopItem::code)
				.toList();
		return new PurchaseResult(balance, codes, store.findEquipped(userId));
	}

	private ShopItem item(String code) {
		return store.findItem(code)
				.orElseThrow(() -> new BusinessException(ShopErrorCode.ITEM_NOT_FOUND, "itemCode=" + code));
	}

	private LocalDateTime now() {
		return LocalDateTime.now(clock).truncatedTo(ChronoUnit.MICROS);
	}

	private static BusinessException rejected(ShopErrorCode errorCode, long userId, String itemCode) {
		return new BusinessException(errorCode, "userId=" + userId + " itemCode=" + itemCode);
	}
}
