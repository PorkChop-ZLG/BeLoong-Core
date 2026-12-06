package com.zonlong.beloong.entity.ai;

import com.zonlong.beloong.entity.NpcEntity;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.pathfinder.Path;

public final class NpcFlyingPathNavigation extends FlyingPathNavigation {

    private final NpcEntity npc;
    private final NpcPathNodePassage passage = new NpcPathNodePassage();

    public NpcFlyingPathNavigation(NpcEntity npc, Level level) {
        super(npc, level);
        this.npc = npc;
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
