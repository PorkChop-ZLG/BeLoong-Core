package com.zonlong.beloong.compat.viscriptshop;

import com.viscriptshop.ViscriptShop;
import com.viscriptshop.gui.data.ShopSavedData;
import com.viscriptshop.util.ShopHelper;
import com.viscriptshop.util.ViScriptShopServerUtil;
import com.zonlong.beloong.Config;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Map;
import java.util.UUID;

/**
 * 周期补货：在 ViScriptShop 生成本次可见快照之前，按配置的周期清掉对应所有者的库存余量。
 *
 * <p>只清"哪个所有者的哪家店"，不重建商品定义；定义由商店自己的 {@code shop_info} 存档负责。
 * 共享库存按 {@code floorDiv(now, period)} 的窗口推进，个人库存按"完整周期"结算，
 * 因此同一窗口内反复开店不会重复补货，离线跨多个周期也只补一轮。
 */
public final class ShopRefresh {
    private static final Logger LOGGER = LoggerFactory.getLogger("BeLoong");
    private static final long HOUR_MILLIS = 3_600_000L;
    private static final long MAX_HOURS = Long.MAX_VALUE / HOUR_MILLIS;

    private ShopRefresh() {}

    /** 由 {@code ViScriptShopServerUtilMixin} 在快照生成前调用；异常由调用方兜住。 */
    public static void beforeSnapshot(ServerPlayer player, String rawShopId) {
        ShopUnlockManager.syncPlayer(player);
        if (!Config.Shop.autoRefreshEnabled.get()) {
            return;
        }
        long periodMillis = periodMillis(Config.Shop.refreshHours.get());
        if (periodMillis <= 0L) {
            return;
        }
        String shop = normalize(rawShopId);
        if (shop == null) {
            return;
        }
        ShopSavedData store = ViscriptShop.getShopSavedData();
        if (store == null) {
            return;
        }
        ShopRefreshData timers = ShopRefreshData.get(player.serverLevel());
        long now = System.currentTimeMillis();
        if (ViScriptShopServerUtil.isPersonalStockEnabled()) {
            refreshPersonal(store, timers, shop, player.getUUID(), periodMillis, now);
        } else {
            refreshShared(store, timers, shop, periodMillis, now);
        }
    }

    private static void refreshShared(ShopSavedData store, ShopRefreshData timers,
                                      String shop, long periodMillis, long now) {
        long window = Math.floorDiv(now, periodMillis);
        if (!timers.hasShared(shop) || !timers.sharedPeriodMatches(shop, periodMillis)) {
            // 首次见到这家店（或周期被改过）：只记起点，保留当前余量。
            timers.registerShared(shop, periodMillis, window);
            return;
        }
        if (!timers.advanceSharedWindow(shop, window)) {
            return;
        }
        resetStock(store, shop, ShopSavedData.GLOBAL_STOCK_OWNER);
    }

    private static void refreshPersonal(ShopSavedData store, ShopRefreshData timers,
                                        String shop, UUID player, long periodMillis, long now) {
        if (!timers.hasPersonal(shop, player) || !timers.personalPeriodMatches(shop, player, periodMillis)) {
            timers.registerPersonal(shop, player, periodMillis, now);
            return;
        }
        if (!timers.settlePersonal(shop, player, periodMillis, now)) {
            return;
        }
        resetStock(store, shop, player.toString());
    }

    /** 删掉该所有者在店内的余量；库存表的其余所有者保持不变。 */
    private static void resetStock(ShopSavedData store, String shop, String owner) {
        Map<String, Map<String, Integer>> owners = store.merchantStocks.get(shop);
        if (owners == null || owners.remove(owner) == null) {
            return;
        }
        if (owners.isEmpty()) {
            store.merchantStocks.remove(shop);
        }
        store.setDirty();
        LOGGER.debug("[BeLoong] shop: periodic restock applied to '{}' for owner {}", shop, owner);
    }

    private static long periodMillis(double hours) {
        if (!Double.isFinite(hours) || hours <= 0.0D || hours > MAX_HOURS) {
            return 0L;
        }
        // 极小的正数会在 long 截断后变成 0；周期至少 1ms，避免"开着补货却永不触发"。
        return Math.max(1L, (long) (hours * HOUR_MILLIS));
    }

    private static String normalize(String rawShopId) {
        if (rawShopId == null || rawShopId.isBlank()) {
            return null;
        }
        try {
            String id = ShopHelper.normalizeShopLocation(rawShopId);
            return id == null || id.isBlank() ? null : id;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
