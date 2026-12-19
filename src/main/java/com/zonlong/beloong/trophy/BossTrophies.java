package com.zonlong.beloong.trophy;

import com.zonlong.beloong.block.TrophyBlock;
import com.zonlong.beloong.item.ModItems;
import com.zonlong.beloong.registry.ModBlocks;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.registries.DeferredItem;

import java.util.List;

public final class BossTrophies {
    public record Trophy(ResourceLocation boss, DeferredItem<BlockItem> item) {}

    public static final List<Trophy> ALL = List.of(
            trophy("minecraft:ender_dragon"), trophy("minecraft:wither"), trophy("minecraft:warden"),
            trophy("eternal_starlight:the_gatekeeper"), trophy("eternal_starlight:lunar_monstrosity"),
            trophy("eternal_starlight:starlight_golem"),
            trophy("cataclysm:netherite_monstrosity"), trophy("cataclysm:ender_guardian"),
            trophy("cataclysm:ignis"), trophy("cataclysm:the_harbinger"), trophy("cataclysm:the_leviathan"),
            trophy("cataclysm:ancient_remnant"), trophy("cataclysm:maledictus"), trophy("cataclysm:scylla"),
            trophy("bosses_of_mass_destruction:gauntlet"), trophy("bosses_of_mass_destruction:obsidilith"),
            trophy("bosses_of_mass_destruction:lich", "night_lich"), trophy("bosses_of_mass_destruction:void_blossom"),
            trophy("irons_spellbooks:dead_king"), trophy("irons_spellbooks:fire_boss"),
            trophy("darkdoppelganger:dark_doppelganger"),
            trophy("mowziesmobs:ferrous_wroughtnaut"), trophy("mowziesmobs:frostmaw"),
            trophy("mowziesmobs:sculptor"), trophy("mowziesmobs:umvuthi"),
            trophy("legendary_monsters:cloud_golem"), trophy("legendary_monsters:posessed_paladin"),
            trophy("legendary_monsters:the_obliterator"));

    private BossTrophies() {}

    private static Trophy trophy(String id) {
        return trophy(id, ResourceLocation.parse(id).getPath());
    }

    private static Trophy trophy(String id, String path) {
        ResourceLocation boss = ResourceLocation.parse(id);
        String name = path + "_trophy";
        var block = ModBlocks.BLOCKS.register(name, () -> new TrophyBlock(
                BlockBehaviour.Properties.of().strength(0.3f).noOcclusion()));
        DeferredItem<BlockItem> item = ModItems.Items.register(name, () -> new BlockItem(block.get(),
                new Item.Properties().stacksTo(64).fireResistant()) {
            @Override
            public Component getName(ItemStack stack) {
                return super.getName(stack).copy().withStyle(ChatFormatting.GOLD);
            }
        });
        return new Trophy(boss, item);
    }

    public static void register() {
        // 放在暗夜巫妖的普通战利品浮空修正之后。
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, BossTrophies::onDrops);
    }

    public static boolean isTrophy(ItemEntity drop) {
        return drop.getItem().getItem() instanceof BlockItem item && item.getBlock() instanceof TrophyBlock;
    }

    // 只处理本次死亡已捕获的奖杯，拾取后重丢不继承。
    private static void onDrops(LivingDropsEvent event) {
        for (ItemEntity drop : event.getDrops()) {
            if (!isTrophy(drop)) continue;
            drop.setDeltaMovement(Vec3.ZERO);
            drop.setNoGravity(true);
            drop.setGlowingTag(true);
            drop.setInvulnerable(true);
        }
    }
}
