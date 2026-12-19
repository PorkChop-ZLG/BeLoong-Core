package com.zonlong.beloong.treasure;

import by.dragonsurvivalteam.dragonsurvival.common.blocks.TreasureBlock;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.zonlong.beloong.network.TreasureSyncPayload;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.tags.TagKey;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.level.block.Block;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.TagsUpdatedEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.NotNull;

import java.util.*;

import static com.zonlong.beloong.BeLoongCore.LOGGER;

public class TreasureGrowthLoader extends SimpleJsonResourceReloadListener {
    public static final TreasureGrowthLoader INSTANCE = new TreasureGrowthLoader();

    private record Rule(ResourceLocation file, TreasureGrowthEntry entry) {}

    // 文件解析先于服务端标签绑定。绑定完成后才一次性替换扫描和提示共用的索引。
    private List<Rule> dragonRules = List.of();
    private List<Rule> otherRules = List.of();
    private Map<Block, TreasureGrowthEntry> dragonEntries = Map.of();
    private Map<Block, TreasureGrowthEntry> otherEntries = Map.of();

    private TreasureGrowthLoader() {
        super(new Gson(), "beloong/treasure_growth");
    }

    @Override
    protected void apply(@NotNull Map<ResourceLocation, JsonElement> files,
                         @NotNull ResourceManager manager, @NotNull ProfilerFiller profiler) {
        List<Rule> dragon = new ArrayList<>(), other = new ArrayList<>();
        new TreeMap<>(files).forEach((file, json) -> {
            if (!json.isJsonObject()) {
                LOGGER.error("[BeLoong] treasure: expected an object in {}", file);
                return;
            }
            json.getAsJsonObject().entrySet().forEach(group -> {
                String key = group.getKey();
                if (!group.getValue().isJsonArray() || !(key.equals("dragon_treasure") || key.equals("other_treasure"))) {
                    LOGGER.error("[BeLoong] treasure: invalid group {} in {}", key, file);
                    return;
                }
                var target = key.equals("dragon_treasure") ? dragon : other;
                for (var element : group.getValue().getAsJsonArray()) {
                    var result = TreasureGrowthEntry.parse(element);
                    result.error().ifPresent(error -> LOGGER.error("[BeLoong] treasure: {} in {}/{}: {}",
                            element, file, key, error.message()));
                    result.result().ifPresent(rule -> target.add(new Rule(file, rule)));
                }
            });
        });
        dragonRules = List.copyOf(dragon);
        otherRules = List.copyOf(other);
    }

    @SubscribeEvent
    public void bindTags(TagsUpdatedEvent event) {
        if (event.getUpdateCause() != TagsUpdatedEvent.UpdateCause.SERVER_DATA_LOAD) return;
        dragonEntries = expand(dragonRules, true);
        otherEntries = expand(otherRules, false);
        LOGGER.info("[BeLoong] treasure: {} dragon and {} other rules resolved to {} and {} blocks",
                dragonRules.size(), otherRules.size(), dragonEntries.size(), otherEntries.size());
    }

    private static Map<Block, TreasureGrowthEntry> expand(List<Rule> rules, boolean byLayer) {
        Map<Block, TreasureGrowthEntry> result = new HashMap<>();
        // 明确方块优先。其余按标签完整 ID 的字典序取首个命中。
        rules.stream().sorted(Comparator.comparing(r -> r.entry().tag().map(ResourceLocation::toString).orElse("")))
                .forEach(source -> {
                    var rule = source.entry();
                    if (rule.block().isPresent()) {
                        var id = rule.block().get();
                        BuiltInRegistries.BLOCK.getOptional(id).ifPresentOrElse(
                                block -> put(result, block, source, byLayer),
                                () -> LOGGER.warn("[BeLoong] treasure: unknown block {}", id));
                        return;
                    }
                    var id = rule.tag().orElseThrow();
                    var members = BuiltInRegistries.BLOCK.getTag(TagKey.create(Registries.BLOCK, id));
                    if (members.isEmpty() || members.get().size() == 0) {
                        LOGGER.warn("[BeLoong] treasure: missing or empty block tag #{}", id);
                        return;
                    }
                    members.get().forEach(holder -> put(result, holder.value(), source, byLayer));
                });
        return Map.copyOf(result);
    }

    private static void put(Map<Block, TreasureGrowthEntry> entries, Block block, Rule source, boolean byLayer) {
        var rule = source.entry();
        if (byLayer && !(block instanceof TreasureBlock)) {
            LOGGER.warn("[BeLoong] treasure: {}/dragon_treasure selector {} skipped non-pile block {}",
                    source.file(), rule.tag().map(tag -> "#" + tag).orElse("block"), BuiltInRegistries.BLOCK.getKey(block));
            return;
        }
        var previous = entries.putIfAbsent(block, rule);
        if (previous != null) {
            LOGGER.warn("[BeLoong] treasure: conflict for {}, keeping {} over {}", block, previous, rule);
        }
    }

    public Map<Block, TreasureGrowthEntry> getDragonEntries() {
        return dragonEntries;
    }

    public Map<Block, TreasureGrowthEntry> getOtherEntries() {
        return otherEntries;
    }

    @SubscribeEvent
    public void sync(OnDatapackSyncEvent event) {
        var entries = new ArrayList<TreasureSyncPayload.SyncedEntry>();
        dragonEntries.forEach((block, rule) -> entries.add(TreasureSyncPayload.SyncedEntry.of(block, rule, true)));
        otherEntries.forEach((block, rule) -> entries.add(TreasureSyncPayload.SyncedEntry.of(block, rule, false)));
        var packet = new TreasureSyncPayload(entries);
        event.getRelevantPlayers().forEach(player -> PacketDistributor.sendToPlayer(player, packet));
    }
}
