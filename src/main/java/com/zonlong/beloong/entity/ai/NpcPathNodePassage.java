package com.zonlong.beloong.entity.ai;

import com.zonlong.beloong.entity.NpcEntity;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** Supplements the point-in-range check only for the node issued by this path on the previous tick. */
final class NpcPathNodePassage {

    @Nullable
    private Path issuedPath;
    private int issuedNode;

    void afterFollowing(NpcEntity npc, Path before, int node, @Nullable Path after, double tolerance) {
        if (after == before && after == this.issuedPath && !after.isDone()
                && node == this.issuedNode && after.getNextNodeIndex() == node) {
            Vec3 from = npc.previousMovementPosition();
            if (from != null && crossesNode(from, npc.position(), after.getNextEntityPos(npc), tolerance)) {
                after.advance();
            }
        }
        this.issuedPath = after;
        this.issuedNode = after == null ? -1 : after.getNextNodeIndex();
    }

    void reset() {
        this.issuedPath = null;
    }

    static boolean crossesNode(Vec3 from, Vec3 to, Vec3 node, double tolerance) {
        // Match the vanilla X/Z window and its strict one-block height limit.
        double height = 1.0D - 1.0E-6D;
        AABB reach = new AABB(node.x - tolerance, node.y - height, node.z - tolerance,
                node.x + tolerance, node.y + height, node.z + tolerance);
        return reach.contains(from) || reach.clip(from, to).isPresent();
    }
}
