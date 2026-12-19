package com.zonlong.beloong.treasure;

import com.zonlong.beloong.network.TreasureSyncPayload.SyncedEntry;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

import java.util.Locale;

@EventBusSubscriber(value = Dist.CLIENT)
public class TreasureTooltipHandler {
    @SubscribeEvent
    public static void onItemTooltip(ItemTooltipEvent event) {
        if (!(event.getItemStack().getItem() instanceof BlockItem item)) return;
        var entries = ClientTreasureCache.INSTANCE.get(item.getBlock());
        for (var entry : entries) appendRule(event, entry, entries.size() > 1);
    }

    private static void appendRule(ItemTooltipEvent event, SyncedEntry entry, boolean dual) {
        var price = Component.literal(String.format(Locale.ROOT, "%.1f", entry.value())).withStyle(ChatFormatting.YELLOW);
        String key = "tooltip.beloong.treasure_value";
        if (dual) key = entry.isDragon() ? "tooltip.beloong.treasure_per_layer" : "tooltip.beloong.treasure_per_block";
        event.getToolTip().add(Component.translatable(key, price).withStyle(ChatFormatting.GOLD));
        if (entry.limit() == Integer.MAX_VALUE) return;

        var quantity = Component.literal(Integer.toString(entry.limit())).withStyle(ChatFormatting.YELLOW);
        var line = entry.tag().map(tag -> {
            var label = Component.translatableWithFallback(Util.makeDescriptionId("tag.block", tag), tag.toString());
            return Component.translatable("tooltip.beloong.treasure_tag_limit", quantity, label);
        }).orElseGet(() -> Component.translatable("tooltip.beloong.treasure_limit", quantity));
        event.getToolTip().add(line.withStyle(ChatFormatting.GOLD));
    }
}
