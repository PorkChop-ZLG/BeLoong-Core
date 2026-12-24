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
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;

import static com.zonlong.beloong.npcstory.NpcScripts.*;

/** 仅执行服务端剧本声明的动作。actor 缺省为说话对象，可指定本人的另一位演员。 */
final class NpcActions {
    enum Outcome { SUCCESS, WAIT, FAILED }

    // 每次只在动作确认成功后记录下一步。失败保留断点，整个列表成功后才释放。
    static Outcome run(ServerPlayer p, Entity speaker, List<Action> actions, CompoundTag state,
                       String slot, UUID visit) {
        String key = "step/" + slot;
        try {
            for (int i = state.getInt(key); i < actions.size(); i++) {
                Action a = actions.get(i);
                if (a.once == null || !StoryProgress.read(p,"once/" + a.once)) {
                    Outcome outcome = execute(p,speaker,a,visit);
                    if (outcome != Outcome.SUCCESS) {
                        if (outcome == Outcome.FAILED) {
                            BeLoongCore.LOGGER.warn("[BeLoong] NPC action {} failed for {} at {} #{}",
                                    a.type,p.getUUID(),slot,i);
                        }
                        return outcome;
                    }
                    if (a.once != null) StoryProgress.markRead(p,"once/" + a.once);
                }
                state.putInt(key,i+1);
            }
            state.remove(key);
            return Outcome.SUCCESS;
        } catch (RuntimeException e) {
            BeLoongCore.LOGGER.error("[BeLoong] NPC action failed for {} at {} #{}",p.getUUID(),slot,state.getInt(key),e);
            return Outcome.FAILED;
        }
    }

    private static Outcome execute(ServerPlayer p, Entity speaker, Action a, UUID visit) {
        Entity target = a.actor == null ? speaker : StoryProgress.actor(p,a.actor);
        NpcEntity npc = target instanceof NpcEntity n ? n : null;
        switch (a.type) {
            case "read" -> StoryProgress.markRead(p,a.value);
            case "command" -> {
                // 取消、语法错误或没有成功执行的分支均不消耗 once。
                boolean[] success = {false};
                var source = p.createCommandSourceStack().withPermission(2).withSuppressedOutput()
                        .withCallback((ok, value) -> success[0] |= ok);
                p.server.getCommands().performPrefixedCommand(source,a.value);
                if (!success[0]) return Outcome.FAILED;
            }
            case "sound" -> p.playNotifySound(BuiltInRegistries.SOUND_EVENT.getOptional(id(a.value)).orElseThrow(),
                    SoundSource.PLAYERS,1,1);
            case "chatbox" -> {
                if (ScenePlayback.playing(p)) return Outcome.WAIT;
                if (!ScenePlayback.start(p,"",a.value,() -> true,java.util.Set.of("finish"),
                        result -> {},() -> {})) return Outcome.FAILED;
            }
            case "give_item" -> {
                var item = BuiltInRegistries.ITEM.get(id(a.value));
                int remaining = a.count;
                while (remaining > 0) {
                    var stack = item.getDefaultInstance();
                    int amount = Math.min(remaining, Math.max(1,stack.getMaxStackSize()));
                    stack.setCount(amount);
                    remaining -= amount;
                    p.getInventory().add(stack);
                    if (!stack.isEmpty()) p.drop(stack,false);
                }
                p.containerMenu.broadcastChanges();
            }
            case "coins" -> {
                com.viscriptshop.util.ViScriptShopServerUtil.addMoney(p,100);
                p.displayClientMessage(net.minecraft.network.chat.Component.translatable("beloong.tutorial.paid"),false);
            }
            case "rations" -> {
                var inv = p.getInventory();
                var gifts = List.of("ds_aether_addon:dim_sum","ds_aether_addon:morning_tea").stream()
                        .map(key -> new net.minecraft.world.item.ItemStack(BuiltInRegistries.ITEM.getOptional(id(key)).orElseThrow()))
                        .toList();
                long slots = gifts.stream().filter(item -> inv.getSlotWithRemainingSpace(item) < 0).count();
                if (inv.items.stream().filter(net.minecraft.world.item.ItemStack::isEmpty).count() < slots) {
                    p.displayClientMessage(net.minecraft.network.chat.Component.translatable("beloong.tutorial.full"),true);
                    return Outcome.WAIT;
                }
                for (var item : gifts) inv.add(item);
                p.containerMenu.broadcastChanges();
            }
            case "shop" -> {
                if (!ShopCompat.isShopAvailable(a.value)) {
                    p.displayClientMessage(net.minecraft.network.chat.Component.translatable("beloong.shop.not_found",a.value),true);
                    return Outcome.FAILED;
                }
                ShopCompat.open(p,a.value);
            }
            case "look" -> {
                if (!(target instanceof net.minecraft.world.entity.Mob mob)) return Outcome.FAILED;
                mob.getLookControl().setLookAt(p, 45, 30);
            }
            default -> {
                if (npc == null || StoryProgress.expired(npc)) return Outcome.FAILED;
                if (switch (a.type) {
                    case "route", "stop_route", "retry", "teleport" -> !StoryProgress.canMove(p,npc,visit);
                    default -> false;
                }) return Outcome.WAIT;
                switch (a.type) {
                    case "retry" -> {
                        if (npc.needsRouteHelp()) npc.retryWaypoint();
                    }
                    case "route" -> npc.setRoute(id(a.value),visit);
                    case "stop_route" -> npc.clearRoute();
                    case "emote" -> npc.setEmote(a.value);
                    case "stop_emote" -> npc.clearEmote();
                    case "teleport" -> {
                        npc.clearRoute();
                        npc.teleportTo(a.position[0],a.position[1],a.position[2]);
                    }
                    case "effect" -> {
                        if (!npc.addEffect(new MobEffectInstance(
                                BuiltInRegistries.MOB_EFFECT.getHolder(id(a.value)).orElseThrow(),
                                a.duration,a.amplifier,false,a.particles))) return Outcome.FAILED;
                    }
                    case "cg" -> {
                        if (CgRegistry.byName(a.value).orElseThrow().play(p,npc) == 0) return Outcome.FAILED;
                    }
                    default -> throw new IllegalArgumentException(a.type);
                }
            }
        }
        return Outcome.SUCCESS;
    }
}
