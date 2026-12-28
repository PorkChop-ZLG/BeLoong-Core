package com.zonlong.beloong.mixin.legendarymonsters;

import com.zonlong.beloong.compat.legendarymonsters.CriticalStrikeContext;
import net.miauczel.legendary_monsters.event.ForgeEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.Slice;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 2.2.4 的护腿判定紧随巨剑弹反。只替换护腿分支内的判据，不受本击取消或格挡结果影响。 */
@Pseudo
@Mixin(value = ForgeEvents.class, remap = false)
public abstract class LegendaryForgeEventsMixin {
    @Unique
    private static final String LEGGINGS_HURT =
            "onLivingHurt(Lnet/neoforged/neoforge/event/entity/living/LivingIncomingDamageEvent;)V";
    @Unique
    private static final String LEGS =
            "Lnet/minecraft/world/entity/EquipmentSlot;LEGS:Lnet/minecraft/world/entity/EquipmentSlot;";

    @Redirect(method = LEGGINGS_HURT, remap = false, require = 0,
            slice = @Slice(from = @At(value = "FIELD", target = LEGS, remap = false)),
            at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/player/Player;fallDistance:F", remap = false))
    private static float beloong$criticalInsteadOfFall(Player attacker, LivingIncomingDamageEvent event) {
        return attacker instanceof CriticalStrikeContext.Owner owner
                && owner.beloong$consumeCriticalStrike(event.getEntity(), event.getSource()) ? 1F : 0F;
    }

    @Redirect(method = LEGGINGS_HURT, remap = false, require = 0,
            slice = @Slice(from = @At(value = "FIELD", target = LEGS, remap = false)),
            at = @At(value = "INVOKE", remap = false,
                    target = "Lnet/minecraft/world/entity/player/Player;getAttackStrengthScale(F)F"))
    private static float beloong$alreadyCritical(Player attacker, float partialTick) {
        // 已通过 NeoForge 暴击事件，不能再用满蓄力否决。这不会改动真实攻击冷却。
        return 1F;
    }

    @Redirect(method = LEGGINGS_HURT, remap = false, require = 0,
            slice = @Slice(from = @At(value = "FIELD", target = LEGS, remap = false)),
            at = @At(value = "INVOKE", target = "Lnet/minecraft/util/RandomSource;nextInt()I", remap = false))
    private static int beloong$boundedRoll(RandomSource random) {
        return random.nextInt(100);
    }

    // 保留原阈值 25，移除错误的无界整数乘法 nextInt() * 100。
    @ModifyConstant(method = LEGGINGS_HURT, remap = false, require = 0,
            slice = @Slice(from = @At(value = "FIELD", target = LEGS, remap = false)),
            constant = @Constant(intValue = 100))
    private static int beloong$unscaledPercent(int multiplier) {
        return 1;
    }

    @Inject(method = "spikyShieldEvent(Lnet/neoforged/neoforge/event/entity/living/LivingIncomingDamageEvent;)V",
            at = @At("HEAD"), remap = false, require = 0, cancellable = true)
    private static void beloong$deferSpikyShield(LivingIncomingDamageEvent event, CallbackInfo ci) {
        ci.cancel(); // 仅跳过旧监听器，伤害事件仍照常处理。
    }
}
