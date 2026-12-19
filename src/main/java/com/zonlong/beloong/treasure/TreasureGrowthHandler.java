package com.zonlong.beloong.treasure;

import by.dragonsurvivalteam.dragonsurvival.common.capability.DragonStateProvider;
import by.dragonsurvivalteam.dragonsurvival.registry.attachments.TreasureRestData;
import com.zonlong.beloong.network.TreasureRangePayload;
import com.zonlong.beloong.registry.ModMobEffects;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

@EventBusSubscriber
public final class TreasureGrowthHandler {
    private static final int INTERVAL = 20, DURATION = 40;
    private static final Map<ServerPlayer, Rest> RESTS = new HashMap<>();

    private static final class Rest {
        int nextScan;
        TreasureRangePayload range;
        MobEffectInstance supplied;
        int amplifier;

        void updateEffect(ServerPlayer player, int level) {
            var type = ModMobEffects.GROWTH_ACCELERATION;
            var active = player.getEffect(type);
            // 原版不会立即用弱效果替换强效果。只撤销仍由本次休息提供的实例。
            if (active != null && active == supplied && active.getAmplifier() == amplifier
                    && !active.isInfiniteDuration() && active.getDuration() <= DURATION && level - 1 < amplifier) {
                player.removeEffect(type);
                active = player.getEffect(type);
            }
            if (level == 0) {
                supplied = null;
                return;
            }
            int desired = level - 1;
            if (active != null && active != supplied && active.getAmplifier() >= desired) return;
            if (player.addEffect(new MobEffectInstance(type, DURATION, desired, false, true, true))) {
                supplied = player.getEffect(type);
                amplifier = desired;
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void tick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        var rest = RESTS.get(player);
        if (!player.isAlive() || !DragonStateProvider.isDragon(player) || !TreasureRestData.getData(player).isResting()) {
            if (rest == null) return;
            if (rest.range != null) {
                PacketDistributor.sendToPlayer(player, new TreasureRangePayload(BlockPos.ZERO, 0));
                rest.range = null;
            }
            // 离开后自然过期，短时间内再次休息仍能识别上次提供的效果。
            if (rest.supplied == null || player.getEffect(ModMobEffects.GROWTH_ACCELERATION) != rest.supplied) {
                RESTS.remove(player);
            }
            return;
        }
        if (rest == null) {
            rest = new Rest();
            RESTS.put(player, rest);
        }
        if (rest.range != null && player.tickCount < rest.nextScan) return;
        rest.nextScan = player.tickCount + INTERVAL;
        var dragon = DragonStateProvider.getData(player);
        int radius = TreasureRangeLoader.INSTANCE.radius(dragon.species(), dragon.getGrowth());
        BlockPos center = player.blockPosition();
        var current = new TreasureRangePayload(center, radius);
        if (!current.equals(rest.range)) {
            PacketDistributor.sendToPlayer(player, current);
            rest.range = current;
        }
        var progress = TreasureProgress.of(TreasureValueCalculator.calculateWeightedValue(player.serverLevel(), center, radius));
        rest.updateEffect(player, progress.level());
        player.displayClientMessage(message(progress), true);
    }

    static Component message(TreasureProgress progress) {
        var next = progress.level() == TreasureProgress.MAX_LEVEL
                ? Component.translatable("title.beloong.treasure_max").withStyle(ChatFormatting.GOLD)
                : Component.translatable("title.beloong.treasure_next", decimal(progress.remaining())).withStyle(ChatFormatting.YELLOW);
        return Component.translatable("title.beloong.treasure_value", decimal(progress.value())).withStyle(ChatFormatting.GOLD)
                .append("  ").append(Component.translatable("title.beloong.growth_multiplier", decimal(1.0 + progress.level()) + "x")
                        .withStyle(ChatFormatting.GREEN)).append("  ").append(next);
    }

    private static String decimal(Number value) {
        return String.format(Locale.ROOT, "%.1f", value);
    }

    @SubscribeEvent
    public static void stopped(ServerStoppedEvent event) {
        RESTS.clear();
    }

    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        RESTS.remove(event.getEntity());
    }

    @SubscribeEvent
    public static void clone(PlayerEvent.Clone event) {
        RESTS.remove(event.getOriginal());
    }

    @SubscribeEvent
    public static void changeDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        RESTS.remove(event.getEntity());
    }
}
