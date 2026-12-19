package com.zonlong.beloong.treasure;

import by.dragonsurvivalteam.dragonsurvival.registry.attachments.TreasureRestData;
import com.zonlong.beloong.network.TreasureRangePayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.DustParticleOptions;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.joml.Vector3f;

import java.util.List;

@EventBusSubscriber(value = Dist.CLIENT)
public final class TreasurePreview {
    private static final int HOLD = 200, FADE = 40, PERIOD = 8;
    private static final DustParticleOptions GOLD = new DustParticleOptions(new Vector3f(1, 0.72f, 0.06f), 1.15f);
    private static final DustParticleOptions CORNER = new DustParticleOptions(new Vector3f(1, 0.86f, 0.22f), 1.7f);
    private static TreasureRangePayload range;
    private static ClientLevel world;
    private static int age;

    public static void receive(TreasureRangePayload packet) {
        if (packet.radius() < 1 || packet.radius() > TreasureRangeLoader.MAX_RADIUS) {
            clear();
            return;
        }
        if (range == null || range.radius() != packet.radius()) age = 0;
        range = packet;
        world = Minecraft.getInstance().level;
    }

    private static void clear() {
        range = null;
        world = null;
    }

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        clear();
        ClientTreasureCache.INSTANCE.loadFromSync(List.of());
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (range == null) return;
        var mc = Minecraft.getInstance();
        if (mc.player == null || world == null || mc.level != world || !mc.player.isAlive()
                || !TreasureRestData.getData(mc.player).isResting()) {
            clear();
            return;
        }
        if (mc.isPaused() || age >= HOLD + FADE) return;
        int r = range.radius();
        int x = range.center().getX() - r, y = range.center().getY() - r, z = range.center().getZ() - r;
        int side = 2 * r + 1;
        // 每条棱按半格采样，分批补充；端点由八个顶点单独绘制。
        for (int i = 0; i < 4; i++) {
            int a = (i & 1) * side, b = (i >> 1) * side;
            if (age % PERIOD == 0) {
                spawn(CORNER, x + a, y + b, z);
                spawn(CORNER, x + a, y + b, z + side);
            }
            for (int step = 1 + age % PERIOD; step < 2 * side; step += PERIOD) {
                double offset = step * 0.5;
                spawn(GOLD, x + offset, y + a, z + b);
                spawn(GOLD, x + a, y + offset, z + b);
                spawn(GOLD, x + a, y + b, z + offset);
            }
        }
        age++;
    }

    private static void spawn(DustParticleOptions dust, double x, double y, double z) {
        if (age >= HOLD && world.random.nextInt(FADE) < age - HOLD) return;
        world.addParticle(dust, x, y, z, 0, 0, 0);
    }
}
