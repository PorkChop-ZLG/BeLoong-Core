package com.zonlong.beloong.mixin.dragonsurvival;

import by.dragonsurvivalteam.dragonsurvival.client.render.ClientDragonRenderer;
import by.dragonsurvivalteam.dragonsurvival.common.entity.DragonEntity;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.mojang.blaze3d.vertex.PoseStack;
import com.zonlong.beloong.client.FirstPersonDragonVisibility;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = ClientDragonRenderer.class, remap = false)
public abstract class ClientDragonRendererMixin {
    // 此处 DS 已处理原版玩家模型、事件取消和滑翔开关。只控制最终的龙身绘制。
    @WrapWithCondition(
            method = "renderDragon",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/entity/EntityRenderer;render(Lnet/minecraft/world/entity/Entity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
                    remap = false),
            remap = false)
    private static boolean beloong$shouldRenderDragon(EntityRenderer<?> renderer, Entity entity,
                                                      float yaw, float partialTick, PoseStack poseStack,
                                                      MultiBufferSource buffers, int light, RenderPlayerEvent.Pre event) {
        return !(entity instanceof DragonEntity dragon)
                || !FirstPersonDragonVisibility.shouldHide(event.getEntity(), dragon);
    }
}
