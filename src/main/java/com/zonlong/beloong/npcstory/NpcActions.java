package com.zonlong.beloong.npcstory;

import com.zonlong.beloong.BeLoongCore;
import com.zonlong.beloong.cg.CgRegistry;
import com.zonlong.beloong.compat.viscriptshop.ShopCompat;
import com.zonlong.beloong.entity.NpcEntity;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import java.util.List;

import static com.zonlong.beloong.npcstory.NpcScripts.*;

/** 仅执行服务端剧本声明的动作。actor 缺省为说话对象，可指定本人的另一位演员。 */
final class NpcActions {
    static boolean run(ServerPlayer p, Entity speaker, List<Action> actions) {
        if (actions.isEmpty()) return true;
        try {
            for (Action a : actions) {
                if (a.once != null && StoryProgress.read(p,"once/" + a.once)) continue;
                Entity target = a.actor == null ? speaker : StoryProgress.actor(p,a.actor);
                NpcEntity npc = target instanceof NpcEntity n ? n : null;
                switch (a.type) {
                    case "read" -> StoryProgress.markRead(p,a.value);
                    case "command" -> p.server.getCommands().performPrefixedCommand(
                            p.createCommandSourceStack().withPermission(2).withSuppressedOutput(), a.value);
                    case "sound" -> p.playNotifySound(BuiltInRegistries.SOUND_EVENT.getOptional(id(a.value)).orElseThrow(),
                            SoundSource.PLAYERS,1,1);
                    case "chatbox" -> ScriptTalk.hint(p,"",a.value,"");
                    case "shop" -> {
                        if (!ShopCompat.isShopAvailable(a.value)) {
                            p.displayClientMessage(net.minecraft.network.chat.Component.translatable("beloong.shop.not_found",a.value),true);
                            return false;
                        }
                        ShopCompat.open(p,a.value);
                    }
                    case "look" -> {
                        if (!(target instanceof net.minecraft.world.entity.Mob mob)) return false;
                        mob.getLookControl().setLookAt(p, 45, 30);
                    }
                    default -> {
                        if (npc == null) return false;
                        switch (a.type) {
                            case "retry" -> npc.retryWaypoint();
                            case "route" -> npc.setRoute(id(a.value));
                            case "stop_route" -> npc.clearRoute();
                            case "emote" -> npc.setEmote(a.value);
                            case "stop_emote" -> npc.clearEmote();
                            case "teleport" -> {
                                npc.clearRoute();
                                npc.teleportTo(a.position[0],a.position[1],a.position[2]);
                            }
                            case "effect" -> npc.addEffect(new MobEffectInstance(
                                    BuiltInRegistries.MOB_EFFECT.getHolder(id(a.value)).orElseThrow(),
                                    a.duration,a.amplifier,false,a.particles));
                            case "cg" -> {
                                if (CgRegistry.byName(a.value).orElseThrow().play(p,npc) == 0) return false;
                            }
                            default -> throw new IllegalArgumentException(a.type);
                        }
                    }
                }
                if (a.once != null) StoryProgress.markRead(p,"once/" + a.once);
            }
            return true;
        } catch (RuntimeException e) {
            BeLoongCore.LOGGER.error("[BeLoong] NPC action failed for {}",p.getUUID(),e);
            return false;
        }
    }
}
