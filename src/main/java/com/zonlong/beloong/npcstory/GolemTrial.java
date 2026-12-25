package com.zonlong.beloong.npcstory;

import com.zonlong.beloong.entity.NpcEntity;
import com.zonlong.beloong.entity.NpcState;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import org.joml.Vector3f;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** One live target per visit. Only the grounded retry prompt survives an interruption. */
final class GolemTrial {
    private enum Phase { RETURN, WAIT, SUMMON, FIGHT, DIVE, STRIKE, LAND }
    private static final DustParticleOptions GOLD = new DustParticleOptions(new Vector3f(1f,.82f,.42f),1.15f);
    private static final Map<UUID,GolemTrial> live = new HashMap<>();
    private static final Map<UUID,GolemTrial> targets = new HashMap<>();
    private final ServerPlayer player;
    private final NpcEntity mo;
    private final CompoundTag book;
    private final NpcScripts.Trial trial;
    private IronGolem golem;
    private Phase phase;
    private long deadline, nextMove;
    private boolean won;
    private long fallUntil;
    private ArenaRules death = new ArenaRules();
    private TrialSummon summon;
    private float facing = Float.NaN;

    private GolemTrial(ServerPlayer p, NpcEntity actor, CompoundTag state, NpcScripts.Trial def) {
        player=p;
        mo=actor;
        book=state;
        trial=def;
        phase=Phase.RETURN;
        mo.stopAttacking();
        mo.clearRoute();
    }

    static boolean tick(ServerPlayer p,NpcEntity actor,CompoundTag book,NpcScripts.Trial def) {
        var run=live.get(p.getUUID());
        if (run==null || run.book!=book || run.mo!=actor || run.trial!=def) {
            cancel(p);
            run=new GolemTrial(p,actor,book,def);
            live.put(p.getUUID(),run);
        }
        return run.advance(p.serverLevel().getGameTime());
    }

    static boolean offers(ServerPlayer p, CompoundTag state, String phase) {
        var run = live.get(p.getUUID());
        return run != null && run.book == state && run.phase == Phase.WAIT && run.inPosition()
                && (state.getBoolean("trialRetry") ? "retry" : "ready").equals(phase)
                && !StoryProgress.earned(p,run.trial.advancement);
    }

    static void confirm(ServerPlayer p, CompoundTag state, String phase) {
        if (!offers(p,state,phase)) return;
        var run = live.get(p.getUUID());
        state.remove("trialRetry");
        run.phase = Phase.SUMMON;
        long now = p.serverLevel().getGameTime();
        run.summon = new TrialSummon(now);
        Vec3 center = point(run.trial.spawn);
        run.facing = (float)Math.toDegrees(Math.atan2(run.mo.getX()-center.x,center.z-run.mo.getZ()));
        run.mo.setCutsceneLockedYaw(run.facing);
        run.particles(now);
    }

    private boolean inPosition() {
        return mo.onGround() && mo.position().distanceToSqr(point(trial.landing)) <= 4 && inside(player);
    }

    private void stopSummon() {
        if (summon == null) return;
        if (mo.cutsceneLockedYaw() == facing) mo.clearCutsceneLockedYaw();
        summon = null;
    }

    private void particles(long now) {
        int batch = summon.poll(now);
        if (batch < 0) return;
        var level = player.serverLevel();
        Vec3 center = point(trial.spawn);
        if (batch == TrialSummon.FLASH) {
            level.sendParticles(player,ParticleTypes.END_ROD,false,center.x,center.y+.75,center.z,16,.35,.6,.35,.065);
            return;
        }
        double radius = TrialSummon.radius(batch);
        for (int i=0; i<8; i++) {
            double angle = Math.PI*i/4 + batch*.27;
            level.sendParticles(player,GOLD,false,center.x+radius*Math.cos(angle),center.y+.12,
                    center.z+radius*Math.sin(angle),1,.05,.035,.05,0);
        }
        if (batch>=4) level.sendParticles(player,ParticleTypes.END_ROD,false,center.x,center.y+.25,center.z,
                2,radius*.28,.08,radius*.28,.025);
    }

    private static Vec3 point(double[] xyz) { return new Vec3(xyz[0],xyz[1],xyz[2]); }

    private boolean inside(Entity e) {
        double[] b=trial.bounds;
        return e.getX()>=b[0] && e.getY()>=b[1] && e.getZ()>=b[2]
            && e.getX()<=b[3] && e.getY()<=b[4] && e.getZ()<=b[5];
    }

    private void fly(Vec3 dest) {
        mo.setState(NpcState.FLYING);
        mo.moveTo(dest);
    }

    private void land(boolean success) {
        stopSummon();
        won=success;
        phase=Phase.LAND;
        removeTarget();
        mo.stopAttacking();
        fly(point(trial.landing).add(0,1,0));
        nextMove=0;
    }

    private boolean advance(long now) {
        if (phase==Phase.RETURN || phase==Phase.WAIT || phase==Phase.SUMMON || phase==Phase.FIGHT) {
            if (StoryProgress.earned(player,trial.advancement)) land(true);
        }
        Vec3 floor=point(trial.landing);
        switch (phase) {
            case RETURN -> {
                if (mo.position().distanceToSqr(floor)>4) {
                    if (now>=nextMove) {
                        mo.moveTo(floor);
                        nextMove=now+40;
                    }
                    break;
                }
                mo.stopMoving();
                mo.setState(NpcState.IDLE);
                if (inPosition()) phase=Phase.WAIT;
            }
            case WAIT -> {
                if (!inPosition()) phase=Phase.RETURN;
            }
            case SUMMON -> {
                if (!inPosition()) {
                    stopSummon();
                    phase=Phase.RETURN;
                    break;
                }
                if (!summon.due(now)) {
                    particles(now);
                    break;
                }
                stopSummon();
                // Set the fallback before addFreshEntity, which may be vetoed by another mod.
                phase=Phase.WAIT;
                var mob=new IronGolem(net.minecraft.world.entity.EntityType.IRON_GOLEM,player.serverLevel());
                mob.setPos(point(trial.spawn));
                mob.addTag(ArenaEncounter.TARGET);
                mob.setPersistenceRequired();
                if (!player.serverLevel().addFreshEntity(mob)) break;
                if (live.get(player.getUUID()) != this || !current()) {
                    mob.discard();
                    break;
                }
                death=new ArenaRules();
                golem=mob;
                targets.put(mob.getUUID(),this);
                phase=Phase.FIGHT;
                deadline=now+trial.ticks;
                mob.setTarget(player);
                fly(point(trial.watch));
            }
            case FIGHT -> {
                if (!golem.isAlive()) {
                    // Allow the server's kill trigger to settle before treating a lost mob as failure.
                    death.markDeath(now);
                    if (death.retryReady(now)) land(false);
                    break;
                }
                if (!inside(golem)) {
                    golem.teleportTo(trial.spawn[0],trial.spawn[1],trial.spawn[2]);
                    golem.fallDistance=0;
                }
                if (golem.getTarget()!=player) golem.setTarget(player);
                if (now>=deadline) {
                    phase=Phase.DIVE;
                    golem.setLastHurtByPlayer(null);
                    golem.setTarget(null);
                    golem.setNoAi(true);
                    nextMove=0;
                }
            }
            case DIVE -> {
                if (!golem.isAlive()) land(false);
                else if (mo.distanceToSqr(golem)<9) {
                    phase=Phase.STRIKE;
                    mo.setState(NpcState.IDLE);
                    mo.attack(golem);
                } else if (now>=nextMove) {
                    fly(golem.position().add(0,1,0));
                    nextMove=now+20;
                }
            }
            case STRIKE -> {
                if (!golem.isAlive()) land(false);
            }
            case LAND -> {
                // Flight stops up to 1.5 blocks from the elevated waypoint. Measure
                // against that point until the wings fold, then wait for real contact.
                if (FinaleRules.canLand(mo.getX()-floor.x,mo.getY()-floor.y,mo.getZ()-floor.z)) {
                    if (mo.isFlying()) {
                        mo.stopMoving();
                        mo.setState(NpcState.IDLE);
                    }
                    if (mo.onGround()) {
                        if (!won) book.putBoolean("trialRetry",true);
                        cancel(player);
                        return won;
                    }
                } else if (now>=nextMove) {
                    fly(floor.add(0,1,0));
                    nextMove=now+40;
                }
            }
        }
        return false;
    }

    private boolean takingOver() { return phase==Phase.DIVE || phase==Phase.STRIKE; }

    static boolean forbidden(Entity source,Entity target) {
        var attacker=targets.get(source.getUUID());
        var victim=targets.get(target.getUUID());
        return attacker!=null && (attacker.player!=target || attacker.takingOver())
                || victim!=null && !(victim.mo==source && victim.phase==Phase.STRIKE);
    }

    static boolean immune(Entity victim,Entity source) {
        var run=targets.get(victim.getUUID());
        if (run==null) return false;
        if (run.takingOver()) return source!=run.mo;
        return source instanceof ServerPlayer && source!=run.player;
    }

    static boolean protectedHit(Entity entity,Entity source,boolean fall) {
        var run=live.get(entity.getUUID());
        if (run==null || run.player!=entity) return false;
        long now=entity.level().getGameTime();
        if (run.golem!=null && run.golem==source) {
            run.fallUntil=now+80;
            return true;
        }
        return fall && now<run.fallUntil;
    }

    private void removeTarget() {
        if (golem!=null) {
            targets.remove(golem.getUUID());
            if (golem.isAlive()) golem.discard();
            golem=null;
        }
    }

    static void cancel(ServerPlayer p) {
        var run=live.remove(p.getUUID());
        if (run==null) return;
        run.stopSummon();
        run.removeTarget();
        run.mo.stopAttacking();
        run.mo.stopMoving();
        run.mo.setState(NpcState.IDLE);
    }

    private boolean current() {
        var line = NpcScripts.lines().get(PrologueExit.NAME);
        var stage = line == null ? null : line.at(book.getString("stage"));
        return stage != null && stage.trial == trial && player.isAlive() && !player.isSpectator()
                && mo.isAlive() && StoryProgress.book(player,PrologueExit.NAME) == book
                && StoryProgress.active(player,PrologueExit.NAME,stage.id)
                && StoryProgress.actor(player,line.actor) == mo;
    }

    static void sweep() {
        for (var run : java.util.List.copyOf(live.values())) {
            var p=run.player;
            if (p.onGround() && run.fallUntil-p.level().getGameTime()<76) run.fallUntil=0;
            if (!run.current() || run.phase==Phase.SUMMON && !run.inPosition()
                    || run.phase==Phase.FIGHT && !run.inside(p)) cancel(p);
        }
    }

    static void clear() { live.clear(); targets.clear(); }
}
