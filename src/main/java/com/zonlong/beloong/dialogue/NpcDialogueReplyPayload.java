package com.zonlong.beloong.dialogue;

import com.zonlong.beloong.BeLoongCore;
import com.zonlong.beloong.Config;
import com.zonlong.beloong.compat.chatbox.ChatBoxBridge;
import com.zonlong.beloong.compat.viscriptshop.ShopCompat;
import com.zonlong.beloong.entity.NpcEntity;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.Optional;

/**
 * 玩家选择回复或关闭对话时发送。ChatBox 的目标由服务端对话数据决定。
 *
 * @param entityId   被右键实体的网络 ID
 * @param openId     服务端下发的会话编号
 * @param replyIndex 选项在对话数据中的原始下标，留空表示关闭会话
 */
public record NpcDialogueReplyPayload(int entityId, int openId, Optional<Integer> replyIndex) implements CustomPacketPayload {

    public static final Type<NpcDialogueReplyPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(BeLoongCore.MODID, "npc_dialogue_reply"));

    public static final StreamCodec<RegistryFriendlyByteBuf, NpcDialogueReplyPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT, NpcDialogueReplyPayload::entityId,
                    ByteBufCodecs.VAR_INT, NpcDialogueReplyPayload::openId,
                    ByteBufCodecs.optional(ByteBufCodecs.VAR_INT), NpcDialogueReplyPayload::replyIndex,
                    NpcDialogueReplyPayload::new
            ).mapStream(buf -> (ByteBuf) buf);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    /** 在服务端主线程校验并消费会话，再执行一次已确认的回复。 */
    public static void handleServer(NpcDialogueReplyPayload payload, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer player)) {
            return;
        }

        if (payload.openId() < 0) {
            com.zonlong.beloong.npcstory.ScriptTalk.reply(player,payload);
            return;
        }
        try {
            if (payload.replyIndex().isPresent() && Config.NpcDialogue.enabled.get()) {
                handleReply(payload, player);
            }
        } finally {
            // The client closes on submit even if conditions have changed and the reply is rejected.
            NpcDialogueSession.cancel(player, payload.openId());
        }
    }

    private static void handleReply(NpcDialogueReplyPayload payload, ServerPlayer player) {
        if (!player.isAlive()) {
            return;
        }

        Entity entity = player.serverLevel().getEntity(payload.entityId());
        if (entity == null || !entity.isAlive()) {
            return;
        }
        NpcDialogueSession.Open session = NpcDialogueSession.match(player, entity, payload.openId());
        if (session == null) {
            return;
        }
        if (entity instanceof NpcEntity gateNpc && !gateNpc.isTalkableBy(player)) {
            return;
        }

        NpcDialogueEntry entry = NpcDialogueLoader.INSTANCE.get(entity.getType());
        int index = payload.replyIndex().get();
        if (entry == null || index < 0 || index >= entry.replies().size()) {
            return;
        }

        NpcDialogueEntry.Reply reply = entry.replies().get(index);
        // 热重载可能改动同一下标的回复，进度也可能在打开对话后改变。
        if (!reply.equals(session.replies().get(index)) || !NpcDialogueStage.visible(player, reply)) {
            return;
        }
        // 两种动作二选一（数据加载期已保证）：打开 ChatBox，或打开服务端商店。
        if (reply.openShop().isPresent()) {
            String shopId = reply.openShop().get();
            if (!ShopCompat.isShopAvailable(shopId)) {
                player.displayClientMessage(Component.translatable("beloong.shop.not_found", shopId), true);
                return;
            }
            if (!NpcDialogueSession.consume(player, session)) {
                return;
            }
            stopEmoteIfRequested(reply, entity);
            ShopCompat.open(player, shopId);
            return;
        }

        ResourceLocation chatbox = reply.chatbox().orElse(null);
        String group = reply.group().orElse(null);
        if (chatbox == null || group == null) {
            // validate() 已排除；这里只防御旧数据/手改存档。
            return;
        }
        // ChatBox 的页序号缺省为第 0 页。
        int page = reply.index().orElse(0);

        if (!ChatBoxBridge.canOpen(chatbox, group, page) || !NpcDialogueSession.consume(player, session)) {
            return;
        }
        stopEmoteIfRequested(reply, entity);
        // ChatBox 可以在打开时以玩家身份分派路线。
        LastDialogueNpc.remember(player, entity);
        ChatBoxBridge.open(player, chatbox, group, page);
    }

    private static void stopEmoteIfRequested(NpcDialogueEntry.Reply reply, Entity entity) {
        if (reply.stopEmote() && entity instanceof NpcEntity npc) {
            npc.clearEmote();
        }
    }
}
