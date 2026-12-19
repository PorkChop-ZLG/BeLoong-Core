package com.zonlong.beloong.trophy;

import com.zonlong.beloong.block.TrophyBlock;
import com.zonlong.beloong.item.ModItems;
import com.zonlong.beloong.registry.ModBlocks;
import net.bandit.darkdoppelganger.entity.DarkDoppelgangerEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.registries.DeferredItem;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

public final class BossTrophies {
    public record Trophy(ResourceLocation boss, DeferredItem<BlockItem> item) {}

    private static final Trophy DRAGON = trophy("minecraft:ender_dragon");
    private static final Trophy TYROS = trophy("irons_spellbooks:fire_boss");
    public static final List<Trophy> ALL = List.of(
            DRAGON, trophy("minecraft:wither"), trophy("minecraft:warden"),
            trophy("eternal_starlight:the_gatekeeper"), trophy("eternal_starlight:lunar_monstrosity"),
            trophy("eternal_starlight:starlight_golem"),
            trophy("cataclysm:netherite_monstrosity"), trophy("cataclysm:ender_guardian"),
            trophy("cataclysm:ignis"), trophy("cataclysm:the_harbinger"), trophy("cataclysm:the_leviathan"),
            trophy("cataclysm:ancient_remnant"), trophy("cataclysm:maledictus"), trophy("cataclysm:scylla"),
            trophy("bosses_of_mass_destruction:gauntlet"), trophy("bosses_of_mass_destruction:obsidilith"),
            trophy("bosses_of_mass_destruction:lich", "night_lich"), trophy("bosses_of_mass_destruction:void_blossom"),
            trophy("irons_spellbooks:dead_king"), TYROS,
            trophy("darkdoppelganger:dark_doppelganger"),
            trophy("mowziesmobs:ferrous_wroughtnaut"), trophy("mowziesmobs:frostmaw"),
            trophy("mowziesmobs:sculptor"), trophy("mowziesmobs:umvuthi"),
            trophy("legendary_monsters:cloud_golem"), trophy("legendary_monsters:posessed_paladin"),
            trophy("legendary_monsters:the_obliterator"));
    private static final Map<ResourceLocation, Trophy> BY_BOSS = ALL.stream()
            .collect(Collectors.toUnmodifiableMap(Trophy::boss, Function.identity()));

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
        NeoForge.EVENT_BUS.addListener(BossTrophies::onBossRemoved);
    }

    private static void onDrops(LivingDropsEvent event) {
        var boss = event.getEntity();
        if (!(boss.level() instanceof ServerLevel level)) return;
        Trophy trophy = BY_BOSS.get(BuiltInRegistries.ENTITY_TYPE.getKey(boss.getType()));
        if (trophy == null || trophy == DRAGON || trophy == TYROS || trophy.boss().getNamespace().equals("eternal_starlight")) return;
        if (trophy.boss().getNamespace().equals("darkdoppelganger")
                && boss instanceof DarkDoppelgangerEntity doppelganger && doppelganger.isClone) return;
        event.getDrops().add(drop(level, boss, trophy));
    }

    // 守门人挑战结束后继续存活。永恒星光三个 Boss 均只在上游确认胜利时发放。
    public static void onStarlightVictory(Entity boss) {
        if (!(boss.level() instanceof ServerLevel level)) return;
        Trophy trophy = BY_BOSS.get(BuiltInRegistries.ENTITY_TYPE.getKey(boss.getType()));
        if (trophy != null) level.addFreshEntity(drop(level, boss, trophy));
    }

    // 龙濒死返航，原初受火者绕过普通掉落事件，在死亡演出结束时发放个人奖励。
    // 两者只在最终 KILLED 移除时各发一座，忽略卸载、撤退与超时消失。
    private static void onBossRemoved(EntityLeaveLevelEvent event) {
        if (!(event.getEntity() instanceof LivingEntity boss) || boss.getRemovalReason() != Entity.RemovalReason.KILLED
                || !(event.getLevel() instanceof ServerLevel level)) return;
        Trophy trophy = BY_BOSS.get(BuiltInRegistries.ENTITY_TYPE.getKey(boss.getType()));
        if (trophy == DRAGON || trophy == TYROS) {
            level.addFreshEntity(drop(level, boss, trophy));
        }
    }

    private static ItemEntity drop(ServerLevel level, Entity boss, Trophy trophy) {
        ItemEntity item = new ItemEntity(level, boss.getX(), boss.getY() + 0.5, boss.getZ(),
                new ItemStack(trophy.item().get()));
        item.setDefaultPickUpDelay();
        item.setDeltaMovement(Vec3.ZERO);
        item.setNoGravity(true);
        item.setGlowingTag(true);
        item.setInvulnerable(true);
        return item;
    }
}
