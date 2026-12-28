package com.zonlong.beloong.compat.legendarymonsters;

import com.zonlong.beloong.BeLoongCore;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

@EventBusSubscriber(modid = BeLoongCore.MODID)
public final class ChorusMaskProtection {
    private static final ResourceKey<Item> MASK = ResourceKey.create(Registries.ITEM,
            ResourceLocation.fromNamespaceAndPath("legendary_monsters", "chorus_mask"));
    private static final ResourceKey<MobEffect> INFECTION = ResourceKey.create(Registries.MOB_EFFECT,
            ResourceLocation.fromNamespaceAndPath("legendary_monsters", "chorus_infection"));

    private ChorusMaskProtection() {}

    public static boolean protects(LivingEntity entity) {
        return entity instanceof Player && !entity.level().isClientSide
                && entity.getItemBySlot(EquipmentSlot.HEAD).getItemHolder().is(MASK);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void preventInfection(MobEffectEvent.Applicable event) {
        if (event.getEffectInstance().getEffect().is(INFECTION) && protects(event.getEntity())) {
            event.setResult(MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
        }
    }

    // 先感染后装备或带着效果读档。避免在 tickEffects 的迭代过程中修改效果表。
    @SubscribeEvent
    public static void clearInfection(PlayerTickEvent.Pre event) {
        Player player = event.getEntity();
        if (!player.getActiveEffects().isEmpty() && protects(player)) {
            player.registryAccess().registryOrThrow(Registries.MOB_EFFECT).getHolder(INFECTION)
                    .filter(player::hasEffect).ifPresent(player::removeEffect);
        }
    }
}
