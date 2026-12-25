package com.zonlong.beloong.npcstory;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.zhenshiz.chatbox.data.ChatBoxDialogues;
import com.zhenshiz.chatbox.data.ChatBoxDialoguesLoader;
import com.zhenshiz.chatbox.utils.chatbox.JsonArrayMerge;
import com.zonlong.beloong.cg.CgRegistry;
import com.zonlong.beloong.compat.chatbox.SceneScript;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;

import java.io.IOException;
import java.util.*;
import java.util.stream.Collectors;

/** 剧情时间的剧本字段和指令共用同一组预设。null 继承上层，-1 显式跟随真实环境。 */
public final class StoryTimeData {
    private StoryTimeData() {}

    static final class Environment {
        Time time;
    }

    static final class Time {
        Integer value, moon_phase, legacy_value, start;
        int rate, day;

        int initial() {
            return day * StoryTimeClock.DAY + start;
        }

        int limit() {
            return day * StoryTimeClock.DAY + value;
        }
        int transition, restore_ticks;
        String restore;
    }

    static final class CgCue {
        String cg;
        int tick;
        Time time;
    }

    static final class PageCue {
        String group;
        int index;
        Time time;
    }

    private static final Map<String, Integer> TIMES = Map.of(
            "real", -1, "dawn", 22500, "sunrise", 23000, "morning", 1000,
            "noon", 6000, "afternoon", 9000, "sunset", 12000,
            "dusk", 13000, "night", 14000, "midnight", 18000);
    private static final Map<String, Integer> MOONS = Map.of("real", -1, "full", 0);

    public static int parseTime(String value) {
        return parseArgument(value, TIMES, 23999, "time");
    }

    public static int parseMoon(String value) {
        return parseArgument(value, MOONS, 7, "moon_phase");
    }

    private static int parseArgument(String value, Map<String, Integer> presets, int max, String path) {
        if (value != null && presets.containsKey(value)) return presets.get(value);
        return number(value, 0, max, path);
    }

    private static int number(String text, int min, int max, String path) {
        if (text != null && text.matches("[0-9]+")) {
            try {
                int value = Integer.parseInt(text);
                if (value >= min && value <= max) return value;
            } catch (NumberFormatException ignored) {
                // 溢出与越界给出同一条含剧本路径的错误。
            }
        }
        throw new IllegalArgumentException(path + " = " + text + " expected integer " + min + ".." + max);
    }

    // 在 Gson 绑定前严格检查 JSON 类型，只在本次解码的副本上将预设换算成整数。
    static void normalize(JsonObject json, Class<?> type, String path) {
        if (type == Time.class) {
            preset(json, "value", TIMES, 23999, path);
            preset(json, "moon_phase", MOONS, 7, path);
            if (json.has("transition")) integer(json, "transition", 0, path);
            if (json.has("rate")) {
                integer(json, "rate", 2, path);
                int rate = json.get("rate").getAsInt();
                if (json.has("start")) preset(json, "start", TIMES, 23999, path);
                if (json.has("day")) integer(json, "day", 0, path);
                if (json.has("legacy_value")) integer(json, "legacy_value", 0, path);
                if (!json.has("value") || json.get("value").getAsInt() < 0
                        || (rate != 2 && rate != 4)
                        || (rate == 4) != json.has("start")
                        || json.has("start") && (json.has("legacy_value") || json.get("start").getAsInt() < 0
                                || json.get("start").getAsInt() > json.get("value").getAsInt())
                        || json.has("day") && json.get("day").getAsInt() > StoryTimeClock.MAX_DAY
                        || json.has("legacy_value") && json.get("legacy_value").getAsInt() >= StoryTimeClock.DAY
                        || json.has("transition") && json.get("transition").getAsInt() != 0)
                    throw new IllegalArgumentException(path + " requires rate=4 with 0 <= start <= value or legacy rate=2, no transition");
            } else if (json.has("day") || json.has("legacy_value") || json.has("start")) {
                throw new IllegalArgumentException(path + " day/start/legacy_value requires rate");
            }
            if (json.has("restore_ticks")) integer(json, "restore_ticks", 1, path);
            if (json.has("restore")) text(json, "restore", path);
            return;
        }
        if (!json.has("time")) throw new IllegalArgumentException(path + ".time is missing");
        if (type == CgCue.class) {
            text(json, "cg", path);
            integer(json, "tick", 0, path);
        } else if (type == PageCue.class) {
            text(json, "group", path);
            integer(json, "index", 0, path);
        }
    }

    private static void preset(JsonObject json, String key, Map<String, Integer> names, int max, String path) {
        JsonElement value = json.get(key);
        if (value == null) return;
        if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber()) {
            number(value.getAsString(), 0, max, path + "." + key);
        } else if (value.isJsonPrimitive() && names.containsKey(value.getAsString())) {
            json.addProperty(key, names.get(value.getAsString()));
        } else {
            throw new IllegalArgumentException(path + "." + key + " invalid preset " + value);
        }
    }

    private static void text(JsonObject json, String key, String path) {
        JsonElement value = json.get(key);
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString() || value.getAsString().isBlank())
            throw new IllegalArgumentException(path + "." + key + " expected non-empty string, got " + value);
    }

    private static void integer(JsonObject json, String key, int min, String path) {
        JsonElement value = json.get(key);
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber())
            throw new IllegalArgumentException(path + "." + key + " expected integer, got " + value);
        number(value.getAsString(), min, Integer.MAX_VALUE, path + "." + key);
    }

    private static void checkTime(Time time, String path, NpcScripts.Line root, boolean stage) {
        if (time.rate != 0 && !stage) throw new IllegalArgumentException(path + " rate is only valid on stages");
        if (root == null) {
            if (time.restore != null || time.restore_ticks != 0)
                throw new IllegalArgumentException(path + " root only: restore=" + time.restore + ", restore_ticks=" + time.restore_ticks);
            return;
        }
        if (time.restore == null) time.restore = "instant";
        switch (time.restore) {
            case "instant" -> {}
            case "on_dimension_exit" -> {
                if (root.dimension == null)
                    throw new IllegalArgumentException(path + ".restore=on_dimension_exit requires dimension");
            }
            case "smooth" -> {
                if (time.restore_ticks == 0)
                    throw new IllegalArgumentException(path + ".restore_ticks required for smooth");
                return;
            }
            default -> throw new IllegalArgumentException(path + ".restore invalid: " + time.restore);
        }
        if (time.restore_ticks != 0)
            throw new IllegalArgumentException(path + ".restore_ticks=" + time.restore_ticks + " requires smooth");
    }

    static void validate(Map<String, NpcScripts.Line> stories, ResourceManager resources) {
        Map<ResourceLocation, SceneScript> scripts = new HashMap<>();
        Set<String> gifts = new HashSet<>();
        stories.forEach((name, line) -> {
            if (line.environment != null) checkTime(line.environment.time, name + ".environment.time", line, false);
            for (var stage : line.stages) {
                String path = name + ".stages[" + stage.id + "]";
                if (stage.environment != null) checkTime(stage.environment.time, path + ".environment.time", null, true);
                Set<CgPoint> points = new HashSet<>();
                for (int i = 0; i < stage.cg_time_cues.size(); i++) {
                    var cue = stage.cg_time_cues.get(i);
                    String field = path + ".cg_time_cues[" + i + "]";
                    checkTime(cue.time, field + ".time", null, false);
                    if (CgRegistry.byName(cue.cg).isEmpty())
                        throw new IllegalArgumentException(field + ".cg unknown: " + cue.cg);
                    if (!points.add(new CgPoint(cue.cg, cue.tick)))
                        throw new IllegalArgumentException(field + " duplicate cg=" + cue.cg + ", tick=" + cue.tick);
                }
                for (int i = 0; i < stage.hints.size(); i++) {
                    var hint = stage.hints.get(i);
                    if (hint.time_cues.isEmpty() && hint.page_actions.isEmpty()) continue;
                    String field = path + ".hints[" + i + "].time_cues";
                    var script = scripts.computeIfAbsent(NpcScripts.id(hint.chatbox), id -> load(resources, id, field));
                    script.validate(Set.copyOf(hint.endings));
                    validatePages(hint, script, field);
                    for (var payment : hint.page_actions) {
                        var page = new SceneScript.Page(payment.group,payment.index);
                        if (page.equals(SceneScript.START))
                            throw new IllegalArgumentException("Gift requires a confirmed transition " + page);
                        script.at(page);
                        for (var action : payment.actions)
                            if (!gifts.add(action.once)) throw new IllegalArgumentException("Duplicate gift key " + action.once);
                    }
                }
            }
        });
    }

    private record CgPoint(String cg, int tick) {}

    private static void validatePages(NpcScripts.Hint hint, SceneScript script, String field) {
        Set<SceneScript.Page> pages = new HashSet<>();
        for (int i = 0; i < hint.time_cues.size(); i++) {
            var cue = hint.time_cues.get(i);
            String path = field + "[" + i + "]";
            checkTime(cue.time, path + ".time", null, false);
            var page = new SceneScript.Page(cue.group, cue.index);
            if (!pages.add(page)) throw new IllegalArgumentException(path + " duplicate " + page);
            try {
                Objects.requireNonNull(script.at(page));
            } catch (RuntimeException e) {
                throw new IllegalArgumentException(path + " invalid " + page + " in " + script.id(), e);
            }
        }
    }

    // ChatBox 的重载监听器可能尚未替换全局表。只对本批有节点的剧本读取同一资源栈的最终文件。
    static SceneScript load(ResourceManager resources, ResourceLocation id, String field) {
        var file = FileToIdConverter.json("chatbox/dialogues").idToFile(id);
        try (var reader = resources.getResourceOrThrow(file).openAsReader()) {
            String json = JsonArrayMerge.process(reader.lines().collect(Collectors.joining("\n")));
            return new SceneScript(id, ChatBoxDialoguesLoader.GSON.fromJson(json, ChatBoxDialogues.class));
        } catch (IOException | RuntimeException e) {
            throw new IllegalArgumentException(field + " cannot load " + file, e);
        }
    }
}
