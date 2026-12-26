package com.zonlong.beloong.client.tutorial;

import com.lowdragmc.lowdraglib2.gui.holder.ModularUIScreen;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.viscriptshop.gui.ShopUI;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** ViScriptShop 1.2.5fix. Use its real virtual-row identifiers, preserving merchant indices after filtering. */
final class ShopScreenGuide {
    private static final Field LOCATION = locationField();

    // CategoryInfo and MerchantInfo implement a ViScriptLib interface supplied by the jar-in-jar
    // at runtime only. Keep these lookups separate from the compile-time API.
    private static final ClassValue<Map<String,Method>> ACCESSORS = new ClassValue<>() {
        @Override protected Map<String,Method> computeValue(Class<?> type) { return new HashMap<>(); }
    };

    private static Object data(Object source, String name) {
        try {
            Map<String,Method> map = ACCESSORS.get(source.getClass());
            Method accessor = map.get(name);
            if (accessor == null) {
                accessor = source.getClass().getMethod(name);
                map.put(name,accessor);
            }
            return accessor.invoke(source);
        } catch (ReflectiveOperationException ex) {
            throw new IllegalStateException("Missing shop accessor " + name,ex);
        }
    }

    private static Field locationField() {
        try {
            Field f = ShopUI.class.getDeclaredField("shopLocation");
            return f.trySetAccessible() ? f : null;
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            return null;
        }
    }

    static ShopUI shop(Screen screen) {
        if (!(screen instanceof ModularUIScreen modular)
                || !(modular.modularUI.ui.rootElement instanceof ShopUI ui)) return null;
        try {
            if (LOCATION != null) return "beloong".equals(LOCATION.get(ui)) ? ui : null;
        } catch (IllegalAccessException ignored) { }
        List<?> categories = ui.currentShopInfo.getCategoryInfos();
        return categories.stream().anyMatch(c -> "loong_palace_bug".equals(data(c, "getId"))) ? ui : null;
    }

    private static GuideBox bounds(UIElement element) {
        float x = element.getPositionX(), y = element.getPositionY();
        var a = element.getWorldMouse(x, y);
        var b = element.getWorldMouse(x + element.getSizeWidth(), y + element.getSizeHeight());
        return new GuideBox((int)Math.floor(a.x), (int)Math.floor(a.y), (int)Math.ceil(b.x), (int)Math.ceil(b.y));
    }

    private static void collect(UIElement element, Map<String, GuideBox> result, GuideBox clip) {
        if (!element.isVisible() || !element.isDisplayed()) return;
        String id = element.getId();
        if (id != null && id.startsWith("shop_")) {
            var area = bounds(element).clip(clip);
            if (!area.empty()) result.put(id, area);
        }
        for (UIElement child : element.getChildren()) collect(child, result, clip);
    }

    static GuideFrame locate(ShopUI shop, Screen screen, String mode, int wood, int iron) {
        if (mode.equals("shop_done") || mode.equals("sell_done")) return new GuideFrame(mode);
        boolean buy = mode.equals("shop_buy");
        if (!buy && !mode.equals("shop_sell")) return null;
        String target = buy ? "loong_palace_bug" : "loong_palace_sell";
        GuideFrame frame = new GuideFrame(buy ? "select_buy" : "select_sell");
        GuideBox canvas = GuideBox.at(0, 0, screen.width, screen.height);
        Map<String, GuideBox> controls = new HashMap<>();
        collect(shop, controls, canvas);
        List<?> categories = shop.currentShopInfo.getCategoryInfos();
        int index = -1;
        for (int i = 0; i < categories.size(); i++) {
            Object id = data(categories.get(i),"getId");
            if (target.equals(id)) index = i;
            if (buy && "loong_palace_sell".equals(id)) {
                GuideBox sale = controls.get("shop_category_" + i);
                if (sale != null) frame.allow(sale.clip(bounds(shop.categoryView.viewPort)));
            }
        }
        if (index < 0) return frame;
        GuideBox category = controls.get("shop_category_" + index);
        if (category != null) category = category.clip(bounds(shop.categoryView.viewPort));
        frame.allow(category);
        frame.allow(bounds(shop.categoryView.verticalScroller));
        Object selected = shop.getSelectedCategory();
        if (selected == null || !target.equals(data(selected,"getId"))) {
            frame.focus(category);
            boolean selling = selected != null && "loong_palace_sell".equals(data(selected,"getId"));
            frame.strict = buy && !selling && !frame.targets.isEmpty();
            return frame;
        }

        GuideBox viewport = bounds(shop.merchantsView.viewPort).clip(canvas);
        frame.allow(bounds(shop.merchantsView.verticalScroller));
        frame.allow(bounds(shop.shoppingCarView));
        for (String id : List.of("shop_item_search","shop_id_search","shop_search_mode_toggle","shop_currency_layout_toggle",
                "shop_clear_button","shop_stash_button","shop_buy_button","shop_output_target_button")) {
            frame.allow(controls.get(id));
        }
        long cartWood = 0, cartIron = 0, cartShield = 0;
        List<?> merchants = (List<?>)data(selected,"getMerchants");
        for (int i = 0; i < merchants.size(); i++) {
            var entry = merchants.get(i);
            var stack = (ItemStack)data(entry,"getItemResult");
            boolean plank = stack.is(Items.OAK_PLANKS);
            if (buy ? !plank && !stack.is(Items.IRON_INGOT) : !stack.is(Items.SHIELD)) continue;
            if (!((Enum<?>)data(entry,"getTradeType")).name().equals(buy ? "BUY" : "SELL")) continue;
            long quantity = ((Number)data(entry,"getBuyCount")).longValue() * stack.getCount();
            if (!buy) cartShield += quantity;
            else if (plank) cartWood += quantity;
            else cartIron += quantity;
            GuideBox card = controls.getOrDefault("shop_merchant_list_" + i, controls.get("shop_merchant_grid_" + i));
            if (card == null) continue;
            GuideBox visible = card.clip(viewport);
            frame.allow(visible);
            // Keep the quantity editable, but do not direct the player back to a full row
            // when the only missing material is filtered out or below the viewport.
            if (!buy || (plank ? cartWood + wood != 6 : cartIron + iron != 1)) frame.focus(visible);
        }
        boolean over = buy && (cartWood+wood > 6 || cartIron+iron > 1);
        boolean ready = buy ? cartWood+wood == 6 && cartIron+iron == 1 : cartShield == 1;
        var checkout = controls.get("shop_buy_button");
        if (ready && checkout != null) {
            frame.targets.clear();
            frame.focus(checkout);
            frame.arrow = true;
            frame.message = "checkout";
        } else if (over) {
            frame.message = "excess";
            frame.focus(controls.get("shop_clear_button"));
        } else if (frame.targets.isEmpty()) {
            frame.message = buy ? "scroll_buy" : "scroll_sell";
            if (buy && (cartWood > 0 || cartIron > 0)) frame.focus(checkout);
        } else {
            frame.message = buy ? "choose_amount" : "choose_shield";
            if (buy && (cartWood > 0 || cartIron > 0)) frame.focus(checkout);
        }
        // Missing IDs (new shop UI) or a scrolled-away row must never create an invisible input trap.
        frame.strict = buy && !frame.targets.isEmpty() && checkout != null && !viewport.empty();
        return frame;
    }

    private ShopScreenGuide() {}
}
