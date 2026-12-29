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
    private static final int ARRIVAL_NOTICE_DELAY = 2 * 20;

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
        if (skipped) state.putLong("notice",now + ARRIVAL_NOTICE_DELAY);
        else state.putUUID("epilogue",visit);
        data.put(KEY,state);
    }

    @SubscribeEvent
    public void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) resume(player.getPersistentData(),now(player));
    }

    @SubscribeEvent
    public void onDimensionChange(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) resume(player.getPersistentData(),now(player));
    }

    // The epilogue does not resume in another world or connection. Keep the original deadline.
    static void resume(CompoundTag data, long now) {
        if (!(data.get(KEY) instanceof CompoundTag state) || !state.hasUUID("epilogue")) return;
        state.remove("epilogue");
        if (!state.getBoolean("shown") && now < state.getLong("until"))
            state.putLong("notice",Math.min(now + ARRIVAL_NOTICE_DELAY,state.getLong("until") - 1));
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
        if (state.getBoolean("shown")) return Notice.NONE;
        if (state.hasUUID("epilogue")) {
            if (read == null || !read.equals(state.getUUID("epilogue"))) return Notice.NONE;
            state.remove("epilogue");
        } else if (read != null || now < state.getLong("notice")) {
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

    public static void epilogueClosed(ServerPlayer player, UUID visit) {
        notifyPlayer(player,visit,false);
    }

    private static void notifyPlayer(ServerPlayer player, UUID read, boolean attack) {
        var data = player.getPersistentData();
        if (!data.contains(KEY)) return;
        switch (update(data,now(player),read,attack)) {
            case START -> player.displayClientMessage(Component.translatable("beloong.prologue.protection.start"),true);
            case END -> player.displayClientMessage(Component.translatable("beloong.prologue.protection.end"),true);
            case RESPAWN_START -> player.displayClientMessage(Component.translatable("beloong.respawn.protection.start"),true);
            case RESPAWN_END -> player.displayClientMessage(Component.translatable("beloong.respawn.protection.end"),true);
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
