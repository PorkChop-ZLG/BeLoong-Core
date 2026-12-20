package com.zonlong.beloong.client.trophy;

import com.github.L_Ender.cataclysm.client.model.entity.Ancient_Remnant_Rework_Model;
import com.github.L_Ender.cataclysm.client.model.entity.Ender_Guardian_Model;
import com.github.L_Ender.cataclysm.client.model.entity.Maledictus_Model;
import com.github.L_Ender.cataclysm.client.model.entity.Netherite_Monstrosity_Model;
import com.github.L_Ender.cataclysm.client.model.entity.Scylla_Model;
import com.github.L_Ender.cataclysm.client.model.entity.The_Harbinger_Model;
import com.github.L_Ender.cataclysm.client.model.entity.The_Leviathan_Model;
import com.github.L_Ender.cataclysm.client.render.RenderUtils;
import com.google.common.collect.ImmutableList;

final class CataclysmPoses {
    static void capture(String boss, TrophyMesh mesh) {
        var pose = LayerPoses.upright();
        switch (boss) {
            case "netherite_monstrosity" -> LayerPoses.capture(mesh, Netherite_Monstrosity_Model.createBodyLayer().bakeRoot());
            case "ancient_remnant" -> LayerPoses.capture(mesh, Ancient_Remnant_Rework_Model.createBodyLayer().bakeRoot());
            case "maledictus" -> {
                var root = Maledictus_Model.createBodyLayer().bakeRoot();
                LayerPoses.hide(root, "bow", "halberd");
                LayerPoses.adjust(root, "left_wing", wing -> wing.yRot += .48f);
                LayerPoses.adjust(root, "right_wing", wing -> wing.yRot -= .48f);
                LayerPoses.adjust(root, "left_arm", arm -> arm.zRot -= .32f);
                LayerPoses.adjust(root, "right_arm", arm -> arm.zRot += .32f);
                LayerPoses.adjust(root, "right_front_arm", arm -> arm.xRot -= .52f);
                LayerPoses.capture(mesh, root);
            }
            case "scylla" -> {
                var root = Scylla_Model.createBodyLayer().bakeRoot();
                // 保留手中的锚，移除睡眠模型以及投掷时才会出现的锁链和替换锚。
                LayerPoses.hide(root, "anchor2", "chain_main");
                LayerPoses.capture(mesh, root);
            }
            case "ender_guardian" -> {
                var root = new Ender_Guardian_Model().root();
                mesh.layers(out -> root.render(pose, out, 0, 0));
            }
            case "the_harbinger" -> {
                var model = new The_Harbinger_Model();
                mesh.layers(out -> model.root().render(pose, out, 0, 0));
                RenderUtils.matrixStackFromCitadelModel(pose, model.nether_star);
                pose.translate(-.0125f, 0, 0);
                TrophyWeapon.captureGround(mesh, pose);
            }
            case "the_leviathan" -> {
                var model = new The_Leviathan_Model();
                var root = model.root();
                // 灾变 3.33 的腹部、尾根与三节尾部。在链式父子关系匹配时弯曲尾巴。
                var parts = ImmutableList.copyOf(model.getAllParts());
                if (parts.size() > 20 && parts.get(0) == root && parts.get(4).childModels.contains(parts.get(9))
                        && parts.get(9).childModels.contains(parts.get(14)) && parts.get(14).childModels.contains(parts.get(17))
                        && parts.get(17).childModels.contains(parts.get(20))) {
                    parts.get(9).rotateAngleY += .18f;
                    parts.get(14).rotateAngleY += .32f;
                    parts.get(17).rotateAngleY += .4f;
                    parts.get(20).rotateAngleY += .4f;
                }
                mesh.layers(out -> root.render(pose, out, 0, 0));
            }
        }
    }
}
