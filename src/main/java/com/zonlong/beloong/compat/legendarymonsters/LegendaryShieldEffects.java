package com.zonlong.beloong.compat.legendarymonsters;

import net.miauczel.legendary_monsters.item.ModItems;
import net.miauczel.legendary_monsters.item.custom.FrostbittenShieldHurtEvent;
import net.miauczel.legendary_monsters.item.custom.ShulkerShieldHurtEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;

/** 仅在传奇怪物存在且当前这面盾实际挡下伤害时调用。 */
public final class LegendaryShieldEffects {
    private static final ThreadLocal<DamageSource> REFLECTION = new ThreadLocal<>();

    private LegendaryShieldEffects() {}

    public static boolean successfulBlock(boolean canceled, boolean blocked, float amount) {
        return !canceled && blocked && amount > 0;
    }

    static boolean reflects(int roll) {
        return roll < 50;
    }

    public static void onBlock(LivingEntity defender, ItemStack shield, DamageSource source) {
        if (shield.is(ModItems.FROSTBITTEN_SHIELD.get())) {
            FrostbittenShieldHurtEvent.execute(defender, source.getEntity());
        } else if (shield.is(ModItems.SHULKER_SHIELD.get())) {
            ShulkerShieldHurtEvent.execute(defender, source.getEntity());
        } else if (shield.is(ModItems.SPIKY_SHIELD.get()) && source.getDirectEntity() instanceof LivingEntity attacker) {
            reflect(defender, attacker, source);
        }
    }

    private static void reflect(LivingEntity defender, LivingEntity attacker, DamageSource source) {
        // 只拦本次尖刺反伤的递归，不影响附魔荆棘或其他独立来源。
        DamageSource previous = REFLECTION.get();
        if (source == previous) {
            return;
        }
        AttributeInstance attack = attacker.getAttribute(Attributes.ATTACK_DAMAGE);
        if (attack == null || !reflects(defender.getRandom().nextInt(100))) {
            return;
        }
        DamageSource thorns = defender.damageSources().thorns(defender);
        REFLECTION.set(thorns);
        try {
            attacker.hurt(thorns, 5F + (float) attack.getValue() * 0.25F);
        } finally {
            if (previous == null) {
                REFLECTION.remove();
            } else {
                REFLECTION.set(previous);
            }
        }
    }
}
