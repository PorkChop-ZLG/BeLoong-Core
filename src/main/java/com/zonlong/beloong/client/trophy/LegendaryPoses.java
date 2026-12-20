package com.zonlong.beloong.client.trophy;

import net.miauczel.legendary_monsters.entity.client.Model.Cloud_GolemModel;
import net.miauczel.legendary_monsters.entity.client.Model.NewPossessedPaladinModel;
import net.miauczel.legendary_monsters.entity.client.Model.TheObliteratorModel;

final class LegendaryPoses {
    static void capture(String boss, TrophyMesh mesh) {
        switch (boss) {
            case "cloud_golem" -> {
                var root = Cloud_GolemModel.createBodyLayer().bakeRoot();
                LayerPoses.adjust(root, "rightarm", arm -> arm.xRot -= .52f);
                LayerPoses.adjust(root, "left_arm", arm -> arm.xRot -= .22f);
                LayerPoses.capture(mesh, root);
            }
            case "the_obliterator" -> LayerPoses.capture(mesh, TheObliteratorModel.createBodyLayer().bakeRoot());
            case "posessed_paladin" -> {
                var root = NewPossessedPaladinModel.createBodyLayer().bakeRoot();
                LayerPoses.hide(root, "trident", "dagger");
                // 512² 本体图的头盔羽饰，背面 (32,64) 误采旁边的一小段纹路。
                mesh.skipBodyUv(uv -> uv[0] == 64f / 512 && uv[1] == 64f / 512
                        && uv[4] == 32f / 512 && uv[5] == 90f / 512);
                LayerPoses.adjust(root, "RightWing", wing -> wing.yRot = -.91f);
                LayerPoses.adjust(root, "LeftWing", wing -> wing.yRot = .91f);
                LayerPoses.adjust(root, "RightWingEdge", wing -> wing.yRot = .33f);
                LayerPoses.adjust(root, "LeftWingEdge", wing -> wing.yRot = -.33f);
                LayerPoses.capture(mesh, root);
            }
        }
    }
}
