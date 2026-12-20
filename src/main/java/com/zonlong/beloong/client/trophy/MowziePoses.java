package com.zonlong.beloong.client.trophy;

import com.bobmowzie.mowziesmobs.client.model.entity.ModelFrostmaw;
import com.bobmowzie.mowziesmobs.client.model.entity.ModelWroughtnaut;
import com.bobmowzie.mowziesmobs.client.render.MowzieRenderUtils;
import net.minecraft.client.renderer.LightTexture;

import java.util.List;

final class MowziePoses {
    static void capture(String boss, TrophyMesh mesh) {
        var pose = LayerPoses.upright();
        if (boss.equals("frostmaw")) {
            var model = new ModelFrostmaw<>();
            model.eyeLidLeft.showModel = false;
            model.eyeLidRight.showModel = false;
            model.iceCrystalHand.showModel = false;
            mesh.layers(out -> model.renderToBuffer(pose, out, 0, 0, -1));
            // 苏醒、闭口。保留口部挂点的倾角，将冰晶移到静态胡须前方。
            model.iceCrystalJoint.rotateAngleX = .9f - model.headJoint.rotateAngleX
                    - model.chest.rotateAngleX - model.waist.rotateAngleX - model.root.rotateAngleX;
            model.iceCrystalJoint.rotationPointZ -= 31;
            model.iceCrystal.rotationPointY -= 1;
            model.iceCrystal.setScale(2);
            model.iceCrystal.rotateAngleZ += (float) Math.PI;
            MowzieRenderUtils.matrixStackFromModel(pose, model.iceCrystal);
            TrophyWeapon.captureGround(mesh, pose);
        } else {
            var model = new ModelWroughtnaut<>();
            // 苏醒状态，双臂从建模姿势收回，斧刃转向身前。
            model.shoulderLeft.rotateAngleZ -= .4f;
            model.shoulderRight.rotateAngleZ += .35f;
            model.shoulderLeft.rotateAngleY -= .3f;
            model.shoulderRight.rotateAngleY += .2f;
            model.upperArmLeft.rotateAngleZ += .5f;
            model.upperArmRight.rotateAngleZ += .5f;
            model.upperArmLeft.rotateAngleY -= .5f;
            model.upperArmRight.rotateAngleY += .3f;
            model.lowerArmLeft.rotateAngleZ += 1.5f;
            model.lowerArmRight.rotateAngleZ -= 1.3f;
            model.lowerArmLeft.rotateAngleY += .3f;
            model.lowerArmRight.rotateAngleY += .7f;
            model.handRight.rotateAngleZ += .3f;
            model.handRight.rotateAngleX -= .2f;
            model.handLeftJoint.rotateAngleX += 1.6f;
            model.handLeftJoint.rotateAngleZ -= .5f;
            model.axeHandle.rotateAngleY += .8f;
            model.eyeLeft.showModel = model.eyeRight.showModel = false;
            mesh.capture("body", 0, out -> model.renderToBuffer(pose, out, 0, 0, -1));
            mesh.capture("body", LightTexture.FULL_BRIGHT, out -> {
                for (var eye : List.of(model.eyeLeft, model.eyeRight)) {
                    pose.pushPose();
                    MowzieRenderUtils.matrixStackFromModel(pose, eye.getParent());
                    eye.showModel = true;
                    eye.render(pose, out, 0, 0, -1);
                    pose.popPose();
                }
            });
            // 背剑的父关节和剑柄分别控制插入角度和深度。
            model.swordJoint.rotationPointX += 2;
            model.swordJoint.rotationPointZ -= 3;
            model.swordJoint.rotateAngleY += 1.3f;
            model.swordJoint.rotateAngleX -= .5f;
            model.swordJoint.rotateAngleZ -= .5f;
            model.sword.rotationPointX -= 8;
            model.sword.rotationPointZ -= 5.5f;
            model.sword.rotationPointY -= 5;
            model.sword.setScale(1.7f);
            MowzieRenderUtils.matrixStackFromModel(pose, model.sword);
            TrophyWeapon.captureGround(mesh, pose);
        }
    }
}
