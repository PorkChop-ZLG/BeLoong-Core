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
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** 当前剧情轮次、离线超时凭据、待创建分身和等待重开的服务端存档。 */
public final class PendingStoryRevoke extends SavedData {
    private static final String FILE_ID = "beloong_pending_story_revoke";
    private static final String PENDING_KEY = "pending";
    private static final String WAITING_KEY = "waiting";
    private static final String ROUNDS_KEY = "rounds";
    private static final String REMOVALS_KEY = "removals";
    private static final String DEFERRED_KEY = "deferred_creation";
    private static final ResourceLocation LEGACY_STORY = ResourceLocation.fromNamespaceAndPath(BeLoongCore.MODID, "mo");
    private static final SavedData.Factory<PendingStoryRevoke> FACTORY =
            new SavedData.Factory<>(PendingStoryRevoke::new, PendingStoryRevoke::load, null);

    private record StoryKey(UUID player, ResourceLocation story) {
        static StoryKey of(UUID player, EntityType<?> type) {
            return new StoryKey(player, BuiltInRegistries.ENTITY_TYPE.getKey(type));
        }

        void writeTo(CompoundTag tag) {
            tag.putUUID("player", player);
            tag.putString("story", story.toString());
        }

        @Nullable
        static StoryKey read(CompoundTag tag) {
            ResourceLocation story = ResourceLocation.tryParse(tag.getString("story"));
            return tag.hasUUID("player") && story != null ? new StoryKey(tag.getUUID("player"), story) : null;
        }
    }

    record Round(UUID id, UUID actor, boolean completed) {
        boolean matches(Removal removal) {
            return id.equals(removal.round()) && actor.equals(removal.actor());
        }
    }

    record Removal(UUID round, UUID actor) {}

    // 旧待撤回只记录玩家和类型，缺少可验证的轮次。保留供管理员核对，不用于自动撤回。
    private final Map<UUID, Set<ResourceLocation>> legacyPending = new HashMap<>();
    private final Map<UUID, Set<ResourceLocation>> waiting = new HashMap<>();
    private final Map<StoryKey, Round> rounds = new HashMap<>();
    private final Map<StoryKey, Removal> removals = new HashMap<>();
    private final Map<StoryKey, ResourceLocation> deferred = new HashMap<>();

    private static PendingStoryRevoke load(CompoundTag tag, HolderLookup.Provider registries) {
        PendingStoryRevoke data = new PendingStoryRevoke();
        readStories(tag.getCompound(PENDING_KEY), data.legacyPending);
        readStories(tag.getCompound(WAITING_KEY), data.waiting);
        readAssignments(tag.getList(ROUNDS_KEY, Tag.TAG_COMPOUND), (key, entry) -> {
            if (entry.hasUUID("round") && entry.hasUUID("actor") && entry.contains("completed", Tag.TAG_BYTE)) {
                data.rounds.put(key, new Round(entry.getUUID("round"), entry.getUUID("actor"), entry.getBoolean("completed")));
            }
        });
        readAssignments(tag.getList(REMOVALS_KEY, Tag.TAG_COMPOUND), (key, entry) -> {
            if (entry.hasUUID("round") && entry.hasUUID("actor")) {
                data.removals.put(key, new Removal(entry.getUUID("round"), entry.getUUID("actor")));
            }
        });
        readAssignments(tag.getList(DEFERRED_KEY, Tag.TAG_COMPOUND), (key, entry) -> {
            ResourceLocation start = ResourceLocation.tryParse(entry.getString("start"));
            if (start != null) {
                data.deferred.put(key, start);
            }
        });

        // 旧存档只有 UUID，原先内置的唯一剧情是末。下次保存时统一写出按剧情区分的格式。
        ListTag legacy = tag.getList("players", Tag.TAG_STRING);
        for (int i = 0; i < legacy.size(); i++) {
            try {
                UUID player = UUID.fromString(legacy.getString(i));
                data.legacyPending.computeIfAbsent(player, ignored -> new HashSet<>()).add(LEGACY_STORY);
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
        tag.put(PENDING_KEY, writeStories(this.legacyPending));
        tag.put(WAITING_KEY, writeStories(this.waiting));
        tag.put(ROUNDS_KEY, writeAssignments(this.rounds, (entry, round) -> {
            entry.putUUID("round", round.id());
            entry.putUUID("actor", round.actor());
            entry.putBoolean("completed", round.completed());
        }));
        tag.put(REMOVALS_KEY, writeAssignments(this.removals, (entry, removal) -> {
            entry.putUUID("round", removal.round());
            entry.putUUID("actor", removal.actor());
        }));
        tag.put(DEFERRED_KEY, writeAssignments(this.deferred, (entry, start) -> entry.putString("start", start.toString())));
        return tag;
    }

    private static void readAssignments(ListTag entries, java.util.function.BiConsumer<StoryKey, CompoundTag> read) {
        for (int i = 0; i < entries.size(); i++) {
            CompoundTag entry = entries.getCompound(i);
            StoryKey key = StoryKey.read(entry);
            if (key != null) {
                read.accept(key, entry);
            }
        }
    }

    private static <T> ListTag writeAssignments(Map<StoryKey, T> assignments,
                                                 java.util.function.BiConsumer<CompoundTag, T> write) {
        ListTag entries = new ListTag();
        assignments.forEach((key, value) -> {
            CompoundTag entry = new CompoundTag();
            key.writeTo(entry);
            write.accept(entry, value);
            entries.add(entry);
        });
        return entries;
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

    @Nullable
    static Round current(MinecraftServer server, UUID player, EntityType<?> type) {
        PendingStoryRevoke data = get(server);
        return data == null ? null : data.rounds.get(StoryKey.of(player, type));
    }

    static Round registerActor(ServerPlayer player, EntityType<?> type, UUID actor, boolean completed) {
        PendingStoryRevoke data = getOrCreate(player.server);
        StoryKey key = StoryKey.of(player.getUUID(), type);
        Round existing = data.rounds.get(key);
        if (existing != null) {
            return existing;
        }
        Round round = new Round(UUID.randomUUID(), actor, completed);
        data.rounds.put(key, round);
        data.deferred.remove(key);
        data.setDirty();
        return round;
    }

    static void setCompleted(ServerPlayer player, EntityType<?> type, boolean completed) {
        PendingStoryRevoke data = get(player.server);
        StoryKey key = StoryKey.of(player.getUUID(), type);
        Round round = data == null ? null : data.rounds.get(key);
        if (round != null && round.completed() != completed) {
            data.rounds.put(key, new Round(round.id(), round.actor(), completed));
            data.setDirty();
        }
    }

    static void clearRound(ServerPlayer player, EntityType<?> type) {
        PendingStoryRevoke data = get(player.server);
        if (data == null) {
            return;
        }
        StoryKey key = StoryKey.of(player.getUUID(), type);
        boolean changed = data.deferred.remove(key) != null;
        changed |= data.rounds.remove(key) != null;
        changed |= data.removals.remove(key) != null;
        if (changed) {
            data.setDirty();
        }
    }

    static boolean markExpired(MinecraftServer server, UUID player, EntityType<?> type, UUID actor) {
        PendingStoryRevoke data = getOrCreate(server);
        StoryKey key = StoryKey.of(player, type);
        Round round = data.rounds.get(key);
        if (round == null || round.completed() || !round.actor().equals(actor)) {
            return false;
        }
        Removal removal = new Removal(round.id(), actor);
        if (!removal.equals(data.removals.put(key, removal))) {
            data.setDirty();
            BeLoongCore.LOGGER.info("[BeLoong] npc story '{}': player '{}' is offline and their double expired"
                    + " (queued settlement for the next login)", key.story(), player);
        }
        return true;
    }

    static Map<ResourceLocation, Removal> pendingFor(ServerPlayer player) {
        PendingStoryRevoke data = get(player.server);
        return data == null ? Map.of() : data.entriesFor(player, data.removals);
    }

    static boolean hasPending(ServerPlayer player, EntityType<?> type) {
        PendingStoryRevoke data = get(player.server);
        return data != null && data.removals.containsKey(StoryKey.of(player.getUUID(), type));
    }

    static Set<ResourceLocation> legacyPendingFor(ServerPlayer player) {
        PendingStoryRevoke data = get(player.server);
        return data == null ? Set.of() : Set.copyOf(data.legacyPending.getOrDefault(player.getUUID(), Set.of()));
    }

    static void settlePending(ServerPlayer player, EntityType<?> type, Removal removal, boolean eligibleToRestart) {
        PendingStoryRevoke data = get(player.server);
        StoryKey key = StoryKey.of(player.getUUID(), type);
        if (data == null || !data.removals.remove(key, removal)) {
            return;
        }
        Round round = data.rounds.get(key);
        if (eligibleToRestart && round != null && round.matches(removal)) {
            data.rounds.remove(key);
            data.waiting.computeIfAbsent(key.player(), ignored -> new HashSet<>()).add(key.story());
        }
        data.setDirty();
    }

    static void deferCreation(ServerPlayer player, EntityType<?> type, ResourceLocation start) {
        PendingStoryRevoke data = getOrCreate(player.server);
        StoryKey key = StoryKey.of(player.getUUID(), type);
        if (!data.rounds.containsKey(key) && !start.equals(data.deferred.put(key, start))) {
            data.setDirty();
        }
    }

    static Map<ResourceLocation, ResourceLocation> deferredFor(ServerPlayer player) {
        PendingStoryRevoke data = get(player.server);
        return data == null ? Map.of() : data.entriesFor(player, data.deferred);
    }

    static void clearDeferred(ServerPlayer player, EntityType<?> type) {
        PendingStoryRevoke data = get(player.server);
        if (data != null && data.deferred.remove(StoryKey.of(player.getUUID(), type)) != null) {
            data.setDirty();
        }
    }

    private <T> Map<ResourceLocation, T> entriesFor(ServerPlayer player, Map<StoryKey, T> entries) {
        if (entries.isEmpty()) {
            return Map.of();
        }
        Map<ResourceLocation, T> byStory = new HashMap<>();
        entries.forEach((key, value) -> {
            if (key.player().equals(player.getUUID())) {
                byStory.put(key.story(), value);
            }
        });
        return byStory;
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
