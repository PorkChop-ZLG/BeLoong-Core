package com.zonlong.beloong.lab;

import by.dragonsurvivalteam.dragonsurvival.registry.DSItems;
import by.dragonsurvivalteam.dragonsurvival.registry.data_components.DSDataComponents;
import by.dragonsurvivalteam.dragonsurvival.registry.data_components.DragonSoulData;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Development client only. Check the same menu on the two threads sharing one JVM. */
@EventBusSubscriber(modid = "beloong")
public final class ClientProbe {
    private static boolean started, checked;
    private static volatile boolean done;
    private static int ticks;

    private static ItemStack item() {
        var stack = new ItemStack(DSItems.DRAGON_SOUL);
        var tag = new CompoundTag();
        tag.putInt("value", 1);
        stack.set(DSDataComponents.DRAGON_SOUL.get(), new DragonSoulData(tag, new CompoundTag(), 1));
        return stack;
    }

    private static ItemStack read(Object menu, String field) throws Exception {
        var f = AbstractContainerMenu.class.getDeclaredField(field);
        f.setAccessible(true);
        Object value = f.get(menu);
        return (ItemStack) (value instanceof List<?> list ? list.getFirst() : value);
    }

    private static void check(Inventory inv, boolean expected) {
        try {
            var menu = ChestMenu.threeRows(1,inv);
            menu.getSlot(0).set(item());
            menu.setCarried(item());
            menu.broadcastChanges();
            var live = item();
            menu.getSlot(0).set(live);
            menu.setCarried(item());
            menu.broadcastChanges();
            for (String field : List.of("lastSlots", "remoteSlots", "remoteCarried")) {
                var snapshot = read(menu, field);
                var current = field.equals("remoteCarried") ? menu.getCarried() : live;
                var type = DSDataComponents.DRAGON_SOUL.get();
                if (!ItemStack.matches(current,snapshot) || snapshot == current
                        || (snapshot.get(type) == current.get(type)) != expected) throw new AssertionError(field);
            }
            System.out.println("SIDE_PASS " + Thread.currentThread().getName() + " shared=" + expected);
        } catch (Throwable error) {
            error.printStackTrace();
            System.out.println("SIDE_FAIL");
        }
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (++ticks > 4600 || done) {
            mc.stop();
            return;
        }
        if (!started && mc.getOverlay() == null && mc.screen != null && ticks > 150) {
            started = true;
            mc.options.pauseOnLostFocus = false;
            String name = "SoulDev" + System.currentTimeMillis();
            var settings = new LevelSettings(name, GameType.SURVIVAL, false, Difficulty.NORMAL, true,
                    new GameRules(), WorldDataConfiguration.DEFAULT);
            mc.createWorldOpenFlows().createFreshLevel(name, settings, new WorldOptions(1412712L, true, false),
                    WorldPresets::createNormalWorldDimensions, mc.screen);
        }
        var server = mc.getSingleplayerServer();
        if (!checked && mc.player != null && server != null) {
            var id = mc.player.getUUID();
            checked = true;
            check(mc.player.getInventory(), false);
            server.execute(() -> {
                check(server.getPlayerList().getPlayer(id).getInventory(), true);
                done = true;
            });
        }
    }
}
