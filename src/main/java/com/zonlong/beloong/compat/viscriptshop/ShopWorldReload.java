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
    /** 缓存的上游 {@code Config.enableLegacyDataMigration}；{@code null} = 尚未读取。 */
    private static Boolean legacyMigration;

    private ShopWorldReload() {}

    public static void onServerStarted(ServerStartedEvent event) {
        if (!Config.Shop.autoReloadOnWorldLoad.get()) {
            return;
        }
        List<? extends String> configured = Config.Shop.reloadShops.get();
        if (configured.isEmpty()) {
            return;
        }
        if (ViscriptShop.getShopSavedData() == null) {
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
        for (String shop : shops) {
            try {
                reloadOne(server, shop);
            } catch (RuntimeException e) {
                LOGGER.warn("[BeLoong] shop: reload failed for '{}' ({}): {}",
                        shop, e.getClass().getSimpleName(), e.getMessage());
            }
        }
    }

    private static void reloadOne(MinecraftServer server, String shop) {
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
        String actualId;
        try {
            Path real = file.toRealPath();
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
            LOGGER.warn("[BeLoong] shop: '{}' matches the file '{}' only by case (Windows); "
                    + "use the file's actual id; skipped", shop, actualId + SHOP_SUFFIX);
            return;
        }

        CompoundTag rootTag;
        try (InputStream in = Files.newInputStream(file)) {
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

        Object unwrapped = null;
        ShopInfo parsed = null;
        int version = -1;
        try {
            unwrapped = callStatic(SHOP_CLASS, "unwrapRuntimeTag",
                    new Class<?>[]{CompoundTag.class}, rootTag);
            if (unwrapped instanceof CompoundTag tag) {
                // 上游签名是 getRuntimeDataVersion(rootTag, shopTag)，这里两个参数不能反。
                version = (Integer) callStatic(SHOP_CLASS, "getRuntimeDataVersion",
                        new Class<?>[]{CompoundTag.class, CompoundTag.class}, rootTag, tag);
                parsed = decode(tag, rootTag);
            }
        } catch (RuntimeException e) {
            LOGGER.warn("[BeLoong] shop: '{}' failed to decode ({}); keeping the saved definition",
                    shop, e.getMessage());
            return;
        }
        if (!(unwrapped instanceof CompoundTag unwrappedTag) || parsed == null) {
            LOGGER.warn("[BeLoong] shop: '{}' decoded to nothing; keeping the saved definition", shop);
            return;
        }
        String problem = validateDecoded(parsed, unwrappedTag);
        if (problem != null) {
            LOGGER.warn("[BeLoong] shop: '{}' is structurally invalid ({}); keeping the saved definition",
                    shop, problem);
            return;
        }

        boolean reset = Config.Shop.resetStocksOnReload.get();
        if (reset) {
            // 上游语义：删除 shop_info + merchantStocks，并清文件缓存；随后装回磁盘定义。
            ViScriptShopServerUtil.reloadOpenShop(shop);
            ShopRefreshData.get(server.overworld()).clearShop(shop);
        }
        ViScriptShopServerUtil.setShopInfo(shop, parsed);
        ShopHelper.clearCache();
        if (!reset) {
            clampStocks(ViscriptShop.getShopSavedData(), shop, parsed);
        }
        LOGGER.info("[BeLoong] shop: reloaded '{}' from disk ({} categories, version {}, migrated {}, reset stocks: {})",
                shop, categoryCount(parsed), version, shouldMigrateLegacy(), reset);
    }

    /**
     * 检查解码结果与原始 NBT 的结构是否一致可信。
     *
     * <p>上游对缺失键容错：一个空 Compound 会被解码成 0 分类的空 {@code ShopInfo}，若直接安装就会
     * 覆盖存档里的旧定义。这里要求"0 分类"必须由显式的 {@code categoryInfos} 空列表表达；
     * 非空店只做逐项结构校验（id 非空、stock 合法），避免误伤旧格式/迁移后的文件。
     *
     * @return {@code null} 表示通过；否则是给日志的一句话原因
     */
    private static String validateDecoded(ShopInfo parsed, CompoundTag unwrapped) {
        List<?> categories;
        try {
            Object value = call(parsed, "getCategoryInfos");
            if (!(value instanceof List<?> list)) {
                return "category list is missing";
            }
            categories = list;
        } catch (RuntimeException e) {
            return "category list is not readable (" + e.getMessage() + ")";
        }
        if (!unwrapped.contains("categoryInfos", Tag.TAG_LIST)) {
            if (unwrapped.contains("categoryInfos")) {
                return "categoryInfos is not a list";
            }
            if (categories.isEmpty()) {
                return "no category list and no categories";
            }
        }
        for (Object category : categories) {
            String categoryId;
            List<?> merchants;
            try {
                Object id = call(category, "getId");
                if (!(id instanceof String text) || text.isBlank()) {
                    return "category id is blank";
                }
                categoryId = text;
                Object value = call(category, "getMerchants");
                if (!(value instanceof List<?> list)) {
                    return "category '" + categoryId + "' has no merchant list";
                }
                merchants = list;
            } catch (RuntimeException e) {
                return "category is not readable (" + e.getMessage() + ")";
            }
            for (Object merchant : merchants) {
                try {
                    Object id = call(merchant, "getId");
                    Object stock = call(merchant, "getStock");
                    if (!(id instanceof String text) || text.isBlank()) {
                        return "merchant id is blank in category '" + categoryId + "'";
                    }
                    if (!(stock instanceof Integer value) || value < -1) {
                        return "merchant '" + id + "' has an invalid stock value";
                    }
                } catch (RuntimeException e) {
                    return "merchant is not readable (" + e.getMessage() + ")";
                }
            }
        }
        return null;
    }

    /**
     * 解码运行时 NBT。
     *
     * <p>{@code Shop} 的类层级实现 {@code IRuntimeFileProject}、{@code CategoryInfo}/{@code MerchantInfo} 实现
     * {@code StageRestricted}，这些接口来自商店 JAR 内嵌的 ViScriptLib —— 编译期拿不到、运行时由 jarjar 提供。
     * 因此解码与遍历只能走反射；注入点本身不需要触达这些类型。
     */
    private static ShopInfo decode(CompoundTag unwrapped, CompoundTag rootTag) {
        Object decoded = callStatic(SHOP_CLASS, "deserializeRuntimeInfo",
                new Class<?>[]{HolderLookup.Provider.class, CompoundTag.class, boolean.class},
                Platform.getFrozenRegistry(), unwrapped, shouldMigrateLegacy());
        return (ShopInfo) decoded;
    }

    /**
     * 是否允许旧数据迁移。
     *
     * <p>上游 {@code ShopHelper.loadShop} 取的是 {@code Config.enableLegacyDataMigration}（整合包实测为 false），
     * 而 1.2.5 的 {@code Shop.VERSION} 与文件版本号并不对应这个开关，不能用版本推断。
     */
    private static boolean shouldMigrateLegacy() {
        Boolean cached = legacyMigration;
        if (cached != null) {
            return cached;
        }
        try {
            Class<?> configClass = Class.forName("com.viscriptshop.Config");
            Object value = configClass.getField("enableLegacyDataMigration").get(null);
            Object enabled = value.getClass().getMethod("get").invoke(value);
            cached = enabled instanceof Boolean bool && bool;
        } catch (ReflectiveOperationException | RuntimeException e) {
            LOGGER.warn("[BeLoong] shop: cannot read upstream enableLegacyDataMigration ({}); "
                    + "legacy data migration stays disabled", e.getMessage());
            cached = false;
        }
        legacyMigration = cached;
        return cached;
    }

    /** 定义里的新上限低于旧余额时封顶；调高则保留旧余额（不额外补货）。 */
    private static void clampStocks(ShopSavedData store, String shop, ShopInfo parsed) {
        Map<String, Map<String, Integer>> owners = store.merchantStocks.get(shop);
        if (owners == null || owners.isEmpty()) {
            return;
        }
        for (String owner : new ArrayList<>(owners.keySet())) {
            for (Object category : (List<?>) call(parsed, "getCategoryInfos")) {
                String categoryId = (String) call(category, "getId");
                for (Object merchant : (List<?>) call(category, "getMerchants")) {
                    int limit = (Integer) call(merchant, "getStock");
                    if (limit < 0) {
                        continue;
                    }
                    String merchantId = (String) call(merchant, "getId");
                    int current = store.getMerchantStock(shop, owner, categoryId, merchantId, limit);
                    if (current > limit) {
                        store.setMerchantStock(shop, owner, categoryId, merchantId, limit);
                    }
                }
            }
        }
    }

    private static int categoryCount(ShopInfo info) {
        Object categories = call(info, "getCategoryInfos");
        return categories instanceof List<?> list ? list.size() : 0;
    }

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
            return id == null || id.isBlank() ? null : id;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
