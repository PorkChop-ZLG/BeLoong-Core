package com.zonlong.beloong.trophy;

import com.zonlong.beloong.block.TrophyBlock;
import com.zonlong.beloong.item.ModItems;
import com.zonlong.beloong.registry.ModBlocks;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.phys.Vec3;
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

    private static final Trophy DRAGON = trophy("minecraft:ender_dragon", 14, 10);
    public static final List<Trophy> ALL = List.of(DRAGON, trophy("cataclysm:ignis", 12, 16),
            trophy("irons_spellbooks:dead_king", 8, 16), trophy("mowziesmobs:sculptor", 10, 15));
    private static final Map<ResourceLocation, Trophy> BY_BOSS = ALL.stream()
            .collect(Collectors.toUnmodifiableMap(Trophy::boss, Function.identity()));

    private BossTrophies() {}

    private static Trophy trophy(String id, int width, int height) {
        ResourceLocation boss = ResourceLocation.parse(id);
        String name = boss.getPath() + "_trophy";
        var block = ModBlocks.BLOCKS.register(name, () -> new TrophyBlock(
                BlockBehaviour.Properties.of().strength(0.3f).noOcclusion(), width, height));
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
        NeoForge.EVENT_BUS.addListener(BossTrophies::onDrops);
        NeoForge.EVENT_BUS.addListener(BossTrophies::onDragonRemoved);
    }

    private static void onDrops(LivingDropsEvent event) {
        var boss = event.getEntity();
        if (!(boss.level() instanceof ServerLevel level)) return;
        Trophy trophy = BY_BOSS.get(BuiltInRegistries.ENTITY_TYPE.getKey(boss.getType()));
        if (trophy != null && trophy != DRAGON) {
            event.getDrops().add(drop(level, boss, trophy));
        }
    }

    // 空中致死时龙会恢复 1 点血返航。仅在最终 KILLED 移除时发放，忽略区块卸载。
    private static void onDragonRemoved(EntityLeaveLevelEvent event) {
        Entity dragon = event.getEntity();
        if (dragon.getType() == EntityType.ENDER_DRAGON && dragon.getRemovalReason() == Entity.RemovalReason.KILLED
                && event.getLevel() instanceof ServerLevel level) {
            level.addFreshEntity(drop(level, dragon, DRAGON));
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
