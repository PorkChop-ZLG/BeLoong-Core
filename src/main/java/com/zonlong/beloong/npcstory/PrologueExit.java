package com.zonlong.beloong.npcstory;

import by.dragonsurvivalteam.dragonsurvival.common.capability.DragonStateProvider;
import by.dragonsurvivalteam.dragonsurvival.common.items.DragonSoulItem;
import com.zonlong.beloong.entity.NpcEntity;
import com.zonlong.beloong.entity.PlayerProtection;
import com.zonlong.beloong.teleport.DimensionTeleport;
import com.zonlong.beloong.teleport.TeleportTarget;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.PacketDistributor;

import static com.zonlong.beloong.npcstory.StoryProgress.*;

/** Only the actual evacuation and void rescue can commit an ending. */
public final class PrologueExit {
    static final String NAME="beloong:prologue";

    private static boolean filled(ServerPlayer p,ItemStack stack) {
        if (!(stack.getItem() instanceof DragonSoulItem soul)) return false;
        var species=soul.getSpecies(stack,p.registryAccess());
        return species!=null && "dragonsurvival:aether_dragon".equals(species.location().toString());
    }

    static void onUse(ServerPlayer p,ItemStack result) {
        if (result.getItem() instanceof DragonSoulItem && active(p,NAME,"soul_use")
                && !DragonStateProvider.isDragon(p) && filled(p,result)) book(p,NAME).putBoolean("stored",true);
    }

    static boolean stored(ServerPlayer p,CompoundTag state) {
        return state.getBoolean("stored") && !DragonStateProvider.isDragon(p)
                && p.getInventory().contains(stack->filled(p,stack));
    }

    static boolean alarm(ServerPlayer p,CompoundTag state) {
        if (state.getBoolean("captionRead")) return true;
        // Resend the same visit after reconnect; duplicates never reset the client clock.
        if (!state.contains("alarmSent") || p.tickCount%60==0) {
            PacketDistributor.sendToPlayer(p,new FinalePayload(state.getUUID("visit"),false));
            state.putBoolean("alarmSent",true);
        }
        return false;
    }

    static void epilogueClosed(ServerPlayer p,UUID visit) {
        var progress = saved(p);
        if (progress != null && DONE.equals(progress.getCompound(NAME).getString("stage")))
            PlayerProtection.epilogueClosed(p,visit);
    }

    static void alarmRead(ServerPlayer p,UUID visit) {
        var progress = saved(p);
        if (progress == null) return;
        var state=progress.getCompound(NAME);
        if (state.getBoolean("alarmSent") && state.hasUUID("visit") && visit.equals(state.getUUID("visit"))
                && active(p,NAME,"alarm")) {
            state.putBoolean("captionRead",true);
            StoryProgress.tick(p);
        }
    }

    static void leave(ServerPlayer p,CompoundTag state) {
        if (state.contains("retryAfter") && p.serverLevel().getGameTime()<state.getLong("retryAfter")) return;
        if (p.isPassenger()) p.stopRiding();
        var target=DimensionTeleport.toTarget(p,new TeleportTarget.Spawn(p.server.overworld()),e->e.fallDistance=0);
        if (target!=null) {
            // The dimension change can itself award advancements before the epilogue packet arrives.
            UUID visit=state.getUUID("visit");
            PacketDistributor.sendToPlayer(p,new FinalePayload.Transfer(visit,true));
            var palace=p.serverLevel();
            boolean committed=false;
            try {
                if (p.changeDimension(target)!=null && p.level().dimension()==Level.OVERWORLD)
                    committed=commit(p,state,palace,false);
            } finally {
                if (!committed) PacketDistributor.sendToPlayer(p,new FinalePayload.Transfer(visit,false));
            }
            if (committed) return;
        }
        state.putLong("retryAfter",p.level().getGameTime()+40);
    }

    public static Runnable beforeRescue(ServerPlayer p) {
        if (StoryProgress.saved(p)==null) return ()->{};
        var state=book(p,NAME);
        if (!active(p,NAME,state.getString("stage"))) return ()->{};
        var palace=p.serverLevel();
        return ()->commit(p,state,palace,true);
    }

    private static boolean commit(ServerPlayer p,CompoundTag state,ServerLevel palace,boolean skipped) {
        var line=NpcScripts.lines().get(NAME);
        if (line==null || p.level().dimension()!=Level.OVERWORLD || book(p,NAME)!=state) return false;
        var type=NpcScripts.type(line.actor);
        var round=PendingStoryRevoke.current(p.server,p.getUUID(),type);
        if (round==null || !round.id().equals(state.getUUID("round"))) return false;
        var visit=state.getUUID("visit");
        move(p,NAME,line,DONE,false);
        PlayerProtection.startPrologue(p,visit,skipped);
        PendingStoryRevoke.setCompleted(p,type,true);
        GolemTrial.cancel(p);
        StoryTutorial.finish(p);
        ScriptTalk.close(p);
        ScriptTalk.clearTargets(p);
        StoryTime.sync(p);
        if (!skipped) {
            // 原区块已卸载时交给加载兜底，不强载龙宫。虚空跳关也只走兜底。
            if (palace.getEntity(round.actor()) instanceof NpcEntity npc && npc.getType()==type
                    && p.getUUID().equals(npc.owner()))
                NpcStoryHandler.discardCompletedDouble(npc,"prologue_exit");
            var world=p.server.overworld();
            p.setRespawnPosition(Level.OVERWORLD,world.getSharedSpawnPos(),world.getSharedSpawnAngle(),true,false);
            PacketDistributor.sendToPlayer(p,new FinalePayload(visit,true));
        }
        String root="beloong:beloong/";
        String id=root+(skipped?"skip":"finish")+"_beginner_tutorial";
        if (!earned(p,root+(skipped?"finish":"skip")+"_beginner_tutorial")) {
            var holder=p.server.getAdvancements().get(NpcScripts.id(id));
            if (holder!=null) for (String key:holder.value().criteria().keySet()) p.getAdvancements().award(holder,key);
        }
        return true;
    }
}
