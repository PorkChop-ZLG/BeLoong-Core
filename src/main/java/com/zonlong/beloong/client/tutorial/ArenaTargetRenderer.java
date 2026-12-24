package com.zonlong.beloong.client.tutorial;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.zonlong.beloong.npcstory.ArenaMarkerPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

public final class ArenaTargetRenderer {
    private static final ResourceLocation MARK = ResourceLocation.parse("beloong:textures/gui/arena_target.png");
    private ArenaMarkerPayload active = ArenaMarkerPayload.CLEAR;

    public ArenaTargetRenderer() {
        ArenaMarkerPayload.bind(next -> active = next);
    }

    @SubscribeEvent
    public void disconnect(ClientPlayerNetworkEvent.LoggingOut event) {
        active = ArenaMarkerPayload.CLEAR;
    }

    @SubscribeEvent
    public void draw(RenderLevelStageEvent event) {
        if (active.entity() == -1 || event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.screen != null || mc.options.hideGui) return;
        if (!(mc.level.getEntity(active.entity()) instanceof LivingEntity mob)
                || !mob.getUUID().equals(active.uuid()) || !mob.isAlive()) return;
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        float pulse = (float) Math.sin((mob.tickCount + partial) * 0.14);
        var camera = event.getCamera();
        var pos = mob.getPosition(partial).subtract(camera.getPosition());
        double distance = pos.length();
        float half = (float) Math.clamp(distance * .015, .12, .48);
        var stack = event.getPoseStack();
        stack.pushPose();
        try {
            stack.translate(pos.x, pos.y + mob.getBbHeight() + .28 + half + .065 * pulse, pos.z);
            stack.mulPose(camera.rotation());
            stack.scale(half, -half, half);
            var matrix = stack.last().pose();
            int color = (225 + (int)(28 * pulse)) << 24 | 0xffffff;
            var layer = distance < 10 ? RenderType.textSeeThrough(MARK) : RenderType.text(MARK);
            var buffers = mc.renderBuffers().bufferSource();
            var buffer = buffers.getBuffer(layer);
            corner(buffer, matrix, 0, 0, color);
            corner(buffer, matrix, 0, 1, color);
            corner(buffer, matrix, 1, 1, color);
            corner(buffer, matrix, 1, 0, color);
            buffers.endBatch(layer);
        } finally {
            stack.popPose();
        }
    }

    private static void corner(VertexConsumer buffer, Matrix4f matrix, int u, int v, int color) {
        buffer.addVertex(matrix, u * 2 - 1, v * 2 - 1, 0).setColor(color).setUv(u, v).setLight(LightTexture.FULL_BRIGHT);
    }
}
