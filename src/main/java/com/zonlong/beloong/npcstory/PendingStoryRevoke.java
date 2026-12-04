package com.zonlong.beloong.npcstory;

import com.zonlong.beloong.BeLoongCore;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** 服务端持久化记录。待撤回表示离线时删除了分身，等待重开表示进度已撤回。 */
public final class PendingStoryRevoke extends SavedData {
    private static final String FILE_ID = "beloong_pending_story_revoke";
    private static final String PENDING_KEY = "pending";
    private static final String WAITING_KEY = "waiting";
    private static final ResourceLocation LEGACY_STORY = ResourceLocation.fromNamespaceAndPath(BeLoongCore.MODID, "mo");
    private static final SavedData.Factory<PendingStoryRevoke> FACTORY =
            new SavedData.Factory<>(PendingStoryRevoke::new, PendingStoryRevoke::load, null);

    private final Map<UUID, Set<ResourceLocation>> pending = new HashMap<>();
    private final Map<UUID, Set<ResourceLocation>> waiting = new HashMap<>();

    private static PendingStoryRevoke load(CompoundTag tag, HolderLookup.Provider registries) {
        PendingStoryRevoke data = new PendingStoryRevoke();
        readStories(tag.getCompound(PENDING_KEY), data.pending);
        readStories(tag.getCompound(WAITING_KEY), data.waiting);

        // 旧存档只有 UUID，原先内置的唯一剧情是末。下次保存时统一写出按剧情区分的格式。
        ListTag legacy = tag.getList("players", Tag.TAG_STRING);
        for (int i = 0; i < legacy.size(); i++) {
            try {
                UUID player = UUID.fromString(legacy.getString(i));
                data.pending.computeIfAbsent(player, ignored -> new HashSet<>()).add(LEGACY_STORY);
            } catch (IllegalArgumentException ignored) {
                // 跳过损坏的 UUID。
            }
        }
        if (!legacy.isEmpty()) {
            data.setDirty();
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.put(PENDING_KEY, writeStories(this.pending));
        tag.put(WAITING_KEY, writeStories(this.waiting));
        return tag;
    }

    private static void readStories(CompoundTag tag, Map<UUID, Set<ResourceLocation>> destination) {
        for (String key : tag.getAllKeys()) {
            UUID player;
            try {
                player = UUID.fromString(key);
            } catch (IllegalArgumentException ignored) {
                continue;
            }
            ListTag ids = tag.getList(key, Tag.TAG_STRING);
            for (int i = 0; i < ids.size(); i++) {
                ResourceLocation story = ResourceLocation.tryParse(ids.getString(i));
                if (story != null) {
                    destination.computeIfAbsent(player, ignored -> new HashSet<>()).add(story);
                }
            }
        }
    }

    private static CompoundTag writeStories(Map<UUID, Set<ResourceLocation>> stories) {
        CompoundTag tag = new CompoundTag();
        stories.forEach((player, storyIds) -> {
            ListTag ids = new ListTag();
            for (ResourceLocation story : storyIds) {
                ids.add(StringTag.valueOf(story.toString()));
            }
            tag.put(player.toString(), ids);
        });
        return tag;
    }

    static void mark(MinecraftServer server, UUID player, EntityType<?> type) {
        PendingStoryRevoke data = getOrCreate(server);
        ResourceLocation story = BuiltInRegistries.ENTITY_TYPE.getKey(type);
        if (data.pending.computeIfAbsent(player, ignored -> new HashSet<>()).add(story)) {
            data.setDirty();
            BeLoongCore.LOGGER.info("[BeLoong] npc story '{}': player '{}' is offline and their double expired"
                    + " (queued settlement for the next login)", story, player);
        }
    }

    static Set<ResourceLocation> pendingFor(ServerPlayer player) {
        PendingStoryRevoke data = get(player.server);
        return data == null ? Set.of() : Set.copyOf(data.pending.getOrDefault(player.getUUID(), Set.of()));
    }

    static void settlePending(ServerPlayer player, EntityType<?> type, boolean eligibleToRestart) {
        PendingStoryRevoke data = get(player.server);
        UUID playerId = player.getUUID();
        ResourceLocation story = BuiltInRegistries.ENTITY_TYPE.getKey(type);
        if (data == null || !remove(data.pending, playerId, story)) {
            return;
        }
        if (eligibleToRestart) {
            data.waiting.computeIfAbsent(playerId, ignored -> new HashSet<>()).add(story);
        }
        data.setDirty();
    }

    static void markWaiting(ServerPlayer player, EntityType<?> type) {
        PendingStoryRevoke data = getOrCreate(player.server);
        ResourceLocation story = BuiltInRegistries.ENTITY_TYPE.getKey(type);
        if (data.waiting.computeIfAbsent(player.getUUID(), ignored -> new HashSet<>()).add(story)) {
            data.setDirty();
        }
    }

    public static boolean isWaiting(ServerPlayer player, EntityType<?> type) {
        PendingStoryRevoke data = get(player.server);
        return data != null && data.waiting.getOrDefault(player.getUUID(), Set.of())
                .contains(BuiltInRegistries.ENTITY_TYPE.getKey(type));
    }

    public static void clearWaiting(ServerPlayer player, EntityType<?> type) {
        PendingStoryRevoke data = get(player.server);
        if (data != null && remove(data.waiting, player.getUUID(), BuiltInRegistries.ENTITY_TYPE.getKey(type))) {
            data.setDirty();
        }
    }

    private static boolean remove(Map<UUID, Set<ResourceLocation>> entries, UUID player, ResourceLocation story) {
        Set<ResourceLocation> stories = entries.get(player);
        if (stories == null || !stories.remove(story)) {
            return false;
        }
        if (stories.isEmpty()) {
            entries.remove(player);
        }
        return true;
    }

    private static PendingStoryRevoke get(MinecraftServer server) {
        return server.overworld().getDataStorage().get(FACTORY, FILE_ID);
    }

    private static PendingStoryRevoke getOrCreate(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, FILE_ID);
    }
}
