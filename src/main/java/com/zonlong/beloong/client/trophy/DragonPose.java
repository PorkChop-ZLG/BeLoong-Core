package com.zonlong.beloong.client.trophy;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.EnderDragonRenderer;
import net.minecraft.client.renderer.LightTexture;

/** 使用原版龙的几何层。颈尾共用同一个节段，按静态曲线逐节拼接。 */
final class DragonPose {
    static void capture(TrophyMesh mesh) {
        ModelPart root = EnderDragonRenderer.createBodyLayer().bakeRoot();
        PoseStack pose = new PoseStack();
        pose.scale(-1, -1, 1);
        mesh.capture("body", 0, out -> render(root, pose, out));
        mesh.capture("eyes", LightTexture.FULL_BRIGHT, out -> root.getChild("head").render(pose, out, 0, 0));
    }

    private static void render(ModelPart root, PoseStack pose, VertexConsumer out) {
        root.getChild("body").render(pose, out, 0, 0);
        for (int side : new int[]{1, -1}) {
            String prefix = side == 1 ? "left_" : "right_";
            ModelPart wing = root.getChild(prefix + "wing");
            wing.setRotation(.12f, -.27f * side, -.57f * side);
            wing.getChild(prefix + "wing_tip").zRot = .74f * side;
            wing.render(pose, out, 0, 0);
            for (String leg : new String[]{"front_", "hind_"}) {
                ModelPart upper = root.getChild(prefix + leg + "leg");
                ModelPart lower = upper.getChild(prefix + leg + "leg_tip");
                upper.xRot = leg.equals("front_") ? 1.3f : 1f;
                lower.xRot = leg.equals("front_") ? -.5f : .5f;
                lower.getChild(prefix + leg + "foot").xRot = .75f;
                upper.render(pose, out, 0, 0);
            }
        }
        ModelPart spine = root.getChild("neck");
        float x = 0, y = 18, z = -12;
        for (int i = 0; i < 5; i++) {
            spine.setPos(x, y, z);
            spine.setRotation(-.34f + .085f * i, .12f, 0);
            spine.render(pose, out, 0, 0);
            x -= 10 * (float) Math.sin(spine.yRot) * (float) Math.cos(spine.xRot);
            y += 10 * (float) Math.sin(spine.xRot);
            z -= 10 * (float) Math.cos(spine.yRot) * (float) Math.cos(spine.xRot);
        }
        ModelPart head = root.getChild("head");
        head.setPos(x, y, z);
        head.setRotation(.07f, .18f, 0);
        head.getChild("jaw").xRot = .23f;
        head.render(pose, out, 0, 0);
        x = 0;
        y = 10;
        z = 60;
        for (int i = 0; i < 12; i++) {
            spine.setPos(x, y, z);
            spine.setRotation(.16f - .035f * i, (float) Math.PI + .019f * i * i, 0);
            spine.render(pose, out, 0, 0);
            x -= 9.5f * (float) Math.sin(spine.yRot) * (float) Math.cos(spine.xRot);
            y += 9.5f * (float) Math.sin(spine.xRot);
            z -= 9.5f * (float) Math.cos(spine.yRot) * (float) Math.cos(spine.xRot);
        }
    }
}
