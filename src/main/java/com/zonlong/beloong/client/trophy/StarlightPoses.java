package com.zonlong.beloong.client.trophy;

import cn.leolezury.eternalstarlight.common.client.model.entity.LunarMonstrosityModel;
import cn.leolezury.eternalstarlight.common.client.model.entity.StarlightGolemModel;
import cn.leolezury.eternalstarlight.common.client.model.entity.TheGatekeeperModel;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;

final class StarlightPoses {
    static void capture(String boss, TrophyMesh mesh) {
        switch (boss) {
            case "lunar_monstrosity" -> LayerPoses.capture(mesh, LunarMonstrosityModel.createBodyLayer().bakeRoot());
            case "starlight_golem" -> LayerPoses.capture(mesh, StarlightGolemModel.createBodyLayer().bakeRoot());
            case "the_gatekeeper" -> {
                ModelPart root = gatekeeper(false);
                ModelPart coat = gatekeeper(true);
                var pose = LayerPoses.upright();
                mesh.capture("body", 0, out -> root.render(pose, out, 0, 0));
                mesh.capture("layer", 0, out -> coat.render(pose, out, 0, 0));
                var part = root;
                part.translateAndRotate(pose);
                for (String child : new String[]{"root", "body", "right_arm", "right_hand"}) {
                    part = part.getChild(child);
                    part.translateAndRotate(pose);
                }
                // 物品贴图从左下剑柄指向右上剑尖。先旋平对角线，再指向模型正前方（-Z）。
                var grip = pose.last().pose().transformPosition(new Vector3f());
                TrophyWeapon.capture(mesh, grip, .2f, 1f, (float) Math.PI / 2, -(float) Math.PI / 4);
            }
        }
    }

    private static ModelPart gatekeeper(boolean overlay) {
        var root = TheGatekeeperModel.createBodyLayer(false, overlay ? .25f : 0).bakeRoot();
        var body = root.getChild("root").getChild("body");
        body.getChild("right_arm").setRotation(-.52f, 0, .16f);
        body.getChild("left_arm").setRotation(.12f, 0, -.14f);
        return root;
    }
}
