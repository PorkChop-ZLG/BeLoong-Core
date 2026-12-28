package com.zonlong.beloong.mixin.legendarymonsters;

import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalDoubleRef;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.zonlong.beloong.compat.legendarymonsters.WeaponUseHolder;
import com.zonlong.beloong.compat.legendarymonsters.WeaponUseState;
import com.zonlong.beloong.compat.legendarymonsters.WeaponUseState.Sword;
import net.miauczel.legendary_monsters.item.custom.SoulGreatSwordItem;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(value = SoulGreatSwordItem.class, remap = false)
public abstract class SoulGreatSwordItemMixin implements WeaponUseState.SwordItem {
    @Unique
    private static final String OWNER = "Lnet/miauczel/legendary_monsters/item/custom/SoulGreatSwordItem;";
    @Unique
    private static final String TICK = "onUseTick(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;I)V";
    @Unique
    private static final String RELEASE = "releaseUsing(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/LivingEntity;I)V";
    @Unique
    private static final String AIM = "calculateEndPos(Lnet/minecraft/world/entity/player/Player;)V";
    @Unique
    private static final String FIRE = "spreadDaggers(Lnet/minecraft/world/entity/player/Player;I)V";
    @Unique
    private static final String RAY = "raytraceEntities(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/level/Level;"
            + "Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Z)"
            + "Lnet/miauczel/legendary_monsters/entity/AnimatedMonster/Projectile/AnnihilationBeamEntity$LaserbeamHitResult;";

    // 本次调用固定拿同一个对象。上游可能在方法内部停止使用，后续读写不能跑到下一次使用。
    @Inject(method = {TICK, RELEASE}, at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private void beloong$use(CallbackInfo ci, @Local(argsOnly = true) LivingEntity user,
                             @Share("use") LocalRef<Sword> use) {
        if (((WeaponUseHolder) user).beloong$activeWeapon(this) instanceof Sword state) {
            use.set(state);
        } else {
            ci.cancel();
        }
    }

    @Redirect(method = {TICK, RELEASE}, at = @At(value = "FIELD", target = OWNER + "timeUsed:I",
            opcode = Opcodes.GETFIELD, remap = false), require = 0, remap = false)
    private int beloong$getTimeUsed(SoulGreatSwordItem item, @Share("use") LocalRef<Sword> use) {
        return use.get().ticks;
    }

    @Redirect(method = {TICK, RELEASE}, at = @At(value = "FIELD", target = OWNER + "timeUsed:I",
            opcode = Opcodes.PUTFIELD, remap = false), require = 0, remap = false)
    private void beloong$setTimeUsed(SoulGreatSwordItem item, int value, @Share("use") LocalRef<Sword> use) {
        use.get().ticks = value;
    }

    @Redirect(method = {TICK, RELEASE}, at = @At(value = "FIELD", target = OWNER + "parrySucced:Z",
            opcode = Opcodes.GETFIELD, remap = false), require = 0, remap = false)
    private boolean beloong$getParrySucced(SoulGreatSwordItem item, @Share("use") LocalRef<Sword> use) {
        return use.get().parried;
    }

    @Redirect(method = {TICK, RELEASE}, at = @At(value = "FIELD", target = OWNER + "parrySucced:Z",
            opcode = Opcodes.PUTFIELD, remap = false), require = 0, remap = false)
    private void beloong$setParrySucced(SoulGreatSwordItem item, boolean value, @Share("use") LocalRef<Sword> use) {
        use.get().parried = value;
    }

    // 每位玩家最近一次蓄力计算的瞄准终点。射线方法已有独立的终点参数。
    @Inject(method = {AIM, FIRE}, at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private void beloong$aim(CallbackInfo ci, @Local(argsOnly = true) Player user,
                             @Share("aim") LocalRef<Sword> aim) {
        if (((WeaponUseHolder) user).beloong$activeWeapon(this) instanceof Sword state) {
            aim.set(state);
        } else {
            ci.cancel();
        }
    }

    @Redirect(method = AIM, at = @At(value = "FIELD", target = OWNER + "endPosX:D",
            opcode = Opcodes.PUTFIELD, remap = false), require = 0, remap = false)
    private void beloong$setEndPosX(SoulGreatSwordItem item, double value, @Share("aim") LocalRef<Sword> aim) {
        aim.get().endX = value;
    }

    @Redirect(method = FIRE, at = @At(value = "FIELD", target = OWNER + "endPosX:D",
            opcode = Opcodes.GETFIELD, remap = false), require = 0, remap = false)
    private double beloong$getEndPosX(SoulGreatSwordItem item, @Share("aim") LocalRef<Sword> aim) {
        return aim.get().endX;
    }

    @Redirect(method = RAY, at = @At(value = "FIELD", target = OWNER + "endPosX:D",
            opcode = Opcodes.GETFIELD, remap = false), require = 0, remap = false)
    private double beloong$rayEndX(SoulGreatSwordItem item, @Local(argsOnly = true, ordinal = 1) Vec3 end) {
        return end.x;
    }

    @Redirect(method = AIM, at = @At(value = "FIELD", target = OWNER + "endPosY:D",
            opcode = Opcodes.PUTFIELD, remap = false), require = 0, remap = false)
    private void beloong$setEndPosY(SoulGreatSwordItem item, double value, @Share("aim") LocalRef<Sword> aim) {
        aim.get().endY = value;
    }

    @Redirect(method = FIRE, at = @At(value = "FIELD", target = OWNER + "endPosY:D",
            opcode = Opcodes.GETFIELD, remap = false), require = 0, remap = false)
    private double beloong$getEndPosY(SoulGreatSwordItem item, @Share("aim") LocalRef<Sword> aim) {
        return aim.get().endY;
    }

    @Redirect(method = RAY, at = @At(value = "FIELD", target = OWNER + "endPosY:D",
            opcode = Opcodes.GETFIELD, remap = false), require = 0, remap = false)
    private double beloong$rayEndY(SoulGreatSwordItem item, @Local(argsOnly = true, ordinal = 1) Vec3 end) {
        return end.y;
    }

    @Redirect(method = AIM, at = @At(value = "FIELD", target = OWNER + "endPosZ:D",
            opcode = Opcodes.PUTFIELD, remap = false), require = 0, remap = false)
    private void beloong$setEndPosZ(SoulGreatSwordItem item, double value, @Share("aim") LocalRef<Sword> aim) {
        aim.get().endZ = value;
    }

    @Redirect(method = FIRE, at = @At(value = "FIELD", target = OWNER + "endPosZ:D",
            opcode = Opcodes.GETFIELD, remap = false), require = 0, remap = false)
    private double beloong$getEndPosZ(SoulGreatSwordItem item, @Share("aim") LocalRef<Sword> aim) {
        return aim.get().endZ;
    }

    @Redirect(method = RAY, at = @At(value = "FIELD", target = OWNER + "endPosZ:D",
            opcode = Opcodes.GETFIELD, remap = false), require = 0, remap = false)
    private double beloong$rayEndZ(SoulGreatSwordItem item, @Local(argsOnly = true, ordinal = 1) Vec3 end) {
        return end.z;
    }

    // 每次射线独立的中间碰撞点，命中方块和未命中两条分支均覆盖。

    @Redirect(method = RAY, at = @At(value = "FIELD", target = OWNER + "collidePosX:D",
            opcode = Opcodes.PUTFIELD, remap = false), require = 0, remap = false)
    private void beloong$setCollidePosX(SoulGreatSwordItem item, double value, @Share("hitX") LocalDoubleRef coordinate) {
        coordinate.set(value);
    }

    @Redirect(method = RAY, at = @At(value = "FIELD", target = OWNER + "collidePosX:D",
            opcode = Opcodes.GETFIELD, remap = false), require = 0, remap = false)
    private double beloong$getCollidePosX(SoulGreatSwordItem item, @Share("hitX") LocalDoubleRef coordinate) {
        return coordinate.get();
    }

    @Redirect(method = RAY, at = @At(value = "FIELD", target = OWNER + "collidePosY:D",
            opcode = Opcodes.PUTFIELD, remap = false), require = 0, remap = false)
    private void beloong$setCollidePosY(SoulGreatSwordItem item, double value, @Share("hitY") LocalDoubleRef coordinate) {
        coordinate.set(value);
    }

    @Redirect(method = RAY, at = @At(value = "FIELD", target = OWNER + "collidePosY:D",
            opcode = Opcodes.GETFIELD, remap = false), require = 0, remap = false)
    private double beloong$getCollidePosY(SoulGreatSwordItem item, @Share("hitY") LocalDoubleRef coordinate) {
        return coordinate.get();
    }

    @Redirect(method = RAY, at = @At(value = "FIELD", target = OWNER + "collidePosZ:D",
            opcode = Opcodes.PUTFIELD, remap = false), require = 0, remap = false)
    private void beloong$setCollidePosZ(SoulGreatSwordItem item, double value, @Share("hitZ") LocalDoubleRef coordinate) {
        coordinate.set(value);
    }

    @Redirect(method = RAY, at = @At(value = "FIELD", target = OWNER + "collidePosZ:D",
            opcode = Opcodes.GETFIELD, remap = false), require = 0, remap = false)
    private double beloong$getCollidePosZ(SoulGreatSwordItem item, @Share("hitZ") LocalDoubleRef coordinate) {
        return coordinate.get();
    }

    @Redirect(method = RAY, at = @At(value = "FIELD", target = OWNER + "blockSide:Lnet/minecraft/core/Direction;",
            opcode = Opcodes.PUTFIELD, remap = false), require = 0, remap = false)
    private void beloong$setBlockSide(SoulGreatSwordItem item, Direction value) {
        // 此版本只写不读，实际命中面已保存在当前射线返回的 BlockHitResult 中。
    }
}
