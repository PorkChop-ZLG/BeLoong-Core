package com.zonlong.beloong.mixin.legendarymonsters;

import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.zonlong.beloong.compat.legendarymonsters.WeaponUseHolder;
import com.zonlong.beloong.compat.legendarymonsters.WeaponUseState.Sword;
import net.miauczel.legendary_monsters.event.ForgeEvents;
import net.miauczel.legendary_monsters.item.custom.SoulGreatSwordItem;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** 弹反中会递归触发伤害事件，成功标记写回本次判定的受击者，不能污染新的使用。 */
@Pseudo
@Mixin(value = ForgeEvents.class, remap = false)
public abstract class SwordParryEventsMixin {
    @Unique
    private static final String HURT = "onLivingHurt(Lnet/neoforged/neoforge/event/entity/living/LivingIncomingDamageEvent;)V";
    @Unique
    private static final String SWORD = "Lnet/miauczel/legendary_monsters/item/custom/SoulGreatSwordItem;";

    @Redirect(method = HURT, at = @At(value = "FIELD", target = SWORD + "timeUsed:I",
            opcode = Opcodes.GETFIELD, remap = false), require = 0, remap = false)
    private static int beloong$parryTicks(SoulGreatSwordItem item, LivingIncomingDamageEvent event,
                                          @Share("parry") LocalRef<Sword> parry) {
        if (((WeaponUseHolder) event.getEntity()).beloong$activeWeapon(item) instanceof Sword sword) {
            parry.set(sword);
            return sword.ticks;
        }
        return Integer.MAX_VALUE; // 无使用状态，已超过弹反窗口
    }

    @Redirect(method = HURT, at = @At(value = "FIELD", target = SWORD + "parrySucced:Z",
            opcode = Opcodes.PUTFIELD, remap = false), require = 0, remap = false)
    private static void beloong$parrySuccess(SoulGreatSwordItem item, boolean value,
                                             @Share("parry") LocalRef<Sword> parry) {
        if (parry.get() != null) parry.get().parried = value;
    }
}
