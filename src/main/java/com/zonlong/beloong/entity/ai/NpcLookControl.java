package com.zonlong.beloong.entity.ai;

import com.zonlong.beloong.entity.NpcEntity;
import net.minecraft.world.entity.ai.control.LookControl;

/** 让自动注视撤销自己的请求，同时保留战斗等行为提交的请求。 */
public final class NpcLookControl extends LookControl {
    private boolean automaticLook;

    public NpcLookControl(NpcEntity npc) {
        super(npc);
    }

    @Override
    public void setLookAt(double x, double y, double z, float yawSpeed, float pitchSpeed) {
        super.setLookAt(x, y, z, yawSpeed, pitchSpeed);
        this.automaticLook = false;
    }

    void markAutomaticLook() {
        this.automaticLook = true;
    }

    public void clearAutomaticLook() {
        if (this.automaticLook) {
            this.lookAtCooldown = 0;
            this.automaticLook = false;
        }
    }
}
