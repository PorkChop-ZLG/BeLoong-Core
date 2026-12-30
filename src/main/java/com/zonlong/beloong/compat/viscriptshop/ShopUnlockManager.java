package com.zonlong.beloong.compat.viscriptshop;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.viscriptshop.util.ViScriptShopServerUtil;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.entity.player.AdvancementEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import org.jetbrains.annotations.NotNull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Predicate;

/**
 * 数据驱动的「进度 -> ViScriptShop 阶段标记」通用同步器。
 *
 * <p>从 {@code data/<namespace>/beloong/shop_unlocks/*.json} 读取规则，每条规则将若干原版进度
 * （任意一个达成即满足）映射到一个 ViScriptShop {@code stage flag}。
 *
 * <p>触发通道：
 * <ul>
 *   <li>{@link AdvancementEvent.AdvancementEarnEvent}：达成匹配进度时即时授标；</li>
 *   <li>{@link PlayerEvent.PlayerLoggedInEvent}：登录时按已达成进度补齐缺失标记（兼容旧存档/防掉标）；</li>
 *   <li>{@link OnDatapackSyncEvent}：{@code /reload} 后为在线玩家补齐新规则对应的标记；</li>
 *   <li>{@link #syncPlayer(ServerPlayer)}：开店生成快照前顺手兜底。</li>
 * </ul>
 */
public final class ShopUnlockManager extends SimpleJsonResourceReloadListener {
    public static final ShopUnlockManager INSTANCE = new ShopUnlockManager();

    private static final Logger LOGGER = LoggerFactory.getLogger("BeLoong");
    private static final Gson GSON = new Gson();
    private static final String DIRECTORY = "beloong/shop_unlocks";

    public record Rule(String flag, List<ResourceLocation> advancements) {}

    public record Snapshot(List<Rule> rules, Map<ResourceLocation, List<String>> byAdvancement) {
        static final Snapshot EMPTY = new Snapshot(List.of(), Map.of());
    }

    private volatile Snapshot snapshot = Snapshot.EMPTY;

    private ShopUnlockManager() {
        super(GSON, DIRECTORY);
    }

    @Override
    protected void apply(@NotNull Map<ResourceLocation, JsonElement> files,
                         @NotNull ResourceManager manager,
                         @NotNull ProfilerFiller profiler) {
        Snapshot parsed = parseFiles(files);
        this.snapshot = parsed;
        LOGGER.info("[BeLoong] shop_unlocks: loaded {} rules covering {} advancements from {} files",
                parsed.rules().size(), parsed.byAdvancement().size(), files.size());
    }

    static Snapshot parseFiles(Map<ResourceLocation, JsonElement> files) {
        if (files == null || files.isEmpty()) {
            return Snapshot.EMPTY;
        }
        Map<String, Set<ResourceLocation>> merged = new LinkedHashMap<>();
        new TreeMap<>(files).forEach((file, json) -> {
            if (json == null || !json.isJsonObject()) {
                LOGGER.error("[BeLoong] shop_unlocks: expected JSON object in {}", file);
                return;
            }
            JsonObject root = json.getAsJsonObject();
            JsonElement rulesEl = root.get("rules");
            if (rulesEl == null || !rulesEl.isJsonArray()) {
                LOGGER.error("[BeLoong] shop_unlocks: missing 'rules' array in {}", file);
                return;
            }
            int index = 0;
            for (JsonElement element : rulesEl.getAsJsonArray()) {
                int currentIndex = index++;
                if (element == null || !element.isJsonObject()) {
                    LOGGER.error("[BeLoong] shop_unlocks: rules[{}] is not an object in {}", currentIndex, file);
                    continue;
                }
                JsonObject obj = element.getAsJsonObject();
                String flag = readNonBlankString(obj, "flag");
                if (flag == null) {
                    LOGGER.error("[BeLoong] shop_unlocks: rules[{}] missing non-blank 'flag' in {}", currentIndex, file);
                    continue;
                }
                List<ResourceLocation> advs = readAdvancements(obj, file, currentIndex);
                if (advs.isEmpty()) {
                    LOGGER.error("[BeLoong] shop_unlocks: rules[{}] for flag '{}' has no valid advancements in {}",
                            currentIndex, flag, file);
                    continue;
                }
                merged.computeIfAbsent(flag, k -> new LinkedHashSet<>()).addAll(advs);
            }
        });
        if (merged.isEmpty()) {
            return Snapshot.EMPTY;
        }
        List<Rule> rules = new ArrayList<>(merged.size());
        Map<ResourceLocation, Set<String>> reverse = new LinkedHashMap<>();
        for (Map.Entry<String, Set<ResourceLocation>> entry : merged.entrySet()) {
            String flag = entry.getKey();
            List<ResourceLocation> advList = List.copyOf(entry.getValue());
            rules.add(new Rule(flag, advList));
            for (ResourceLocation adv : advList) {
                reverse.computeIfAbsent(adv, k -> new LinkedHashSet<>()).add(flag);
            }
        }
        Map<ResourceLocation, List<String>> byAdvancement = new LinkedHashMap<>(reverse.size());
        for (Map.Entry<ResourceLocation, Set<String>> entry : reverse.entrySet()) {
            byAdvancement.put(entry.getKey(), List.copyOf(entry.getValue()));
        }
        return new Snapshot(List.copyOf(rules), Map.copyOf(byAdvancement));
    }

    private static String readNonBlankString(JsonObject obj, String key) {
        JsonElement el = obj.get(key);
        if (el == null || !el.isJsonPrimitive() || !el.getAsJsonPrimitive().isString()) {
            return null;
        }
        String value = el.getAsString().trim();
        return value.isEmpty() ? null : value;
    }

    private static List<ResourceLocation> readAdvancements(JsonObject obj, ResourceLocation file, int ruleIndex) {
        Set<ResourceLocation> result = new LinkedHashSet<>();
        JsonElement single = obj.get("advancement");
        if (single != null) {
            parseAdvancementId(single, file, ruleIndex, result);
        }
        JsonElement list = obj.get("advancements");
        if (list != null) {
            if (!list.isJsonArray()) {
                LOGGER.error("[BeLoong] shop_unlocks: rules[{}] 'advancements' is not an array in {}", ruleIndex, file);
            } else {
                for (JsonElement item : list.getAsJsonArray()) {
                    parseAdvancementId(item, file, ruleIndex, result);
                }
            }
        }
        return List.copyOf(result);
    }

    private static void parseAdvancementId(JsonElement element, ResourceLocation file,
                                           int ruleIndex, Set<ResourceLocation> target) {
        if (element == null || !element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
            LOGGER.warn("[BeLoong] shop_unlocks: rules[{}] non-string advancement entry in {}", ruleIndex, file);
            return;
        }
        String raw = element.getAsString().trim();
        ResourceLocation parsed = ResourceLocation.tryParse(raw);
        if (parsed == null) {
            LOGGER.warn("[BeLoong] shop_unlocks: rules[{}] invalid advancement id '{}' in {}", ruleIndex, raw, file);
            return;
        }
        target.add(parsed);
    }

    static List<String> flagsToGrantOnEarn(Snapshot current,
                                           ResourceLocation earnedAdvancement,
                                           Predicate<String> hasFlag) {
        List<String> candidates = current.byAdvancement().get(earnedAdvancement);
        if (candidates == null || candidates.isEmpty()) {
            return List.of();
        }
        List<String> toGrant = new ArrayList<>();
        for (String flag : candidates) {
            if (!hasFlag.test(flag)) {
                toGrant.add(flag);
            }
        }
        return toGrant;
    }

    static List<String> flagsToGrantOnSync(Snapshot current,
                                           Predicate<String> hasFlag,
                                           Predicate<ResourceLocation> hasAdvancement) {
        if (current.rules().isEmpty()) {
            return List.of();
        }
        List<String> toGrant = new ArrayList<>();
        for (Rule rule : current.rules()) {
            if (hasFlag.test(rule.flag())) {
                continue;
            }
            for (ResourceLocation adv : rule.advancements()) {
                if (hasAdvancement.test(adv)) {
                    toGrant.add(rule.flag());
                    break;
                }
            }
        }
        return toGrant;
    }

    /** 检查并补齐玩家当前所有已满足进度的商店阶段标记。 */
    public static void syncPlayer(ServerPlayer player) {
        if (player == null) {
            return;
        }
        Snapshot current = INSTANCE.snapshot;
        if (current.rules().isEmpty()) {
            return;
        }
        List<String> toGrant = flagsToGrantOnSync(
                current,
                flag -> ViScriptShopServerUtil.hasStageFlag(player, flag),
                adv -> hasEarnedAdvancement(player, adv));
        for (String flag : toGrant) {
            ViScriptShopServerUtil.addStageFlag(player, flag);
            LOGGER.debug("[BeLoong] shop_unlocks: granted flag '{}' to {} during sync",
                    flag, player.getGameProfile().getName());
        }
    }

    private static boolean hasEarnedAdvancement(ServerPlayer player, ResourceLocation advId) {
        AdvancementHolder holder = player.server.getAdvancements().get(advId);
        return holder != null && player.getAdvancements().getOrStartProgress(holder).isDone();
    }

    @SubscribeEvent
    public void onAdvancementEarn(AdvancementEvent.AdvancementEarnEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        ResourceLocation earnedId = event.getAdvancement().id();
        List<String> toGrant = flagsToGrantOnEarn(
                this.snapshot,
                earnedId,
                flag -> ViScriptShopServerUtil.hasStageFlag(player, flag));
        for (String flag : toGrant) {
            ViScriptShopServerUtil.addStageFlag(player, flag);
            LOGGER.debug("[BeLoong] shop_unlocks: granted flag '{}' to {} on advancement {}",
                    flag, player.getGameProfile().getName(), earnedId);
        }
    }

    @SubscribeEvent
    public void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            syncPlayer(player);
        }
    }

    @SubscribeEvent
    public void onDatapackSync(OnDatapackSyncEvent event) {
        // event.getPlayer() == null 表示服务端 /reload 同步给全部在线玩家；单人登录由 onPlayerLoggedIn 兜底。
        if (event.getPlayer() == null) {
            event.getRelevantPlayers().forEach(ShopUnlockManager::syncPlayer);
        }
    }
}
