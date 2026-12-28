package com.zonlong.beloong.mixin.legendarymonsters;

import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.zonlong.beloong.compat.legendarymonsters.WeaponUseHolder;
import com.zonlong.beloong.compat.legendarymonsters.WeaponUseState;
import com.zonlong.beloong.compat.legendarymonsters.WeaponUseState.Scythe;
import net.miauczel.legendary_monsters.item.custom.WitheredScytheItem;
import net.minecraft.world.entity.LivingEntity;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(value = WitheredScytheItem.class, remap = false)
public abstract class WitheredScytheItemMixin implements WeaponUseState.ScytheItem {
    @Unique
    private static final String OWNER = "Lnet/miauczel/legendary_monsters/item/custom/WitheredScytheItem;";
    @Unique
    private static final String TICK = "onUseTick(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;I)V";
    @Unique
    private static final String RELEASE = "releaseUsing(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/LivingEntity;I)V";
    @Unique
    private static final String USE = "use(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/player/Player;"
            + "Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/InteractionResultHolder;";

    // 本次调用固定拿同一个对象。上游可能在方法内部停止使用，后续读写不能跑到下一次使用。
    @Inject(method = {TICK, RELEASE}, at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private void beloong$use(CallbackInfo ci, @Local(argsOnly = true) LivingEntity user,
                             @Share("use") LocalRef<Scythe> use) {
        if (((WeaponUseHolder) user).beloong$activeWeapon(this) instanceof Scythe state) {
            use.set(state);
        } else {
            ci.cancel();
        }
    }

    // 成功启动时已由持有者保存角度和初始倒计时。重复或被拒绝的 use 不能覆盖它们。
    // 释放时由持有者统一丢弃状态，使用物品上的对应字段始终保持构造时的值。

    @Redirect(method = {USE, RELEASE}, at = @At(value = "FIELD", target = OWNER + "initialYRot:Ljava/lang/Float;",
            opcode = Opcodes.PUTFIELD, remap = false), require = 0, remap = false)
    private void beloong$setInitialYRot(WitheredScytheItem item, Float value) {
        // 交由 LivingEntityWeaponUseMixin 管理。
    }

    @Redirect(method = TICK, at = @At(value = "FIELD", target = OWNER + "initialYRot:Ljava/lang/Float;",
            opcode = Opcodes.GETFIELD, remap = false), require = 0, remap = false)
    private Float beloong$getInitialYRot(WitheredScytheItem item, @Share("use") LocalRef<Scythe> use) {
        return use.get().yaw;
    }

    @Redirect(method = {USE, RELEASE}, at = @At(value = "FIELD", target = OWNER + "initialXRot:Ljava/lang/Float;",
            opcode = Opcodes.PUTFIELD, remap = false), require = 0, remap = false)
    private void beloong$setInitialXRot(WitheredScytheItem item, Float value) {
        // 交由 LivingEntityWeaponUseMixin 管理。
    }

    @Redirect(method = TICK, at = @At(value = "FIELD", target = OWNER + "initialXRot:Ljava/lang/Float;",
            opcode = Opcodes.GETFIELD, remap = false), require = 0, remap = false)
    private Float beloong$getInitialXRot(WitheredScytheItem item, @Share("use") LocalRef<Scythe> use) {
        return use.get().pitch;
    }

    @Redirect(method = USE, at = @At(value = "FIELD", target = OWNER + "aTime:I",
            opcode = Opcodes.PUTFIELD, remap = false), require = 0, remap = false)
    private void beloong$initializeTime(WitheredScytheItem item, int value) {
        // 交由 LivingEntityWeaponUseMixin 管理。
    }

    @Redirect(method = TICK, at = @At(value = "FIELD", target = OWNER + "aTime:I",
            opcode = Opcodes.GETFIELD, remap = false), require = 0, remap = false)
    private int beloong$getATime(WitheredScytheItem item, @Share("use") LocalRef<Scythe> use) {
        return use.get().remaining;
    }

    @Redirect(method = TICK, at = @At(value = "FIELD", target = OWNER + "aTime:I",
            opcode = Opcodes.PUTFIELD, remap = false), require = 0, remap = false)
    private void beloong$setATime(WitheredScytheItem item, int value, @Share("use") LocalRef<Scythe> use) {
        use.get().remaining = value;
    }

    @Redirect(method = TICK, at = @At(value = "FIELD", target = OWNER + "hasStartedOnGround:Z",
            opcode = Opcodes.GETFIELD, remap = false), require = 0, remap = false)
    private boolean beloong$getHasStartedOnGround(WitheredScytheItem item, @Share("use") LocalRef<Scythe> use) {
        return use.get().grounded;
    }

    @Redirect(method = TICK, at = @At(value = "FIELD", target = OWNER + "hasStartedOnGround:Z",
            opcode = Opcodes.PUTFIELD, remap = false), require = 0, remap = false)
    private void beloong$setHasStartedOnGround(WitheredScytheItem item, boolean value, @Share("use") LocalRef<Scythe> use) {
        use.get().grounded = value;
    }
}
