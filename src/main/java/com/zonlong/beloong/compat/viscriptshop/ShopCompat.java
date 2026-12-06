package com.zonlong.beloong.compat.viscriptshop;

import com.viscriptshop.util.ViScriptShopServerUtil;
import net.minecraft.server.level.ServerPlayer;

/** ViScriptShop 的最小服务端门面：只暴露开店与"店是否存在"，不碰 GUI/网络细节。 */
public final class ShopCompat {
    private ShopCompat() {}

    /** 商店 ID 可解析且存在（含磁盘上的 {@code .shop} 文件）。 */
    public static boolean isShopAvailable(String shopId) {
        try {
            return ViScriptShopServerUtil.getShopInfo(shopId) != null;
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** 以原生入口为玩家打开商店（内部会走我们注入的补货钩子）。 */
    public static void open(ServerPlayer player, String shopId) {
        ViScriptShopServerUtil.serverOpenShop(player, shopId);
    }
}
