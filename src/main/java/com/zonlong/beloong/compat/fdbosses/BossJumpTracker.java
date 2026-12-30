package com.zonlong.beloong.compat.fdbosses;

import by.dragonsurvivalteam.dragonsurvival.common.capability.DragonStateProvider;
import by.dragonsurvivalteam.dragonsurvival.server.handlers.ServerFlightHandler;
import com.finderfeed.fdbosses.BossTargetFinder;
import com.finderfeed.fdbosses.content.entities.geburah.GeburahEntity;
import com.finderfeed.fdbosses.content.entities.malkuth_boss.MalkuthEntity;
import com.finderfeed.fdbosses.content.entities.malkuth_boss.malkuth_boss_spawner.MalkuthBossSpawner;
import com.finderfeed.fdbosses.init.BossEffects;
import com.finderfeed.fdlib.util.math.FDMathUtil;
import com.zonlong.beloong.BeLoongCore;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.EntityTeleportEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

@EventBusSubscriber(modid = BeLoongCore.MODID)
public final class BossJumpTracker {
    // 仅服务端线程访问。键按玩家实体区分重生，不保留世界、玩家或 BOSS 引用。
    private static final Map<ServerPlayer, BossJumpTracker> ACTIVE = new WeakHashMap<>();
    private final ResourceKey<Level> dimension;
    private final boolean dragon;
    private final JumpArc arc;
    private final double ground;
    private final int geburah, spawner;
    private Vec3 last;

    private BossJumpTracker(ServerPlayer p, double speed, boolean forced) {
        dimension = p.level().dimension();
        dragon = DragonStateProvider.isDragon(p);
        ground = p.getY();
        last = p.position();
        arc = new JumpArc(p.level().getGameTime(), ground, speed, p.getGravity(), forced);
        geburah = p.hasEffect(BossEffects.SINNER) ? firstId(geburahAt(p, ground)) : -1;
        spawner = p.hasEffect(BossEffects.MARK_OF_A_KNIGHT) ? firstId(spawnersAt(p, ground)) : -1;
    }

    private static int firstId(List<? extends Entity> found) {
        return found.isEmpty() ? -1 : found.getFirst().getId();
    }

    private static boolean invalid(ServerPlayer p) {
        return !p.isAlive() || p.isCreative() || p.isSpectator() || p.isPassenger()
                || p.isNoGravity() || p.getGravity() <= 0 || p.hasEffect(MobEffects.LEVITATION)
                || p.getAbilities().flying || p.isFallFlying()
                || (DragonStateProvider.isDragon(p) && ServerFlightHandler.isFlying(p));
    }

    private static boolean supported(ServerPlayer p) {
        // 仅看脚底薄片。noCollision 同时包含可站立的实体平台。
        var box = p.getBoundingBox();
        return p.onGround() && !p.level().noCollision(p, box.setMaxY(box.minY + .01).deflate(.001, 0, .001).move(0, -.02, 0));
    }

    @SubscribeEvent
    public static void jump(LivingEvent.LivingJumpEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || invalid(p) || !supported(p)) return;
        var active = ACTIVE.get(p);
        // 击飞后的首个上升包也会触发 jumpFromGround，不能覆盖待确认的击飞。
        if (active != null && !active.arc.airborne()) return;
        double speed = p.getDeltaMovement().y;
        if (speed > 0) ACTIVE.put(p, new BossJumpTracker(p, speed, false));
    }

    public static void doubleJump(Player player) {
        if (!(player instanceof ServerPlayer p) || !allows(p, true)) return;
        double speed = p.getDeltaMovement().y;
        if (speed > 0) ACTIVE.get(p).arc.doubleJump(p.level().getGameTime(), p.getY(), speed, p.getGravity());
    }

    public static void knockUp(ServerPlayer p, Vec3 speed) {
        if (speed.y <= 0 || invalid(p)) return;
        var active = ACTIVE.get(p);
        if (active == null) ACTIVE.put(p, new BossJumpTracker(p, speed.y, true));
        else active.arc.knockUp(p.level().getGameTime(), p.getY(), speed.y, p.getGravity());
    }

    public static boolean allows(Entity entity, boolean punch) {
        if (!(entity instanceof ServerPlayer p)) return false;
        var active = ACTIVE.get(p);
        if (active == null) return false;
        if (active.dimension != p.level().dimension() || invalid(p)
                || active.dragon != DragonStateProvider.isDragon(p)
                || active.last.distanceToSqr(p.position()) > 64
                || (active.arc.airborne() && supported(p))) {
            ACTIVE.remove(p);
            return false;
        }
        active.last = p.position();
        boolean allowed = active.arc.allows(p.level().getGameTime(), p.getY(), punch);
        if (active.arc.ended()) ACTIVE.remove(p);
        return allowed;
    }

    @SubscribeEvent
    public static void tick(PlayerTickEvent.Post event) { allows(event.getEntity(), false); }

    @SubscribeEvent
    public static void leave(EntityLeaveLevelEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) ACTIVE.remove(p);
    }

    @SubscribeEvent
    public static void teleport(EntityTeleportEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) ACTIVE.remove(p);
    }

    @SubscribeEvent
    public static void stop(ServerStoppedEvent event) { ACTIVE.clear(); }

    private static List<GeburahEntity> geburahAt(Player p, double y) {
        return BossTargetFinder.getEntitiesInCylinder(GeburahEntity.class, p.level(),
                new Vec3(p.getX(), y - 3, p.getZ()), 4, GeburahEntity.ARENA_RADIUS);
    }

    private static List<MalkuthBossSpawner> spawnersAt(Player p, double y) {
        return BossTargetFinder.getEntitiesInArc(MalkuthBossSpawner.class, p.level(),
                new Vec3(p.getX(), y - MalkuthEntity.ENRAGE_HEIGHT, p.getZ()), new Vec2(0, 1),
                FDMathUtil.FPI, MalkuthEntity.ENRAGE_HEIGHT + 2, MalkuthEntity.ENRAGE_RADIUS);
    }

    // 仅原查询失败时，在原地面高度用当前 X/Z 复核同一个锚点。原方向、半径及 AABB 不变。
    public static List<GeburahEntity> sinner(List<GeburahEntity> found, Player p) {
        if (!found.isEmpty() || p.tickCount % 40 != 0 || !allows(p, false)) return found;
        var active = ACTIVE.get(p);
        if (active.geburah == -1) return found;
        for (var boss : geburahAt(p, active.ground)) {
            if (boss.getId() == active.geburah && p.getY() > boss.getY() + 3) return List.of(boss);
        }
        return found;
    }

    public static List<MalkuthBossSpawner> knight(List<MalkuthBossSpawner> found, Player p) {
        if (!found.isEmpty() || p.hasEffect(BossEffects.MARK_OF_A_COWARD) || !allows(p, false)) return found;
        var active = ACTIVE.get(p);
        if (active.spawner == -1) return found;
        for (var anchor : spawnersAt(p, active.ground)) {
            if (anchor.getId() == active.spawner && p.getY() > anchor.getY() + MalkuthEntity.ENRAGE_HEIGHT) return List.of(anchor);
        }
        return found;
    }
}
