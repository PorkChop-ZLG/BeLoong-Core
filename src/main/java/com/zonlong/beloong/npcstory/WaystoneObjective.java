package com.zonlong.beloong.npcstory;

import net.blay09.mods.waystones.api.WaystonesAPI;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.AdvancementEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

/** 点击、原版使用判据和 Waystones 的实际激活记录必须属于同一玩家、同一幕、同一次操作。 */
public final class WaystoneObjective {
    private record Use(String line, UUID visit, String event, BlockPos base, long tick) {}
    private final Map<ServerPlayer, Use> uses = new WeakHashMap<>();

    static void precheck(ServerPlayer p, NpcScripts.Stage stage, net.minecraft.nbt.CompoundTag state) {
        int[] xyz = stage.waystone;
        var base = new BlockPos(xyz[0],xyz[1],xyz[2]);
        if (!p.serverLevel().hasChunkAt(base)) return;
        if (WaystonesAPI.getWaystoneAt(p.serverLevel(),base)
                .filter(stone -> WaystonesAPI.isWaystoneActivated(p,stone)).isPresent())
            state.putBoolean("event",true);
    }

    @SubscribeEvent
    public void clicking(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        uses.remove(p);
        if (p.isShiftKeyDown() || p.isSpectator()) return;
        for (var entry : NpcScripts.lines().entrySet()) {
            String name = entry.getKey();
            var state = StoryProgress.book(p,name);
            var stage = entry.getValue().at(state.getString("stage"));
            if (stage == null || stage.waystone == null || state.getBoolean("event")) continue;
            int[] xyz = stage.waystone;
            var base = new BlockPos(xyz[0],xyz[1],xyz[2]);
            if (!base.equals(event.getPos()) && !base.above().equals(event.getPos())) continue;
            if (!StoryProgress.active(p,name,stage.id)) continue;
            // 若上一下是编辑，紧接着的正常点击也应有机会触发隐藏判据。
            if (StoryProgress.earned(p,stage.event) && !StoryProgress.arm(p,stage)) return;
            uses.put(p,new Use(name,state.getUUID("visit"),stage.event,base,p.level().getGameTime()));
            return;
        }
    }

    // 隐藏进度没有 display，不派发 AdvancementEarnEvent。
    @SubscribeEvent
    public void used(AdvancementEvent.AdvancementProgressEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p)
                || event.getProgressType() != AdvancementEvent.AdvancementProgressEvent.ProgressType.GRANT
                || !event.getAdvancementProgress().isDone()) return;
        Use use = uses.get(p);
        if (use == null || !use.event.equals(event.getAdvancement().id().toString())) return;
        uses.remove(p);
        var state = StoryProgress.book(p,use.line);
        if (use.tick != p.level().getGameTime() || !state.hasUUID("visit")
                || !use.visit.equals(state.getUUID("visit")) || p.isShiftKeyDown()
                || !StoryProgress.active(p,use.line,state.getString("stage"))) return;
        if (WaystonesAPI.getWaystoneAt(p.serverLevel(),use.base)
                .filter(stone -> WaystonesAPI.isWaystoneActivated(p,stone)).isPresent()) {
            state.putBoolean("event",true);
        }
    }
}
