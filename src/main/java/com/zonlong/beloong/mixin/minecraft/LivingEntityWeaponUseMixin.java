package com.zonlong.beloong.mixin.minecraft;

import com.zonlong.beloong.compat.legendarymonsters.WeaponUseHolder;
import com.zonlong.beloong.compat.legendarymonsters.WeaponUseState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import org.jetbrains.annotations.Nullable;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = LivingEntity.class, remap = false)
public abstract class LivingEntityWeaponUseMixin implements WeaponUseHolder {
    @Unique private @Nullable WeaponUseState beloong$weaponUse;

    @Override
    public @Nullable WeaponUseState beloong$activeWeapon(Object weapon) {
        LivingEntity user = (LivingEntity) (Object) this;
        if (beloong$weaponUse == null || user.getUseItem().getItem() != weapon
                || !beloong$weaponUse.matches(weapon, user.getUsedItemHand())) return null;
        return beloong$weaponUse;
    }

    // 只在 NeoForge 同意开始且游戏写入实际使用栈后初始化。合法续用替换栈不会走此处。
    @Inject(method = "startUsingItem(Lnet/minecraft/world/InteractionHand;)V", remap = false,
            at = @At(value = "FIELD", opcode = Opcodes.PUTFIELD, shift = At.Shift.AFTER,
                    target = "Lnet/minecraft/world/entity/LivingEntity;useItemRemaining:I", remap = false))
    private void beloong$startWeapon(InteractionHand hand, CallbackInfo ci) {
        beloong$beginWeapon(hand);
    }

    @Unique
    private void beloong$beginWeapon(InteractionHand hand) {
        LivingEntity user = (LivingEntity) (Object) this;
        Item item = user.getUseItem().getItem();
        beloong$weaponUse = item instanceof WeaponUseState.Weapon
                ? WeaponUseState.start(item, hand, user instanceof Player player && player.getCooldowns().isOnCooldown(item),
                        user.getYRot(), user.getXRot())
                : null;
    }

    // 客户端同步开始或停止会直接改 useItem，不能依赖服务端的调用栈。
    @Inject(method = "onSyncedDataUpdated(Lnet/minecraft/network/syncher/EntityDataAccessor;)V", remap = false,
            at = @At(value = "FIELD", opcode = Opcodes.PUTFIELD, shift = At.Shift.AFTER,
                    target = "Lnet/minecraft/world/entity/LivingEntity;useItem:Lnet/minecraft/world/item/ItemStack;",
                    remap = false))
    private void beloong$syncWeapon(CallbackInfo ci) {
        LivingEntity user = (LivingEntity) (Object) this;
        if (user.getUseItem().isEmpty()) {
            beloong$weaponUse = null;
        } else if (beloong$activeWeapon(user.getUseItem().getItem()) == null) {
            beloong$beginWeapon(user.getUsedItemHand());
        }
    }

    @Inject(method = "stopUsingItem()V", at = @At("RETURN"), remap = false)
    private void beloong$endWeapon(CallbackInfo ci) {
        beloong$weaponUse = null;
    }
}
