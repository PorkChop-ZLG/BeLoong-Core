package com.zonlong.beloong.ability;

import by.dragonsurvivalteam.dragonsurvival.network.magic.SyncStopCast;
import by.dragonsurvivalteam.dragonsurvival.network.syncing.SyncCooldown;
import by.dragonsurvivalteam.dragonsurvival.registry.attachments.MagicData;
import by.dragonsurvivalteam.dragonsurvival.registry.dragon.ability.DragonAbilityInstance;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.Optional;

/**
 * 保留减伤前的正入伤判定，完全吸收也可能打断。DS 停施只通知旁观者，
 * 本人必须先收到停止，再收到服务端冷却，避免客户端释放覆盖倒计时。
 */
public final class LifeHealInterruptHandler {

    @SubscribeEvent
    public void onIncomingDamage(final LivingIncomingDamageEvent event) {
        if (event.isCanceled() || event.getAmount() <= 0) {
            return;
        }

        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }

        MagicData magic = MagicData.getData(player);
        DragonAbilityInstance casting = magic.getCurrentlyCasting();

        if (!LifeHealAbility.isLifeHeal(casting)) {
            return;
        }

        // 前摇尚未 isApplyingEffects，DS 默认松键在此阶段免冷却。仅受击时补足。
        SyncStopCast.handleServer(player, LifeHealAbility.KEY);
        if (!player.hasInfiniteMaterials() && casting.cooldown() == DragonAbilityInstance.NO_COOLDOWN) {
            casting.setCooldown(casting.value().activation().getCooldown(casting.level()));
        }
        PacketDistributor.sendToPlayer(player, new SyncStopCast(player.getId(), Optional.of(LifeHealAbility.KEY)));
        PacketDistributor.sendToPlayer(player, new SyncCooldown(LifeHealAbility.KEY, casting.cooldown()));
    }
}
