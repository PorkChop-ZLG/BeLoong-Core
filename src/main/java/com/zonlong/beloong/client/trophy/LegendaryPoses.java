package com.zonlong.beloong.client.trophy;

import net.miauczel.legendary_monsters.entity.AnimatedMonster.Animations.PossessedArmor.PossessedPaladin.PossessedPaladinAnimations4;
import net.miauczel.legendary_monsters.entity.AnimatedMonster.Animations.TheObliterator.TheObliteratorAnimations;
import net.miauczel.legendary_monsters.entity.animations.CloudGolemAnimations;
import net.miauczel.legendary_monsters.entity.client.Model.Cloud_GolemModel;
import net.miauczel.legendary_monsters.entity.client.Model.NewPossessedPaladinModel;
import net.miauczel.legendary_monsters.entity.client.Model.TheObliteratorModel;
import net.minecraft.client.animation.AnimationDefinition;
import net.minecraft.client.animation.KeyframeAnimations;
import net.minecraft.client.model.HierarchicalModel;
import org.joml.Vector3f;

final class LegendaryPoses {
    static void capture(String boss, TrophyMesh mesh) {
        switch (boss) {
            case "cloud_golem" -> idle(mesh, new Cloud_GolemModel<>(Cloud_GolemModel.createBodyLayer().bakeRoot()),
                    CloudGolemAnimations.idle, 1000L);
            case "the_obliterator" -> idle(mesh, new TheObliteratorModel<>(TheObliteratorModel.createBodyLayer().bakeRoot()),
                    TheObliteratorAnimations.idle, 0L);
            case "posessed_paladin" -> {
                var model = new NewPossessedPaladinModel<>(NewPossessedPaladinModel.createBodyLayer().bakeRoot());
                // 待机时攻击状态为 0，盾、双翼、匕首和三叉戟只在各自的攻击状态下显示。
                LayerPoses.hide(model.root(), "shield", "RightWing", "LeftWing", "dagger", "trident");
                // 512² 本体图的头盔羽饰，背面 (32,64) 误采旁边的一小段纹路。
                mesh.skipBodyUv(uv -> uv[0] == 64f / 512 && uv[1] == 64f / 512
                        && uv[4] == 32f / 512 && uv[5] == 90f / 512);
                idle(mesh, model, PossessedPaladinAnimations4.newIdle, 2000L);
            }
        }
    }

    // 从上游第一阶段的 4 秒循环中取静止姿势。构造体保留首帧，另两座选用符文倾斜和披风摆动的关键帧。
    private static void idle(TrophyMesh mesh, HierarchicalModel<?> model, AnimationDefinition animation, long timeMs) {
        KeyframeAnimations.animate(model, animation, timeMs, 1f, new Vector3f());
        LayerPoses.capture(mesh, model.root());
    }
}
