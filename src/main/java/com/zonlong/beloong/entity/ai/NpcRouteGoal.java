package com.zonlong.beloong.entity.ai;

import com.zonlong.beloong.BeLoongCore;
import com.zonlong.beloong.entity.NpcEntity;
import com.zonlong.beloong.route.NpcRoute;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;

/**
 * Advances the current waypoint and plays the optional ending emote. Only MOVE is reserved,
 * so attack can pause the route while automatic look can still run alongside it.
 */
public class NpcRouteGoal extends Goal {

    /** Data uses block positions, while entity Y is the sole height. */
    private static final double Y_TOLERANCE = 2.0D;
    private static final Set<ResourceLocation> WARNED_MISSING = new HashSet<>();

    private final NpcEntity npc;
    private final Set<Integer> warnedWaypoints = new HashSet<>();
    private NpcRoute assignedRoute;
    private long routeRevision;
    private long moveRevision;
    private int waypointIndex = -1;

    public NpcRouteGoal(NpcEntity npc) {
        this.npc = npc;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE));
    }

    @Override
    public boolean canUse() {
        if (this.npc.isPassenger()) {
            return false;
        }
        NpcRoute route = this.npc.route();
        if (route == null) {
            ResourceLocation name = this.npc.routeName();
            if (name != null && WARNED_MISSING.add(name)) {
                BeLoongCore.LOGGER.warn(
                        "[BeLoong] npc route '{}' is not loaded — NPCs holding it stay suspended"
                                + " until a route with that name exists again", name);
            }
            return false;
        }
        return this.npc.level().dimension().location().equals(route.dimension())
                && this.npc.routeIndex() < route.size();
    }

    @Override
    public boolean canContinueToUse() {
        return this.canUse();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void tick() {
        if (!this.canUse()) {
            this.stop();
            return;
        }
        NpcRoute route = this.npc.route();
        int index = this.npc.routeIndex();
        long assignment = this.npc.routeRevision();
        Vec3 target = route.waypoint(index);
        if (route != this.assignedRoute || assignment != this.routeRevision) {
            this.stop();
            this.warnedWaypoints.clear();
            this.assignedRoute = route;
            this.routeRevision = assignment;
        }

        NpcEntity.MoveResult result = this.npc.moveResult(this.moveRevision);
        if (this.waypointIndex != index || result == NpcEntity.MoveResult.CANCELLED) {
            this.issueWaypoint(index, target);
            return;
        }

        boolean last = index == route.size() - 1;
        boolean arrived = result == NpcEntity.MoveResult.ARRIVED;
        if (!arrived && (last || result != NpcEntity.MoveResult.ACTIVE || !this.withinWaypoint(route, target))) {
            return;
        }
        if (arrived && !this.npc.isFlying() && Math.abs(this.npc.getY() - target.y) > Y_TOLERANCE
                && this.warnedWaypoints.add(index)) {
            BeLoongCore.LOGGER.warn(
                    "[BeLoong] npc '{}' reached route '{}' waypoint {} horizontally, but its Y is {} (waypoint Y: {})",
                    this.npc.getUUID(), this.npc.routeName(), index, this.npc.getY(), target.y);
        }

        this.npc.advanceRouteIndex();
        if (last) {
            route.endEmote().ifPresent(this.npc::setEmote);
        } else {
            int next = this.npc.routeIndex();
            this.issueWaypoint(next, route.waypoint(next));
        }
    }

    private boolean withinWaypoint(NpcRoute route, Vec3 target) {
        Vec3 offset = this.npc.position().subtract(target);
        if (Math.abs(offset.y) > Y_TOLERANCE) {
            return false;
        }
        double radius = Math.max(route.arrivalRadius(), NpcEntity.groundArriveDistance() + 0.5D);
        double distanceSquared = this.npc.isFlying() ? offset.lengthSqr() : offset.horizontalDistanceSqr();
        return distanceSquared <= radius * radius;
    }

    private void issueWaypoint(int index, Vec3 target) {
        this.waypointIndex = index;
        this.moveRevision = this.npc.moveAlongRoute(target);
    }

    /** Keeps the route assignment and stops only the movement this goal actually started. */
    @Override
    public void stop() {
        if (!this.npc.isPassenger()) {
            this.npc.stopRouteMove(this.moveRevision);
        }
        this.assignedRoute = null;
        this.waypointIndex = -1;
    }
}
