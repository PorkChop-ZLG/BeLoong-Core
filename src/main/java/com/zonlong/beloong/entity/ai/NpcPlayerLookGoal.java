package com.zonlong.beloong.entity.ai;

import com.zonlong.beloong.cg.CgCompletionHandler;
import com.zonlong.beloong.entity.NpcEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.player.Player;

import java.util.UUID;

/** 无主 NPC 看最近玩家，私有分身只选择主人。 */
public final class NpcPlayerLookGoal extends LookAtPlayerGoal {
    private final NpcEntity npc;

    public NpcPlayerLookGoal(NpcEntity npc, float lookDistance) {
        super(npc, Player.class, lookDistance, 1.0F);
        this.npc = npc;
    }

    @Override
    public boolean canUse() {
        if (CgCompletionHandler.suppressesPlayerLook(this.npc)) {
            return false;
        }
        UUID owner = this.npc.owner();
        if (owner == null) {
            return super.canUse();
        }
        if (!(this.npc.level() instanceof ServerLevel level)) {
            return false;
        }
        ServerPlayer player = level.getServer().getPlayerList().getPlayer(owner);
        if (player == null || player.level() != level || !this.lookAtContext.test(this.npc, player)) {
            return false;
        }
        this.lookAt = player;
        return true;
    }

    @Override
    public boolean canContinueToUse() {
        return this.canKeepLooking() && super.canContinueToUse();
    }

    private boolean canKeepLooking() {
        if (CgCompletionHandler.suppressesPlayerLook(this.npc) || !(this.lookAt instanceof Player player)
                || player.level() != this.npc.level() || !player.isAlive()) {
            return false;
        }
        UUID owner = this.npc.owner();
        if (owner == null) {
            return true;
        }
        return player instanceof ServerPlayer serverPlayer && this.npc.level() instanceof ServerLevel level
                && level.getServer().getPlayerList().getPlayer(owner) == serverPlayer
                && this.lookAtContext.test(this.npc, player);
    }

    @Override
    public void tick() {
        if (!this.canKeepLooking()) {
            this.clearAutomaticLook();
            return;
        }
        // 保留父类的注视时长计数，同时记录这个请求来自自动注视目标。
        super.tick();
        if (this.npc.getLookControl() instanceof NpcLookControl control) {
            control.markAutomaticLook();
        }
    }

    @Override
    public void stop() {
        super.stop();
        this.clearAutomaticLook();
    }

    private void clearAutomaticLook() {
        if (this.npc.getLookControl() instanceof NpcLookControl control) {
            control.clearAutomaticLook();
        }
    }
}
