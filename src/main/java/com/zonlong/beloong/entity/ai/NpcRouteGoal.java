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

    private static final Set<ResourceLocation> WARNED_MISSING = new HashSet<>();

    private final NpcEntity npc;
    private final Set<Integer> warnedStalledWaypoints = new HashSet<>();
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
            this.warnedStalledWaypoints.clear();
            this.assignedRoute = route;
            this.routeRevision = assignment;
        }

        NpcEntity.MoveResult result = this.npc.moveResult(this.moveRevision);
        if (this.waypointIndex != index || result == NpcEntity.MoveResult.CANCELLED
                || result == NpcEntity.MoveResult.FAILED) {
            this.issueWaypoint(index, target);
            return;
        }
        boolean last = index == route.size() - 1;
        if (this.npc.isRouteMoveStalled(this.moveRevision)) {
            // 终点块若被装饰微挡导致无法进精确中心，但实体已停稳在 arrival_radius 与高度容差内，
            // 仍视为正常抵达并触发终点表情；其余情况每路点只打一次 WARN 并保持低频重试，不清路线。
            if (last && this.withinWaypoint(route, target)) {
                this.npc.stopRouteMove(this.moveRevision);
                this.npc.advanceRouteIndex();
                route.endEmote().ifPresent(this.npc::setEmote);
                return;
            }
            if (this.warnedStalledWaypoints.add(index)) {
                BeLoongCore.LOGGER.warn(
                        "[BeLoong] npc '{}' is stalled on route '{}' toward waypoint {} at {} - continuing low-frequency retry",
                        this.npc.getUUID(), this.npc.routeName(), index + 1, target);
            }
        }

        boolean arrived = result == NpcEntity.MoveResult.ARRIVED;
        if (!arrived && (last || !this.withinWaypoint(route, target))) {
            return;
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
        if (Math.abs(offset.y) > NpcEntity.ROUTE_WAYPOINT_Y_TOLERANCE) {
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
