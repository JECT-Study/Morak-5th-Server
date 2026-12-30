package com.morak.feature.shop.application.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.morak.common.exception.BusinessException;
import com.morak.feature.shop.application.dto.PurchaseResult;
import com.morak.feature.shop.application.dto.ShopView;
import com.morak.feature.shop.application.port.out.ShopStageReader;
import com.morak.feature.shop.domain.entity.ShopSlot;
import com.morak.feature.shop.domain.exception.ShopErrorCode;
import com.morak.feature.wood.application.service.WoodService;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/** 장작 상점(위키 §4.11)을 실제 PostgreSQL과 장작 트랜잭션으로 검증한다. Docker가 실행 중이어야 한다. */
@SpringBootTest(properties = "morak.auth.jwt.secret=integration-test-secret-integration-test-secret")
class ShopIntegrationTest {

	private static final long ME = 1L;

	@TestConfiguration(proxyBeanMethods = false)
	static class Containers {

		@Bean
		@ServiceConnection
		PostgreSQLContainer postgres() {
			return new PostgreSQLContainer(DockerImageName.parse("postgres:latest"));
		}
	}

	@Autowired private ShopService shop;
	@Autowired private WoodService woods;
	@Autowired private JdbcClient jdbc;
	@MockitoBean private ShopStageReader stages;

	@BeforeEach
	void setUp() {
		clean();
		woods.settle(ME, 1L, "챌린지", 750);
	}

	@AfterEach
	void clean() {
		jdbc.sql("DELETE FROM morak.shop_equip").update();
		jdbc.sql("DELETE FROM morak.shop_ownership").update();
		jdbc.sql("DELETE FROM morak.wood_transaction").update();
		jdbc.sql("DELETE FROM morak.wood_account").update();
		jdbc.sql("UPDATE morak.shop_item SET on_sale = TRUE").update();
	}

	@Test
	void showsAllFifteenItemsAndBuyingSpendsWoodAndPlacesTheItem() {
		assertEquals(15, shop.read(ME).items().size());
		assertTrue(shop.read(ME).items().get(0).imageUrl().endsWith("/storage/v1/object/public/shop-items/CAT_PAJAMAS.webp"));

		PurchaseResult result = shop.purchase(ME, "ACOUSTIC_GUITAR", 300, "r1");

		assertEquals(450, result.woodBalance());
		assertEquals(List.of("ACOUSTIC_GUITAR"), result.ownedItemCodes());
		assertEquals(Map.of(ShopSlot.GUITAR, "ACOUSTIC_GUITAR"), result.equipped());
		assertEquals(450, woods.getBalance(ME));
		assertEquals(-300, woods.getLedger(ME, null, null).transactions().getFirst().amount());
	}

	@Test
	void repeatedRequestNumberSpendsOnce() {
		shop.purchase(ME, "LANTERN", 150, "r1");

		assertEquals(600, shop.purchase(ME, "LANTERN", 150, "r1").woodBalance());
		assertRejected(ShopErrorCode.REQUEST_ID_CONFLICT, () -> shop.purchase(ME, "CAMPING_CHAIR", 150, "r1"));
		assertRejected(ShopErrorCode.ALREADY_OWNED, () -> shop.purchase(ME, "LANTERN", 150, "r2"));
		assertEquals(600, woods.getBalance(ME));
	}

	@Test
	void rejectionsLeaveWoodUntouched() {
		assertRejected(ShopErrorCode.NOT_ENOUGH_WOOD, () -> shop.purchase(ME, "CAT_PAJAMAS", 800, "r1"));
		assertRejected(ShopErrorCode.PRICE_CHANGED, () -> shop.purchase(ME, "LANTERN", 100, "r2"));
		assertRejected(ShopErrorCode.ITEM_NOT_FOUND, () -> shop.purchase(ME, "NOTHING", 100, "r3"));
		offSale("LANTERN");
		assertRejected(ShopErrorCode.NOT_ON_SALE, () -> shop.purchase(ME, "LANTERN", 150, "r4"));
		assertEquals(750, woods.getBalance(ME));
		assertEquals(Map.of(), shop.read(ME).equipped());
	}

	@Test
	void offSaleItemIsHiddenUnlessOwned() {
		shop.purchase(ME, "LANTERN", 150, "r1");
		offSale("LANTERN");
		offSale("CAMPING_CHAIR");

		List<String> codes = shop.read(ME).items().stream().map(ShopView.Item::code).toList();

		assertEquals(14, codes.size());
		assertFalse(codes.contains("CAMPING_CHAIR"));
		assertEquals(Map.of(), shop.changeEquip(ME, ShopSlot.LANTERN, null));
		assertEquals(Map.of(ShopSlot.LANTERN, "LANTERN"), shop.changeEquip(ME, ShopSlot.LANTERN, "LANTERN"));
	}

	@Test
	void oneItemPerSlotAndTheReplacedOneStaysOwned() {
		woods.settle(ME, 2L, "챌린지", 2_000);
		shop.purchase(ME, "TRIANGLE_TENT", 1_200, "r1");
		shop.purchase(ME, "CAMPER_VAN", 1_200, "r2");

		assertEquals(Map.of(ShopSlot.HOUSE, "CAMPER_VAN"), shop.read(ME).equipped());
		assertEquals(Map.of(ShopSlot.HOUSE, "TRIANGLE_TENT"),
				shop.changeEquip(ME, ShopSlot.HOUSE, "TRIANGLE_TENT"));
		assertRejected(ShopErrorCode.SLOT_MISMATCH, () -> shop.changeEquip(ME, ShopSlot.OUTFIT, "CAMPER_VAN"));
		assertRejected(ShopErrorCode.NOT_OWNED, () -> shop.changeEquip(ME, ShopSlot.LANTERN, "LANTERN"));
	}

	@Test
	void simultaneousTapsSpendOnce() throws Exception {
		Callable<PurchaseResult> same = () -> shop.purchase(ME, "HAMMOCK", 300, "same");
		for (Future<PurchaseResult> done : runTogether(same, same)) {
			assertEquals(450, done.get().woodBalance());
		}

		List<Future<PurchaseResult>> different = runTogether(
				() -> shop.purchase(ME, "TELESCOPE", 300, "a"),
				() -> shop.purchase(ME, "TELESCOPE", 300, "b"));

		long succeeded = different.stream().filter(done -> done.state() == Future.State.SUCCESS).count();
		assertEquals(1, succeeded);
		assertEquals(150, woods.getBalance(ME));
	}

	private List<Future<PurchaseResult>> runTogether(Callable<PurchaseResult> first, Callable<PurchaseResult> second)
			throws InterruptedException {
		try (var executor = Executors.newFixedThreadPool(2)) {
			return new ArrayList<>(executor.invokeAll(List.of(first, second)));
		}
	}

	private void offSale(String code) {
		jdbc.sql("UPDATE morak.shop_item SET on_sale = FALSE WHERE code = :code").param("code", code).update();
	}

	private static void assertRejected(ShopErrorCode expected, Runnable action) {
		assertEquals(expected, assertThrows(BusinessException.class, action::run).getErrorCode());
	}
}
