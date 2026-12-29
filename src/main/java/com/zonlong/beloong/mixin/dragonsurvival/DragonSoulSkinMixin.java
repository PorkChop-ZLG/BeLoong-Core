package com.zonlong.beloong.mixin.dragonsurvival;

import by.dragonsurvivalteam.dragonsurvival.common.capability.DragonStateHandler;
import by.dragonsurvivalteam.dragonsurvival.common.capability.SkinData;
import by.dragonsurvivalteam.dragonsurvival.registry.dragon.body.DragonBody;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.zonlong.beloong.perf.DragonSoulSkin;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = DragonStateHandler.class, remap = false)
public abstract class DragonSoulSkinMixin {
    private static final String READ =
            "deserializeNBT(Lnet/minecraft/core/HolderLookup$Provider;Lnet/minecraft/nbt/CompoundTag;Z)V";

    @WrapOperation(method = "serializeNBT(Lnet/minecraft/core/HolderLookup$Provider;Z)Lnet/minecraft/nbt/CompoundTag;",
            at = @At(value = "INVOKE", remap = false,
                    target = "Lby/dragonsurvivalteam/dragonsurvival/common/capability/SkinData;serializeNBT(Lnet/minecraft/core/HolderLookup$Provider;)Lnet/minecraft/nbt/CompoundTag;"),
            remap = false, require = 1, allow = 1)
    private CompoundTag beloong$storeSkin(SkinData skin, HolderLookup.Provider access,
                                          Operation<CompoundTag> original, @Local(argsOnly = true) boolean soul) {
        var dragon = (DragonStateHandler) (Object) this;
        if (!soul || !dragon.isDragon()) return original.call(skin, access);
        return DragonSoulSkin.outgoing(dragon, access);
    }

    @Inject(method = READ, at = @At("HEAD"), remap = false)
    private void beloong$rememberSkins(HolderLookup.Provider access, CompoundTag tag, boolean soul,
                                       CallbackInfo ci, @Share("recipient") LocalRef<SkinData> recipient) {
        if (soul) recipient.set(((DragonStateHandler) (Object) this).getSkinData());
    }

    @WrapOperation(method = READ, at = @At(value = "INVOKE", remap = false,
            target = "Lby/dragonsurvivalteam/dragonsurvival/common/capability/SkinData;deserializeNBT(Lnet/minecraft/core/HolderLookup$Provider;Lnet/minecraft/nbt/CompoundTag;Lnet/minecraft/core/Holder;)V"),
            remap = false, require = 1, allow = 1)
    private void beloong$restoreSkin(SkinData skin, HolderLookup.Provider access, CompoundTag stored,
                                      Holder<DragonBody> body, Operation<Void> original,
                                      @Share("recipient") LocalRef<SkinData> recipient) {
        var dragon = (DragonStateHandler) (Object) this;
        if (recipient.get() != null && dragon.isDragon()) {
            stored = DragonSoulSkin.prepare(recipient.get(), skin, dragon, stored);
        }
        original.call(skin, access, stored, body);
    }
}
