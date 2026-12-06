package com.zonlong.beloong.entity.ai;

import com.zonlong.beloong.entity.NpcEntity;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.pathfinder.Path;

public final class NpcGroundPathNavigation extends GroundPathNavigation {

    private final NpcEntity npc;
    private final NpcPathNodePassage passage = new NpcPathNodePassage();

    public NpcGroundPathNavigation(NpcEntity npc, Level level) {
        super(npc, level);
        this.npc = npc;
    }

    public boolean canPlanMovement() {
        return this.canUpdatePath();
    }

    @Override
    protected void followThePath() {
        Path path = this.path;
        int node = path.getNextNodeIndex();
        super.followThePath();
        this.passage.afterFollowing(this.npc, path, node, this.path, this.maxDistanceToWaypoint);
    }

    @Override
    public void stop() {
        super.stop();
        this.hasDelayedRecomputation = false;
        this.passage.reset();
    }
}
