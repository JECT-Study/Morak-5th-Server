package com.morak.feature.shop.infrastructure.persistence;

import com.morak.feature.shop.application.port.out.ShopStore;
import com.morak.feature.shop.domain.entity.ShopItem;
import com.morak.feature.shop.domain.entity.ShopSlot;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcShopStore implements ShopStore {

	private static final String ITEM = "SELECT id, code, name, slot, price, on_sale FROM morak.shop_item";

	private final JdbcClient jdbc;

	public JdbcShopStore(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	@Override
	public List<ShopItem> findItems() {
		return jdbc.sql(ITEM + " ORDER BY sort_order, id").query((rs, row) -> item(rs)).list();
	}

	@Override
	public Optional<ShopItem> findItem(String code) {
		return jdbc.sql(ITEM + " WHERE code = :code").param("code", code).query((rs, row) -> item(rs)).optional();
	}

	@Override
	public Set<Long> findOwnedItemIds(long userId) {
		return jdbc.sql("SELECT item_id FROM morak.shop_ownership WHERE user_id = :userId")
				.param("userId", userId)
				.query(Long.class)
				.set();
	}

	@Override
	public Optional<Long> findPurchasedItemId(long userId, String requestId) {
		return jdbc.sql("SELECT item_id FROM morak.shop_ownership WHERE user_id = :userId AND request_id = :requestId")
				.param("userId", userId)
				.param("requestId", requestId)
				.query(Long.class)
				.optional();
	}

	@Override
	public void addOwnership(long userId, ShopItem item, String requestId, LocalDateTime nowUtc) {
		jdbc.sql("""
				INSERT INTO morak.shop_ownership (user_id, item_id, price, request_id, created_at)
				VALUES (:userId, :itemId, :price, :requestId, :now)
				""")
				.param("userId", userId)
				.param("itemId", item.id())
				.param("price", item.price())
				.param("requestId", requestId)
				.param("now", nowUtc)
				.update();
	}

	@Override
	public Map<ShopSlot, String> findEquipped(long userId) {
		Map<ShopSlot, String> equipped = new EnumMap<>(ShopSlot.class);
		jdbc.sql("""
				SELECT e.slot, i.code
				FROM morak.shop_equip e JOIN morak.shop_item i ON i.id = e.item_id
				WHERE e.user_id = :userId
				""")
				.param("userId", userId)
				.query(rs -> {
					equipped.put(ShopSlot.valueOf(rs.getString("slot")), rs.getString("code"));
				});
		return equipped;
	}

	@Override
	public void equip(long userId, ShopItem item, LocalDateTime nowUtc) {
		jdbc.sql("""
				INSERT INTO morak.shop_equip (user_id, slot, item_id, updated_at)
				VALUES (:userId, :slot, :itemId, :now)
				ON CONFLICT (user_id, slot) DO UPDATE SET item_id = EXCLUDED.item_id, updated_at = EXCLUDED.updated_at
				""")
				.param("userId", userId)
				.param("slot", item.slot().name())
				.param("itemId", item.id())
				.param("now", nowUtc)
				.update();
	}

	@Override
	public void unequip(long userId, ShopSlot slot) {
		jdbc.sql("DELETE FROM morak.shop_equip WHERE user_id = :userId AND slot = :slot")
				.param("userId", userId)
				.param("slot", slot.name())
				.update();
	}

	private static ShopItem item(ResultSet rs) throws SQLException {
		return new ShopItem(rs.getLong("id"), rs.getString("code"), rs.getString("name"),
				ShopSlot.valueOf(rs.getString("slot")), rs.getLong("price"), rs.getBoolean("on_sale"));
	}
}
