package com.zonlong.beloong.entity;

import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/** Server-authoritative grace after the prologue or death. One deadline per player across dimensions. */
public final class PlayerProtection {
    // Keep the original key so a save made during the epilogue retains its remaining protection.
    private static final String KEY = "BeloongPrologueProtection";
    private static final int PROLOGUE_DURATION = 60 * 20;
    private static final int RESPAWN_DURATION = 15 * 20;
    private static final int LEGACY_NOTICE = 18 * 20;
    private static final int SKIP_NOTICE = 2 * 20;

    enum Notice { NONE, START, END, RESPAWN_START, RESPAWN_END }

    private static long now(ServerPlayer player) {
        return player.server.overworld().getGameTime();
    }

    public static void startPrologue(ServerPlayer player, UUID visit, boolean skipped) {
        start(player.getPersistentData(),visit,now(player),skipped);
    }

    static void start(CompoundTag data, UUID visit, long now, boolean skipped) {
        var state = new CompoundTag();
        state.putLong("until",now + PROLOGUE_DURATION);
        state.putLong("notice",now + (skipped ? SKIP_NOTICE : LEGACY_NOTICE));
        if (!skipped) state.putUUID("epilogue",visit);
        data.put(KEY,state);
    }

    @SubscribeEvent
    public void onClone(PlayerEvent.Clone event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            transfer(event.getOriginal().getPersistentData(),player.getPersistentData(),now(player),event.isWasDeath());
        }
    }

    static void transfer(CompoundTag old, CompoundTag data, long now, boolean death) {
        if (death) {
            var state = new CompoundTag();
            state.putBoolean("respawn",true);
            state.putLong("until",now + RESPAWN_DURATION);
            state.putLong("notice",now + 20);
            data.put(KEY,state);
        } else if (active(old,now)) {
            // Leaving the End can replace the player object without an actual death.
            data.put(KEY,old.getCompound(KEY).copy());
        }
    }

    static boolean active(CompoundTag data, long now) {
        return data.get(KEY) instanceof CompoundTag state && now < state.getLong("until");
    }

    // Called by the existing opening clock, the epilogue acknowledgement or a player attack.
    // A client can only affect the timing of its own message, never the deadline.
    static Notice update(CompoundTag data, long now, UUID read, boolean attack) {
        if (!(data.get(KEY) instanceof CompoundTag state)) return Notice.NONE;
        long until = state.getLong("until");
        if (attack || now >= until) {
            data.remove(KEY);
            if (now > until) return Notice.NONE;
            return state.getBoolean("respawn") ? Notice.RESPAWN_END : Notice.END;
        }
        long notice = state.getLong("notice");
        if (read != null) {
            if (!state.hasUUID("epilogue") || !read.equals(state.getUUID("epilogue"))) return Notice.NONE;
            state.remove("epilogue");
            // A delayed reader could still have been behind the black screen at the legacy notice.
            if (state.getBoolean("shown") && now - notice < 50) return Notice.NONE;
        } else if (state.getBoolean("shown") || now < notice) {
            return Notice.NONE;
        }
        state.putBoolean("shown",true);
        return state.getBoolean("respawn") ? Notice.RESPAWN_START : Notice.START;
    }

    private static boolean protectedNow(ServerPlayer player) {
        return active(player.getPersistentData(),now(player));
    }

    public static void tick(ServerPlayer player) {
        notifyPlayer(player,null,false);
    }

    public static void epilogueRead(ServerPlayer player, UUID visit) {
        notifyPlayer(player,visit,false);
    }

    private static void notifyPlayer(ServerPlayer player, UUID read, boolean attack) {
        var data = player.getPersistentData();
        if (!data.contains(KEY)) return;
        switch (update(data,now(player),read,attack)) {
            case START -> player.displayClientMessage(Component.translatableWithFallback(
                    "beloong.prologue.protection.start","§b母亲残留的力量正在庇护着你……"),true);
            case END -> player.displayClientMessage(Component.translatableWithFallback(
                    "beloong.prologue.protection.end","§7母亲的力量渐渐消散了……"),true);
            case RESPAWN_START -> player.displayClientMessage(Component.translatableWithFallback(
                    "beloong.respawn.protection.start","§b复活保护已生效，主动攻击将解除保护。"),true);
            case RESPAWN_END -> player.displayClientMessage(Component.translatableWithFallback(
                    "beloong.respawn.protection.end","§7复活保护已结束。"),true);
            case NONE -> {}
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void target(LivingChangeTargetEvent event) {
        if (event.getNewAboutToBeSetTarget() instanceof ServerPlayer p && protectedNow(p))
            event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void attack(AttackEntityEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && event.getTarget() instanceof LivingEntity)
            notifyPlayer(p,null,true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void damage(LivingIncomingDamageEvent event) {
        var source = event.getSource();
        // Also cover arrows and spells attributed to the player. Reflected damage isn't an attack.
        if (source.getEntity() instanceof ServerPlayer attacker && attacker != event.getEntity()
                && !source.is(DamageTypes.THORNS) && event.getAmount() > 0)
            notifyPlayer(attacker,null,true);
        if (event.getEntity() instanceof ServerPlayer p && protectedNow(p)
                && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY))
            event.setCanceled(true);
    }
}
