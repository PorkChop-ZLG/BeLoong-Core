package com.zonlong.beloong.registry;

import by.dragonsurvivalteam.dragonsurvival.network.syncing.SyncCooldown;
import by.dragonsurvivalteam.dragonsurvival.registry.attachments.DSDataAttachments;
import by.dragonsurvivalteam.dragonsurvival.registry.dragon.ability.DragonAbilityInstance;
import com.zonlong.beloong.BeLoongCore;
import com.zonlong.beloong.ability.ExecuteAbility;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** 玩家级截止时间跨龙种、死亡和重登保留。实例冷却仅负责 DS 原生面板。 */
@EventBusSubscriber(modid = BeLoongCore.MODID)
public final class ExecuteCooldown {
    private ExecuteCooldown() {}

    public static boolean isReady(Player player) {
        return remaining(player) == 0;
    }

    public static int remaining(Player player) {
        Long deadline = player.getExistingDataOrNull(ModAttachments.EXECUTE_READY_AT);
        return deadline == null ? 0 : remaining(player, deadline);
    }

    private static int remaining(Player player, long deadline) {
        return (int) Math.clamp(deadline - player.level().getGameTime(), 0L, Integer.MAX_VALUE);
    }

    public static void mark(Player player, int ticks) {
        int duration = Math.max(0, ticks);
        player.setData(ModAttachments.EXECUTE_READY_AT.get(), player.level().getGameTime() + duration);
        var ability = ExecuteAbility.instance(player);
        if (ability != null && player instanceof ServerPlayer serverPlayer) {
            ability.setCooldown(duration);
            PacketDistributor.sendToPlayer(serverPlayer, new SyncCooldown(ExecuteAbility.KEY, duration));
        }
    }

    // 附件只同步给本人。DS 常规递减后再校准，实例重建、暂时缺失或换维度均不必每刻发包。
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void reconcile(PlayerTickEvent.Post event) {
        var player = event.getEntity();
        Long deadline = player.getExistingDataOrNull(ModAttachments.EXECUTE_READY_AT);
        if (deadline == null) return;
        var magic = player.getExistingDataOrNull(DSDataAttachments.MAGIC);
        if (magic == null) return;
        var ability = magic.getAbility(ExecuteAbility.KEY);
        if (ability == null) return;
        int ticks = remaining(player, deadline);
        if (ability.cooldown() != ticks) restore(ability, ticks);
    }

    private static void restore(DragonAbilityInstance ability, int ticks) {
        int level = ability.level();
        // DS 2.0.78 的 setCooldown 以上限钳制。升级后旧截止时间可能超过新上限。
        // setLevel 仅写实例整数，不发包或触发升级。只在超限恢复时借用最高时长。
        if (ticks > ability.value().activation().getCooldown(level)) {
            try {
                ability.setLevel(1);
                ability.setCooldown(ticks);
            } finally {
                ability.setLevel(level);
            }
        } else {
            ability.setCooldown(ticks);
        }
    }
}
