package com.zonlong.beloong.compat.viscriptshop;

import com.lowdragmc.lowdraglib2.LDLib2;
import com.lowdragmc.lowdraglib2.Platform;
import com.viscriptshop.ViscriptShop;
import com.viscriptshop.gui.data.ShopInfo;
import com.viscriptshop.gui.data.ShopSavedData;
import com.viscriptshop.util.ShopHelper;
import com.viscriptshop.util.ViScriptShopServerUtil;
import com.zonlong.beloong.Config;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 进入存档时从磁盘重读列出的 {@code .shop} 文件。
 *
 * <p>默认保留运行期余量与补货计时（只把"定义"刷新成磁盘版本）；{@code resetStocksOnReload=true}
 * 时改走上游 {@code reloadOpenShop} 语义，余量与计时一起清掉。文件缺失/结构无效只告警，
 * 保留旧定义，不影响其它商店。
 *
 * <p>注意：列入清单的商店以 {@code .shop} 为启动定义来源，存档内编辑器的改动会被覆盖；
 * 需要保留的话把该店移出清单。
 */
public final class ShopWorldReload {
    private static final Logger LOGGER = LoggerFactory.getLogger("BeLoong");
    private static final long MAX_NBT_BYTES = 16L * 1024L * 1024L;
    private static final String SHOP_CLASS = "com.viscriptshop.gui.data.Shop";
    /** 与 {@code Shop.SUFFIX} 同步；上游类引用内嵌 ViScriptLib，不能直接读常量。 */
    private static final String SHOP_SUFFIX = ".shop";
    /** ViScriptShop 1.2.5 用此分隔符拼接分类和商品的库存键。 */
    private static final char STOCK_KEY_SEPARATOR = '\u001F';

    private ShopWorldReload() {}

    public static void onServerStarted(ServerStartedEvent event) {
        if (!Config.Shop.autoReloadOnWorldLoad.get()) {
            return;
        }
        List<? extends String> configured = Config.Shop.reloadShops.get();
        if (configured.isEmpty()) {
            return;
        }
        ShopSavedData store = ViscriptShop.getShopSavedData();
        if (store == null) {
            LOGGER.warn("[BeLoong] shop: upstream shop data is not ready; world reload skipped");
            return;
        }
        MinecraftServer server = event.getServer();
        Set<String> shops = new LinkedHashSet<>();
        for (String raw : configured) {
            String id = normalize(raw);
            if (id == null) {
                LOGGER.warn("[BeLoong] shop: ignoring invalid shop id '{}' in reloadShops", raw);
                continue;
            }
            shops.add(id);
        }
        var migrationSetting = com.viscriptshop.Config.enableLegacyDataMigration;
        boolean migrateLegacy = migrationSetting != null && migrationSetting.get();
        for (String shop : shops) {
            try {
                reloadOne(server, store, shop, migrateLegacy);
            } catch (RuntimeException e) {
                LOGGER.warn("[BeLoong] shop: reload failed for '{}' ({}): {}",
                        shop, e.getClass().getSimpleName(), e.getMessage());
            }
        }
    }

    private static void reloadOne(MinecraftServer server, ShopSavedData store, String shop, boolean migrateLegacy) {
        Path root = LDLib2.getAssetsDir().toPath().resolve(ShopHelper.SHOP_PATH).toAbsolutePath().normalize();
        Path rootReal;
        try {
            rootReal = root.toRealPath();
        } catch (IOException e) {
            LOGGER.warn("[BeLoong] shop: '{}' skipped; shop directory {} is not accessible ({})",
                    shop, root, e.getMessage());
            return;
        }
        Path file = rootReal.resolve(shop + SHOP_SUFFIX);
        if (!Files.isRegularFile(file)) {
            LOGGER.warn("[BeLoong] shop: '{}' not found at {}; keeping the saved definition", shop, file);
            return;
        }
        // 真实路径（跟随符号链接、解析大小写）：必须在店目录内，且文件名/父目录的大小写必须与 ID 完全一致。
        Path real;
        String actualId;
        try {
            real = file.toRealPath();
            if (!real.startsWith(rootReal)) {
                LOGGER.warn("[BeLoong] shop: '{}' resolves outside the shop directory; skipped", shop);
                return;
            }
            String relative = rootReal.relativize(real).toString().replace('\\', '/');
            if (!relative.endsWith(SHOP_SUFFIX)) {
                LOGGER.warn("[BeLoong] shop: '{}' has an unexpected file name; skipped", shop);
                return;
            }
            actualId = relative.substring(0, relative.length() - SHOP_SUFFIX.length());
        } catch (IOException e) {
            LOGGER.warn("[BeLoong] shop: '{}' path could not be resolved ({}); skipped", shop, e.getMessage());
            return;
        }
        if (!actualId.equals(shop)) {
            LOGGER.warn("[BeLoong] shop: '{}' does not match the file's actual id '{}'; skipped", shop, actualId);
            return;
        }

        CompoundTag rootTag;
        try (InputStream in = Files.newInputStream(real)) {
            rootTag = NbtIo.readCompressed(in, NbtAccounter.create(MAX_NBT_BYTES));
        } catch (IOException e) {
            LOGGER.warn("[BeLoong] shop: '{}' could not be read ({}); keeping the saved definition",
                    shop, e.getMessage());
            return;
        } catch (RuntimeException e) {
            LOGGER.warn("[BeLoong] shop: '{}' is not valid compressed NBT ({}); keeping the saved definition",
                    shop, e.getMessage());
            return;
        }

        // Shop 及分类、商品对象的部分类型来自上游 JAR 内嵌的 ViScriptLib，只在运行时可用。
        CompoundTag unwrapped = (CompoundTag) callStatic(SHOP_CLASS, "unwrapRuntimeTag",
                new Class<?>[]{CompoundTag.class}, rootTag);
        int version = (Integer) callStatic(SHOP_CLASS, "getRuntimeDataVersion",
                new Class<?>[]{CompoundTag.class, CompoundTag.class}, rootTag, unwrapped);
        if (version < 1) {
            throw new IllegalArgumentException("invalid shop data version " + version);
        }
        // 1 → 2 是上游将 categoryInfos.payload 和 merchants.payload 改为普通列表的迁移。
        List<CategoryStock> structure = readStructure(unwrapped, migrateLegacy && version == 1);
        ShopInfo parsed = (ShopInfo) callStatic(SHOP_CLASS, "deserializeRuntimeInfo",
                new Class<?>[]{HolderLookup.Provider.class, CompoundTag.class, boolean.class},
                Platform.getFrozenRegistry(), rootTag, migrateLegacy);
        validateDecoded(parsed, structure);

        boolean reset = Config.Shop.resetStocksOnReload.get();
        List<StockClamp> clamps = reset ? List.of() : planStockClamps(store, shop, structure);
        if (reset) {
            ShopRefreshData timers = ShopRefreshData.get(server.overworld());
            ViScriptShopServerUtil.reloadOpenShop(shop);
            timers.clearShop(shop);
        }
        ViScriptShopServerUtil.setShopInfo(shop, parsed);
        for (StockClamp clamp : clamps) {
            store.setMerchantStock(shop, clamp.owner(), clamp.categoryId(), clamp.merchantId(), clamp.limit());
        }
        if (!reset) {
            ShopHelper.clearCache();
        }
        LOGGER.info("[BeLoong] shop: reloaded '{}' from disk ({} categories, version {}, legacy migration enabled: {}, reset stocks: {})",
                shop, structure.size(), version, migrateLegacy, reset);
    }

    private static List<CategoryStock> readStructure(CompoundTag shop, boolean allowLegacyLists) {
        List<CategoryStock> categories = new ArrayList<>();
        Set<String> categoryIds = new HashSet<>();
        for (Tag entry : requireList(shop, "categoryInfos", allowLegacyLists)) {
            if (!(entry instanceof CompoundTag category)) {
                throw new IllegalArgumentException("categoryInfos contains a non-compound entry");
            }
            String categoryId = requireUniqueId(category, categoryIds, "category");
            List<MerchantStock> merchants = new ArrayList<>();
            Set<String> merchantIds = new HashSet<>();
            for (Tag merchantEntry : requireList(category, "merchants", allowLegacyLists)) {
                if (!(merchantEntry instanceof CompoundTag merchant)) {
                    throw new IllegalArgumentException("category '" + categoryId + "' contains a non-compound merchant");
                }
                String merchantId = requireUniqueId(merchant, merchantIds, "merchant in category '" + categoryId + "'");
                if (!merchant.contains("stock", Tag.TAG_INT) || merchant.getInt("stock") < -1) {
                    throw new IllegalArgumentException("invalid stock for merchant '" + categoryId + "/" + merchantId + "'");
                }
                merchants.add(new MerchantStock(merchantId, merchant.getInt("stock")));
            }
            categories.add(new CategoryStock(categoryId, merchants));
        }
        return categories;
    }

    private static String requireUniqueId(CompoundTag entry, Set<String> used, String context) {
        String id = entry.getString("id");
        if (id.isBlank() || id.indexOf(STOCK_KEY_SEPARATOR) >= 0) {
            throw new IllegalArgumentException("missing or invalid " + context + " id");
        }
        if (!used.add(id)) {
            throw new IllegalArgumentException("duplicate " + context + " id: '" + id + "'");
        }
        return id;
    }

    private static ListTag requireList(CompoundTag parent, String key, boolean allowLegacyLists) {
        Tag value = parent.get(key);
        if (allowLegacyLists && value instanceof CompoundTag legacy) {
            value = legacy.get("payload");
        }
        if (value instanceof ListTag list) {
            return list;
        }
        throw new IllegalArgumentException("missing or invalid " + key + " list");
    }

    /** 上游会给缺失字段填默认值，安装前核对库存使用的 ID、数量和上限。 */
    private static void validateDecoded(ShopInfo parsed, List<CategoryStock> expected) {
        if (parsed == null || !(call(parsed, "getCategoryInfos") instanceof List<?> categories)
                || categories.size() != expected.size()) {
            throw new IllegalArgumentException("decoded category count does not match the file");
        }
        for (int categoryIndex = 0; categoryIndex < expected.size(); categoryIndex++) {
            CategoryStock category = expected.get(categoryIndex);
            Object decodedCategory = categories.get(categoryIndex);
            if (!category.id().equals(call(decodedCategory, "getId"))
                    || !(call(decodedCategory, "getMerchants") instanceof List<?> merchants)
                    || merchants.size() != category.merchants().size()) {
                throw new IllegalArgumentException("decoded category or merchant count differs for '" + category.id() + "'");
            }
            for (int merchantIndex = 0; merchantIndex < merchants.size(); merchantIndex++) {
                MerchantStock merchant = category.merchants().get(merchantIndex);
                Object decoded = merchants.get(merchantIndex);
                if (!merchant.id().equals(call(decoded, "getId"))
                        || !Integer.valueOf(merchant.limit()).equals(call(decoded, "getStock"))) {
                    throw new IllegalArgumentException("decoded merchant differs for '" + category.id() + "/" + merchant.id() + "'");
                }
            }
        }
    }

    /** 安装前只读取旧余量并计算封顶项；调高上限时维持旧余量。 */
    private static List<StockClamp> planStockClamps(ShopSavedData store, String shop, List<CategoryStock> categories) {
        Map<String, Map<String, Integer>> owners = store.merchantStocks.get(shop);
        if (owners == null || owners.isEmpty()) {
            return List.of();
        }
        List<StockClamp> clamps = new ArrayList<>();
        for (CategoryStock category : categories) {
            for (MerchantStock merchant : category.merchants()) {
                int limit = merchant.limit();
                if (limit < 0) {
                    continue;
                }
                for (String owner : owners.keySet()) {
                    if (store.getMerchantStock(shop, owner, category.id(), merchant.id(), limit) > limit) {
                        clamps.add(new StockClamp(owner, category.id(), merchant.id(), limit));
                    }
                }
            }
        }
        return clamps;
    }

    private record CategoryStock(String id, List<MerchantStock> merchants) {}
    private record MerchantStock(String id, int limit) {}
    private record StockClamp(String owner, String categoryId, String merchantId, int limit) {}

    private static Object callStatic(String className, String method, Class<?>[] parameterTypes, Object... args) {
        try {
            return Class.forName(className).getMethod(method, parameterTypes).invoke(null, args);
        } catch (ReflectiveOperationException e) {
            Throwable cause = e.getCause() != null ? e.getCause() : e;
            throw new IllegalStateException(cause);
        }
    }

    private static Object call(Object target, String method) {
        try {
            return target.getClass().getMethod(method).invoke(target);
        } catch (ReflectiveOperationException e) {
            Throwable cause = e.getCause() != null ? e.getCause() : e;
            throw new IllegalStateException(cause);
        }
    }

    private static String normalize(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            String id = ShopHelper.normalizeShopLocation(raw);
            return id.startsWith("/") || id.indexOf(':') >= 0 ? null : id;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
