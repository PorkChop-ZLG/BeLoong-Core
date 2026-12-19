package com.zonlong.beloong.client.trophy;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.WardenModel;
import net.minecraft.client.model.WitherBossModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.CubeDeformation;

import java.util.function.Consumer;

final class LayerPoses {
    static PoseStack upright() {
        PoseStack pose = new PoseStack();
        pose.scale(-1, -1, 1);
        return pose;
    }

    static void capture(TrophyMesh mesh, ModelPart root) {
        PoseStack pose = upright();
        mesh.layers(out -> root.render(pose, out, 0, 0));
    }

    static void adjust(ModelPart root, String name, Consumer<ModelPart> pose) {
        root.getAllParts().filter(part -> part.hasChild(name)).forEach(part -> pose.accept(part.getChild(name)));
    }

    static void hide(ModelPart root, String... children) {
        for (String child : children) adjust(root, child, part -> part.visible = false);
    }

    static void vanilla(String boss, TrophyMesh mesh) {
        if (boss.equals("wither")) {
            ModelPart root = WitherBossModel.createBodyLayer(CubeDeformation.NONE).bakeRoot();
            root.getChild("right_head").yRot = .32f;
            root.getChild("left_head").yRot = -.32f;
            capture(mesh, root);
        } else {
            ModelPart root = WardenModel.createBodyLayer().bakeRoot();
            ModelPart body = root.getChild("bone").getChild("body");
            body.getChild("right_arm").zRot = .1f;
            body.getChild("left_arm").zRot = -.1f;
            capture(mesh, root);
        }
    }
}
