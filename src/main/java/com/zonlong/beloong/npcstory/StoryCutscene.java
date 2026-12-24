package com.zonlong.beloong.npcstory;

import by.dragonsurvivalteam.dragonsurvival.registry.attachments.TreasureRestData;
import com.zonlong.beloong.cg.instances.MoTreasureRest;
import com.zonlong.beloong.cg.CgCompletionHandler;
import com.zonlong.beloong.cg.CgRegistry;
import com.zonlong.beloong.entity.NpcEntity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;

/** 公共演员的个人过场。只有匹配当前 visit 的客户端完播回执可以写入完成状态。 */
final class StoryCutscene {
    private StoryCutscene() {}

    private static void rest(ServerPlayer p, NpcScripts.Stage stage, CompoundTag state) {
        var actor = StoryProgress.actor(p,stage.cutscene_actor);
        if (actor == null || !actor.isPrivate() || !actor.isAlive()) return;
        for (var entry : NpcScripts.lines().entrySet()) {
            var name = entry.getKey();
            var line = entry.getValue();
            if (line.at(stage.id) != stage || StoryProgress.book(p,name) != state) continue;
            if (!TreasureRestData.getData(p).isResting() || state.getBoolean("restStarted")) {
                StoryProgress.move(p,name,line,"bed_rest",false);
                return;
            }
            if (!p.serverLevel().getChunkSource().chunkMap.getPlayersWatching(actor).contains(p)) return;
            var visit = state.getUUID("visit");
            if (!MoTreasureRest.place(p,actor)) return;
            state.putBoolean("restStarted",true);
            CgCompletionHandler.playOwned(p,actor,CgRegistry.byName(stage.cutscene).orElseThrow(),
                    () -> StoryProgress.book(p,name) == state && visit.equals(state.getUUID("visit"))
                            && NpcScripts.lines().get(name) == line && StoryProgress.active(p,name,stage.id)
                            && StoryProgress.actor(p,stage.cutscene_actor) == actor,
                    () -> state.putBoolean("cgDone",true));
            return;
        }
    }

    static boolean done(ServerPlayer p, NpcScripts.Stage stage, CompoundTag state) {
        if (state.getBoolean("cgDone")) return true;
        if (CgCompletionHandler.isPlaying(p) || ScriptTalk.busy(p) || p.containerMenu != p.inventoryMenu) return false;
        if (MoTreasureRest.NAME.equals(stage.cutscene)) {
            rest(p,stage,state);
            return false;
        }
        var pos = p.blockPosition();
        var a = stage.area;
        if (a != null && (pos.getX() < a[0] || pos.getY() < a[1] || pos.getZ() < a[2]
                || pos.getX() > a[3] || pos.getY() > a[4] || pos.getZ() > a[5])) return false;

        var type = NpcScripts.type(stage.cutscene_actor);
        NpcEntity anchor = null;
        for (var npc : LoadedNpcIndex.loadedIn(p.serverLevel())) {
            if (npc.getType() != type || npc.isPrivate() || !npc.isAlive() || npc.distanceToSqr(p) > 16 * 16) continue;
            if (anchor == null || npc.distanceToSqr(p) < anchor.distanceToSqr(p)) anchor = npc;
        }
        if (anchor == null || CgCompletionHandler.suppressesPlayerLook(anchor) || !anchor.emote().isEmpty()
                || !p.serverLevel().getChunkSource().chunkMap.getPlayersWatching(anchor).contains(p)) return false;

        for (var entry : NpcScripts.lines().entrySet()) {
            var name = entry.getKey();
            if (entry.getValue().at(stage.id) != stage || StoryProgress.book(p,name) != state) continue;
            var visit = state.getUUID("visit");
            CgCompletionHandler.playProjected(p, anchor, CgRegistry.byName(stage.cutscene).orElseThrow(),
                    () -> StoryProgress.book(p,name) == state && visit.equals(state.getUUID("visit"))
                            && NpcScripts.lines().get(name) == entry.getValue() && StoryProgress.active(p,name,stage.id),
                    () -> state.putBoolean("cgDone",true));
            break;
        }
        return false;
    }
}
