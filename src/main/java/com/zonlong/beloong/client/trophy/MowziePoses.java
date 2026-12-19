package com.zonlong.beloong.client.trophy;

import com.bobmowzie.mowziesmobs.client.model.entity.ModelFrostmaw;
import com.bobmowzie.mowziesmobs.client.model.entity.ModelWroughtnaut;

final class MowziePoses {
    static void capture(String boss, TrophyMesh mesh) {
        var pose = LayerPoses.upright();
        if (boss.equals("frostmaw")) {
            var model = new ModelFrostmaw<>();
            model.eyeLidLeft.showModel = false;
            model.eyeLidRight.showModel = false;
            model.iceCrystalHand.showModel = false;
            mesh.layers(out -> model.renderToBuffer(pose, out, 0, 0, -1));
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
            mesh.layers(out -> model.renderToBuffer(pose, out, 0, 0, -1));
        }
    }
}
