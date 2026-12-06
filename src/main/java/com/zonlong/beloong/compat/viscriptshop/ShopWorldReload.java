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
    /** 与 {@code Shop.VERSION} 同步；运行期数据版本低于它才需要迁移。 */
    private static final int RUNTIME_DATA_VERSION = 7;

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
        Path file = root.resolve(shop + SHOP_SUFFIX).normalize();
        if (!file.startsWith(root)) {
            LOGGER.warn("[BeLoong] shop: '{}' resolves outside the shop directory; skipped", shop);
            return;
        }
        if (!Files.isRegularFile(file)) {
            LOGGER.warn("[BeLoong] shop: '{}' not found at {}; keeping the saved definition", shop, file);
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

        ShopInfo parsed;
        try {
            parsed = decode(rootTag);
        } catch (RuntimeException e) {
            LOGGER.warn("[BeLoong] shop: '{}' failed to decode ({}); keeping the saved definition",
                    shop, e.getMessage());
            return;
        }
        if (parsed == null) {
            LOGGER.warn("[BeLoong] shop: '{}' decoded to nothing; keeping the saved definition", shop);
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
        LOGGER.info("[BeLoong] shop: reloaded '{}' from disk ({} categories, reset stocks: {})",
                shop, categoryCount(parsed), reset);
    }

    /**
     * 解码运行时 NBT。
     *
     * <p>{@code Shop} 的类层级实现 {@code IRuntimeFileProject}、{@code CategoryInfo}/{@code MerchantInfo} 实现
     * {@code StageRestricted}，这些接口来自商店 JAR 内嵌的 ViScriptLib —— 编译期拿不到、运行时由 jarjar 提供。
     * 因此解码与遍历只能走反射；注入点本身不需要触达这些类型。
     */
    private static ShopInfo decode(CompoundTag rootTag) {
        Object unwrapped = callStatic(SHOP_CLASS, "unwrapRuntimeTag",
                new Class<?>[]{CompoundTag.class}, rootTag);
        if (!(unwrapped instanceof CompoundTag tag)) {
            return null;
        }
        int version = (Integer) callStatic(SHOP_CLASS, "getRuntimeDataVersion",
                new Class<?>[]{CompoundTag.class, CompoundTag.class}, tag, rootTag);
        Object decoded = callStatic(SHOP_CLASS, "deserializeRuntimeInfo",
                new Class<?>[]{HolderLookup.Provider.class, CompoundTag.class, boolean.class},
                Platform.getFrozenRegistry(), rootTag, version < RUNTIME_DATA_VERSION);
        return (ShopInfo) decoded;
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
