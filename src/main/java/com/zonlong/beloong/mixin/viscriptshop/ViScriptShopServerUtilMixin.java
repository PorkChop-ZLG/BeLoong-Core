package com.zonlong.beloong.mixin.viscriptshop;

import com.viscriptshop.util.ViScriptShopServerUtil;
import com.zonlong.beloong.compat.viscriptshop.ShopRefresh;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 在 ViScriptShop 生成本次可见快照（{@code getPlayerVisibleShopInfo}）之前做周期补货。
 *
 * <p>注入点是四参数 {@code serverOpenShop} 内对该调用的 INVOKE：此时第二个参数已被
 * {@code normalizeShopLocation} 规范化、且商店已确认存在。补货失败只记一条警告，不拦原生开店。
 */
@Mixin(ViScriptShopServerUtil.class)
public abstract class ViScriptShopServerUtilMixin {
    private static final Logger BELOONG_LOGGER = LoggerFactory.getLogger("BeLoong");

    @Inject(
            method = "serverOpenShop(Lnet/minecraft/server/level/ServerPlayer;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/viscriptshop/util/ViScriptShopServerUtil;getPlayerVisibleShopInfo(Lnet/minecraft/server/level/ServerPlayer;Ljava/lang/String;Lcom/viscriptshop/gui/data/ShopInfo;)Lcom/viscriptshop/gui/data/ShopInfo;",
                    remap = false),
            remap = false,
            require = 1)
    private static void beloong$refreshStockBeforeSnapshot(ServerPlayer player, String shopId,
                                                           String arg2, String arg3, CallbackInfo ci) {
        try {
            ShopRefresh.beforeSnapshot(player, shopId);
        } catch (RuntimeException e) {
            BELOONG_LOGGER.warn("[BeLoong] shop: periodic restock failed for '{}' ({}): {}",
                    shopId, e.getClass().getSimpleName(), e.getMessage());
        }
    }
}
