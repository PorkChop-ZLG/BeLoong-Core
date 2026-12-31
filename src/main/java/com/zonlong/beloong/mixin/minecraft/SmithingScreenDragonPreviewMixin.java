package com.zonlong.beloong.mixin.minecraft;

import by.dragonsurvivalteam.dragonsurvival.common.entity.DragonEntity;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.SmithingScreen;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

// 在龙之生存的 @ModifyArg 将盔甲架换成预览龙之后包装绘制调用。
@Mixin(value = SmithingScreen.class, priority = 900, remap = false)
public abstract class SmithingScreenDragonPreviewMixin {
    @WrapOperation(
            method = "renderBg(Lnet/minecraft/client/gui/GuiGraphics;FII)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/screens/inventory/InventoryScreen;renderEntityInInventory(Lnet/minecraft/client/gui/GuiGraphics;FFFLorg/joml/Vector3f;Lorg/joml/Quaternionf;Lorg/joml/Quaternionf;Lnet/minecraft/world/entity/LivingEntity;)V",
                    remap = false),
            remap = false)
    private void beloong$stabilizeDragonPreview(GuiGraphics graphics, float x, float y, float scale,
                                               Vector3f translation, Quaternionf pose, Quaternionf camera,
                                               LivingEntity entity, Operation<Void> original) {
        if (!(entity instanceof DragonEntity dragon)) {
            original.call(graphics, x, y, scale, translation, pose, camera, entity);
            return;
        }

        // 预览龙不随世界更新。让 GeckoLib 在相同的角度间插值，保留动画的实时进度。
        float previousBodyYaw = dragon.yBodyRotO;
        float previousPitch = dragon.xRotO;
        dragon.yBodyRotO = dragon.yBodyRot;
        dragon.xRotO = dragon.getXRot();
        try {
            original.call(graphics, x, y, scale, translation, pose, camera, dragon);
        } finally {
            dragon.yBodyRotO = previousBodyYaw;
            dragon.xRotO = previousPitch;
        }
    }
}
