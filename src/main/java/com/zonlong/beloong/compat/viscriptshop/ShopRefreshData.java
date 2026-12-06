package com.zonlong.beloong.compat.viscriptshop;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 周期补货的计时存档（主世界 {@code beloong_shop_refresh}）。
 *
 * <p>只记录"何时该补货"与"上次按哪个周期结算"；库存本身仍由 ViScriptShop 的
 * {@code shop_info} 存档保存。共享/个人两种库存模式的计时互相独立，切换模式不会误触发补货。
 */
public final class ShopRefreshData extends SavedData {
    private static final String FILE_ID = "beloong_shop_refresh";
    private static final String SHARED_KEY = "shared";
    private static final String PERSONAL_KEY = "personal";
    private static final String SHOP_KEY = "shop";
    private static final String PLAYER_KEY = "player";
    private static final String PERIOD_KEY = "period";
    private static final String WINDOW_KEY = "window";
    private static final String LAST_KEY = "last";

    private static final SavedData.Factory<ShopRefreshData> FACTORY =
            new SavedData.Factory<>(ShopRefreshData::new, ShopRefreshData::load, null);

    /** 共享库存：店 → 已处理的窗口编号（{@code floorDiv(now, period)}）。 */
    private final Map<String, Long> sharedWindow = new HashMap<>();
    /** 共享库存：店 → 结算周期（毫秒）；周期变更时重设窗口。 */
    private final Map<String, Long> sharedPeriodMillis = new HashMap<>();
    /** 个人库存：店 → 玩家 → 上次结算时刻（毫秒）。 */
    private final Map<String, Map<UUID, Long>> personalSettledAt = new HashMap<>();
    /** 个人库存：店 → 玩家 → 结算周期（毫秒）；周期变更时重设起点。 */
    private final Map<String, Map<UUID, Long>> personalPeriodMillis = new HashMap<>();

    private static ShopRefreshData load(CompoundTag tag, HolderLookup.Provider registries) {
        ShopRefreshData data = new ShopRefreshData();
        for (Tag element : tag.getList(SHARED_KEY, Tag.TAG_COMPOUND)) {
            CompoundTag entry = (CompoundTag) element;
            String shop = entry.getString(SHOP_KEY);
            if (!shop.isEmpty() && entry.contains(PERIOD_KEY, Tag.TAG_LONG) && entry.contains(WINDOW_KEY, Tag.TAG_LONG)) {
                data.sharedPeriodMillis.put(shop, entry.getLong(PERIOD_KEY));
                data.sharedWindow.put(shop, entry.getLong(WINDOW_KEY));
            }
        }
        for (Tag element : tag.getList(PERSONAL_KEY, Tag.TAG_COMPOUND)) {
            CompoundTag entry = (CompoundTag) element;
            String shop = entry.getString(SHOP_KEY);
            if (shop.isEmpty() || !entry.hasUUID(PLAYER_KEY)
                    || !entry.contains(PERIOD_KEY, Tag.TAG_LONG) || !entry.contains(LAST_KEY, Tag.TAG_LONG)) {
                continue;
            }
            UUID player = entry.getUUID(PLAYER_KEY);
            data.personalPeriodMillis.computeIfAbsent(shop, ignored -> new HashMap<>())
                    .put(player, entry.getLong(PERIOD_KEY));
            data.personalSettledAt.computeIfAbsent(shop, ignored -> new HashMap<>())
                    .put(player, entry.getLong(LAST_KEY));
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag shared = new ListTag();
        for (Map.Entry<String, Long> entry : sharedPeriodMillis.entrySet()) {
            CompoundTag row = new CompoundTag();
            row.putString(SHOP_KEY, entry.getKey());
            row.putLong(PERIOD_KEY, entry.getValue());
            row.putLong(WINDOW_KEY, sharedWindow.getOrDefault(entry.getKey(), 0L));
            shared.add(row);
        }
        tag.put(SHARED_KEY, shared);

        ListTag personal = new ListTag();
        for (Map.Entry<String, Map<UUID, Long>> byShop : personalPeriodMillis.entrySet()) {
            Map<UUID, Long> settled = personalSettledAt.getOrDefault(byShop.getKey(), Map.of());
            for (Map.Entry<UUID, Long> entry : byShop.getValue().entrySet()) {
                Long last = settled.get(entry.getKey());
                if (last == null) {
                    continue;
                }
                CompoundTag row = new CompoundTag();
                row.putString(SHOP_KEY, byShop.getKey());
                row.putUUID(PLAYER_KEY, entry.getKey());
                row.putLong(PERIOD_KEY, entry.getValue());
                row.putLong(LAST_KEY, last);
                personal.add(row);
            }
        }
        tag.put(PERSONAL_KEY, personal);
        return tag;
    }

    static ShopRefreshData get(ServerLevel anyLevel) {
        return anyLevel.getServer().overworld().getDataStorage().computeIfAbsent(FACTORY, FILE_ID);
    }

    // ---------- 共享库存 ----------

    boolean hasShared(String shop) {
        return sharedPeriodMillis.containsKey(shop);
    }

    boolean sharedPeriodMatches(String shop, long periodMillis) {
        return Long.valueOf(periodMillis).equals(sharedPeriodMillis.get(shop));
    }

    void registerShared(String shop, long periodMillis, long window) {
        sharedPeriodMillis.put(shop, periodMillis);
        sharedWindow.put(shop, window);
        setDirty();
    }

    /** 只有跨入新的窗口才允许清理库存；同一窗口内反复开店不会重复补货。 */
    boolean advanceSharedWindow(String shop, long window) {
        Long previous = sharedWindow.get(shop);
        if (previous != null && window <= previous) {
            return false;
        }
        sharedWindow.put(shop, window);
        setDirty();
        return true;
    }

    // ---------- 个人库存 ----------

    boolean hasPersonal(String shop, UUID player) {
        return personalPeriodMillis.getOrDefault(shop, Map.of()).containsKey(player);
    }

    boolean personalPeriodMatches(String shop, UUID player, long periodMillis) {
        return Long.valueOf(periodMillis).equals(personalPeriodMillis.getOrDefault(shop, Map.of()).get(player));
    }

    void registerPersonal(String shop, UUID player, long periodMillis, long now) {
        personalPeriodMillis.computeIfAbsent(shop, ignored -> new HashMap<>()).put(player, periodMillis);
        personalSettledAt.computeIfAbsent(shop, ignored -> new HashMap<>()).put(player, now);
        setDirty();
    }

    /** 满一个完整周期才返回 true；然后把这个时刻记为新的起点。 */
    boolean settlePersonal(String shop, UUID player, long periodMillis, long now) {
        Map<UUID, Long> settled = personalSettledAt.get(shop);
        if (settled == null) {
            return false;
        }
        Long last = settled.get(player);
        if (last == null || now - last < periodMillis) {
            return false;
        }
        settled.put(player, now);
        setDirty();
        return true;
    }

    /** 启动重置库存时同时丢弃这家店的两种模式计时。 */
    void clearShop(String shop) {
        boolean changed = sharedPeriodMillis.remove(shop) != null;
        changed |= sharedWindow.remove(shop) != null;
        changed |= personalPeriodMillis.remove(shop) != null;
        changed |= personalSettledAt.remove(shop) != null;
        if (changed) {
            setDirty();
        }
    }
}
