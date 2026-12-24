package com.zonlong.beloong.client;

import com.zonlong.beloong.client.tutorial.TutorialOverlay;
import com.zonlong.beloong.tutorial.TutorialPayload;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.network.PacketDistributor;
import java.util.UUID;

public final class TutorialBridge {
    private static UUID current;
    private static boolean shop;
    private static int sequence;
    public static void receive(TutorialPayload msg) {
        current = msg.guide().isEmpty() ? null : msg.visit();
        TutorialOverlay.ability(msg.ability(),msg.slot());
        TutorialOverlay.configure(msg.steps());
        TutorialOverlay.update(msg.guide(),msg.first(),msg.second());
        if (shop && current != null && !msg.guide().equals("sword_slot")) shopOpened();
    }
    public static void clear() {
        current = null;
        shop = false;
        sequence = 0;
        TutorialOverlay.configure(java.util.List.of());
        TutorialOverlay.update("",0,0);
    }
    public static void shopClosed() { update(false); }
    public static void shopOpened() { update(true); }
    private static void update(boolean open) {
        shop = open;
        skillWindow(open);
    }
    public static void skillWindow(boolean open) {
        if (current != null && Minecraft.getInstance().getConnection() != null)
            PacketDistributor.sendToServer(new TutorialPayload.Window(current,open,++sequence));
    }
}
