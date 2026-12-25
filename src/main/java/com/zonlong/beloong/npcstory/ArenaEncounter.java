package com.zonlong.beloong.npcstory;

import com.zonlong.beloong.cg.CgCompletionHandler;
import com.zonlong.beloong.entity.NpcEntity;
import com.zonlong.beloong.tutorial.ArenaMagic;
import com.zonlong.beloong.tutorial.TutorialDefinition;
import com.zonlong.beloong.tutorial.TutorialRuntime;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingExperienceDropEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Server-only. A kill advancement belongs to the player. A practice mob belongs to one attempt. */
public final class ArenaEncounter {
    static final String TARGET = "beloong.arena_target";
    private static final String RETRY = "arenaRetry";
    private static final Map<UUID, Encounter> active = new HashMap<>();
    private static final Map<UUID, Encounter> targets = new HashMap<>();

    private static final class Encounter {
        final ServerPlayer player;
        final TutorialRuntime.Session session;
        final TutorialDefinition.Goal goal;
        Mob mob;
        long spawnAfter;
        long readyAt;
        boolean marked;
        ArenaRules attempt = new ArenaRules();

        Encounter(ServerPlayer player, TutorialRuntime.Session session, TutorialDefinition.Goal goal) {
            this.player = player;
            this.session = session;
            this.goal = goal;
        }

        boolean valid() {
            return TutorialRuntime.get(player) == session && !session.done()
                    && TutorialDefinition.get(session.lesson()).goal() == goal;
        }

        void clearMarker() {
            if (!marked) return;
            marked = false;
            if (!player.hasDisconnected()) PacketDistributor.sendToPlayer(player, ArenaMarkerPayload.CLEAR);
        }

        void removeTarget() {
            clearMarker();
            if (mob == null) return;
            targets.remove(mob.getUUID(), this);
            if (mob.isAlive()) mob.discard();
            mob = null;
        }

        void advance() {
            long now = player.serverLevel().getGameTime();
            session.hide(true);
            if (mob != null) {
                // Vanilla creepers discard themselves on self-detonation. Detonate records
                // that case before discard, independently of any LivingDeathEvent.
                if (mob.isDeadOrDying()) attempt.markDeath(now);
                if (attempt.settling()) {
                    clearMarker();
                    if (!attempt.retryReady(now)) return;
                    removeTarget();
                    session.state().putBoolean(RETRY, true);
                } else if (!mob.isAlive() || mob.level() != player.level()) {
                    removeTarget();
                    spawnAfter = now + 20;
                }
            }

            if (ScriptTalk.busy(player) || CgCompletionHandler.isPlaying(player)) return;
            if (session.state().getBoolean(RETRY)) {
                if (now < spawnAfter) return;
                ArenaRules expected = attempt;
                ScenePlayback.start(player, "", goal.retry_scene(),
                        () -> active.get(player.getUUID()) == this && valid() && attempt == expected
                                && session.state().getBoolean(RETRY),
                        Set.of("finish"), result -> {
                            session.state().remove(RETRY);
                            if (!StoryProgress.earned(player,goal.advancement())) {
                                player.setHealth(player.getMaxHealth());
                                ArenaMagic.recover(player, goal.ability());
                            }
                        }, () -> spawnAfter = player.serverLevel().getGameTime() + 100);
                return;
            }
            if (mob == null) {
                if (now < spawnAfter || !goal.contains(player.getX(),player.getY(),player.getZ())
                        || player.containerMenu != player.inventoryMenu) return;
                spawn(now);
                if (mob == null) return;
            }
            if (mob.isNoAi() && now >= readyAt) {
                mob.setNoAi(false);
                if (mob instanceof Creeper) mob.setTarget(player);
            }
            if (!goal.contains(mob.getX(), mob.getY(), mob.getZ())) {
                double[] spawn = goal.spawn();
                mob.getNavigation().stop();
                mob.teleportTo(spawn[0], spawn[1], spawn[2]);
                mob.setDeltaMovement(Vec3.ZERO);
                mob.fallDistance = 0;
            }
            session.hide(false);
        }

        void spawn(long now) {
            ServerLevel level = player.serverLevel();
            // Do not retry every tick when spawning is unavailable, e.g. peaceful.
            spawnAfter = now + 40;
            var type = BuiltInRegistries.ENTITY_TYPE.getOptional(ResourceLocation.parse(goal.entity())).orElse(null);
            if (type == null || level.getDifficulty() == Difficulty.PEACEFUL && !type.getCategory().isFriendly()) return;
            if (!(type.create(level) instanceof Mob target)) return;
            double[] xyz = goal.spawn();
            target.moveTo(xyz[0], xyz[1], xyz[2], 180f, 0f);
            target.addTag(TARGET);
            target.setPersistenceRequired();
            target.setNoAi(goal.grace_ticks() > 0);
            level.sendParticles(ParticleTypes.END_ROD,xyz[0],xyz[1] + .5,xyz[2],18,.35,.45,.35,.04);
            if (!level.addFreshEntity(target)) return;
            mob = target;
            readyAt = now + goal.grace_ticks();
            attempt = new ArenaRules();
            targets.put(mob.getUUID(),this);
            PacketDistributor.sendToPlayer(player,new ArenaMarkerPayload(mob.getId(),mob.getUUID()));
            marked = true;
        }
    }

    static boolean tick(ServerPlayer player, TutorialRuntime.Session session, TutorialDefinition.Goal goal) {
        UUID id = player.getUUID();
        Encounter old = active.get(id);
        boolean done = StoryProgress.earned(player,goal.advancement());
        if (old != null && (done || session != old.session || goal != old.goal || player != old.player)) {
            active.remove(id);
            old.removeTarget();
        }
        if (done) {
            session.state().remove(RETRY);
            session.hide(false);
            return true;
        }
        active.computeIfAbsent(id, ignored -> new Encounter(player,session,goal)).advance();
        return false;
    }

    private static Encounter owner(Entity entity) {
        if (entity == null || !entity.getTags().contains(TARGET)) return null;
        Encounter encounter = targets.get(entity.getUUID());
        return encounter != null && encounter.mob == entity ? encounter : null;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void target(LivingChangeTargetEvent event) {
        if (event.getEntity().level().isClientSide()) return;
        var next = event.getNewAboutToBeSetTarget();
        if (next == null) return;
        var attacker = owner(event.getEntity());
        if (GolemTrial.forbidden(event.getEntity(),next) || (next instanceof NpcEntity npc && !npc.canBeSeenAsEnemy())
                || (attacker != null && next != attacker.player) || owner(next) != null) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void hurt(LivingIncomingDamageEvent event) {
        if (GolemTrial.immune(event.getEntity(),event.getSource().getEntity())) event.setCanceled(true);
        var victim = owner(event.getEntity());
        if (victim != null && event.getSource().getEntity() instanceof ServerPlayer p && p != victim.player)
            event.setCanceled(true);
    }

    @SubscribeEvent
    public void explosion(ExplosionEvent.Detonate event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        var encounter = owner(event.getExplosion().getDirectSourceEntity());
        if (encounter == null) return;
        encounter.attempt.markDeath(level.getGameTime());
        // An exercise must not kill another student's target or a bystander.
        event.getAffectedEntities().removeIf(entity -> entity != encounter.player);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void limitBlast(LivingDamageEvent.Pre event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (GolemTrial.protectedHit(player,event.getSource().getEntity(),event.getSource().is(DamageTypeTags.IS_FALL)))
            event.setNewDamage(ArenaRules.nonlethalDamage(event.getNewDamage(),player.getHealth(),player.getAbsorptionAmount()));
        if (!event.getSource().is(DamageTypeTags.IS_EXPLOSION)) return;
        var encounter = owner(event.getSource().getDirectEntity());
        if (encounter != null && encounter.player == player && encounter.goal.nonlethal_explosion()) {
            event.setNewDamage(ArenaRules.nonlethalDamage(event.getNewDamage(),player.getHealth(),player.getAbsorptionAmount()));
        }
    }

    @SubscribeEvent
    public void drops(LivingDropsEvent event) {
        if (event.getEntity().getTags().contains(TARGET)) event.setCanceled(true);
    }

    @SubscribeEvent
    public void xp(LivingExperienceDropEvent event) {
        if (event.getEntity().getTags().contains(TARGET)) event.setCanceled(true);
    }

    @SubscribeEvent
    public void staleTarget(EntityJoinLevelEvent event) {
        // A chunk saved while an attempt was live must not resurrect an orphan on reload.
        if (event.loadedFromDisk() && event.getEntity().getTags().contains(TARGET)) event.setCanceled(true);
    }

    @SubscribeEvent
    public void afterTick(ServerTickEvent.Post event) {
        GolemTrial.sweep();
        active.values().removeIf(encounter -> {
            if (encounter.valid()) return false;
            encounter.removeTarget();
            return true;
        });
    }

    @SubscribeEvent
    public void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            GolemTrial.cancel(player);
            var encounter = active.remove(player.getUUID());
            if (encounter != null) encounter.removeTarget();
        }
    }

    @SubscribeEvent
    public void stop(ServerStoppedEvent event) {
        GolemTrial.clear();
        active.clear();
        targets.clear();
    }
}
