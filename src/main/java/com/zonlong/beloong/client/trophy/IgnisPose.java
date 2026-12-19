package com.zonlong.beloong.client.trophy;

import com.github.L_Ender.cataclysm.client.model.entity.Ignis_Model;
import com.mojang.blaze3d.vertex.PoseStack;
import com.google.common.collect.ImmutableList;
import net.minecraft.client.renderer.LightTexture;

/** 持盾阶段。灾变 3.33 的 Ignis_Renderer 固定方块光 15，仍保留面明暗。 */
final class IgnisPose {
    static void capture(TrophyMesh mesh) {
        Ignis_Model model = new Ignis_Model();
        // getAllParts 的公开顺序为根、上身、头、…、左臂关节(6)、左手(10)、右手(16)、右拳(17)。
        // 仅对匹配的骨架调整持盾与握剑姿势，版本不符时沿用上游默认姿态。
        var parts = ImmutableList.copyOf(model.getAllParts());
        if (parts.size() == 23 && parts.get(0) == model.root()
                && parts.get(6).childModels.contains(parts.get(7))
                && parts.get(17).childModels.contains(parts.get(18))) {
            parts.get(6).rotateAngleX -= .50f;
            parts.get(6).rotateAngleY += .25f;
            parts.get(10).rotateAngleX -= .55f;
            parts.get(10).rotateAngleY += .48f;
            parts.get(16).rotateAngleX += .50f;
            parts.get(17).rotateAngleY += .42f;
        }
        PoseStack pose = new PoseStack();
        pose.scale(-1, -1, 1);
        mesh.capture("body", LightTexture.FULL_BLOCK, out -> model.root().render(pose, out, 0, 0));
        mesh.capture("shield", LightTexture.FULL_BLOCK, out -> model.root().render(pose, out, 0, 0));
    }
}
