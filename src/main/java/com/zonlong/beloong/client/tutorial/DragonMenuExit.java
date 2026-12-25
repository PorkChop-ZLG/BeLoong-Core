package com.zonlong.beloong.client.tutorial;

import by.dragonsurvivalteam.dragonsurvival.client.gui.screens.DragonAbilityScreen;
import by.dragonsurvivalteam.dragonsurvival.client.gui.screens.DragonEmoteScreen;
import by.dragonsurvivalteam.dragonsurvival.client.gui.screens.DragonInventoryScreen;
import by.dragonsurvivalteam.dragonsurvival.client.gui.screens.DragonSkinsScreen;
import by.dragonsurvivalteam.dragonsurvival.client.gui.screens.DragonSpeciesScreen;
import by.dragonsurvivalteam.dragonsurvival.server.containers.DragonContainer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;

/** A DS tab replaces the container screen without going through its onClose. */
final class DragonMenuExit {
    private record Pending(LocalPlayer player, ClientLevel level, DragonContainer menu) {}
    private Pending pending;

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void opening(ScreenEvent.Opening event) {
        var mc = Minecraft.getInstance();
        Screen next = event.getNewScreen();
        if (event.getCurrentScreen() instanceof DragonInventoryScreen inventory
                && (next instanceof DragonAbilityScreen || next instanceof DragonSpeciesScreen
                    || next instanceof DragonSkinsScreen || next instanceof DragonEmoteScreen)
                && mc.player != null && mc.player.containerMenu instanceof DragonContainer menu
                && menu == inventory.getMenu()) {
            pending = new Pending(mc.player,mc.level,menu);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public void tick(ClientTickEvent.Post event) {
        var original = pending;
        if (original == null) return;
        var mc = Minecraft.getInstance();
        var player = mc.player;
        // Object identity also guards menu id reuse. Never retry a delayed close.
        if (player != original.player || mc.level != original.level || !player.isAlive()
                || player.containerMenu != original.menu || mc.screen instanceof DragonInventoryScreen
                || mc.getConnection() == null) {
            pending = null;
        } else if (mc.screen == null && mc.getOverlay() == null) {
            pending = null;
            player.closeContainer();
        }
    }

    @SubscribeEvent
    public void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        pending = null;
    }
}
