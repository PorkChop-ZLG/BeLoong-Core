package com.zonlong.beloong.npcstory;

import com.google.gson.*;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import com.zonlong.beloong.BeLoongCore;
import com.zonlong.beloong.cg.CgRegistry;
import com.zonlong.beloong.route.NpcRoute;
import net.minecraft.server.ServerAdvancementManager;
import net.minecraft.resources.FileToIdConverter;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import java.io.IOException;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.entity.EntityType;

import java.util.*;

/** 剧本和角色放在同一次重载中。全部引用通过后才替换，避免混用新旧幕。 */
public final class NpcScripts extends SimplePreparableReloadListener<NpcScripts.Batch> {
    private static final Gson GSON = new Gson();
    record PrologueBinding(ResourceLocation start, String name) {
        static PrologueBinding from(Map<String, Line> stories) {
            PrologueBinding result = null;
            for (var entry : stories.entrySet()) {
                Line line = entry.getValue();
                if (!line.prologue) continue;
                require(result == null, "Duplicate prologue");
                result = new PrologueBinding(id(line.start), entry.getKey());
            }
            return result;
        }
    }

    private record Snapshot(Map<ResourceLocation, NpcRoute> routes, Map<String, Line> lines,
                            Map<EntityType<?>, List<Role>> roles, double radius, PrologueBinding prologue) {}
    private static final Snapshot EMPTY = new Snapshot(Map.of(), Map.of(), Map.of(), 0, null);
    private static volatile Snapshot current = EMPTY;
    static String prologueFor(ResourceLocation start) {
        var binding = current.prologue;
        return binding != null && binding.start.equals(start) ? binding.name : null;
    }
    static Map<String, Line> lines() { return current.lines; }
    static Map<EntityType<?>, List<Role>> roles() { return current.roles; }
    static double radius() { return current.radius; }
    public static Map<ResourceLocation, NpcRoute> routes() { return current.routes; }
    static boolean available() { return current != EMPTY; }
    static void clear() { current = EMPTY; }

    private final ServerAdvancementManager advancements;
    private final Map<ResourceLocation, NpcRoute> candidate = new TreeMap<>();

    public NpcScripts(ServerAdvancementManager advancements) {
        this.advancements = advancements;
    }

    private Map<ResourceLocation, com.zonlong.beloong.tutorial.TutorialDefinition> lessons = Map.of();

    record Batch(Map<ResourceLocation, JsonElement> scripts, Map<ResourceLocation, JsonElement> routes,
                 Map<ResourceLocation,JsonElement> lessons, List<String> errors) {}

    @Override
    protected Batch prepare(ResourceManager resources, ProfilerFiller profiler) {
        List<String> errors = new ArrayList<>();
        return new Batch(scan(resources, "beloong/npc_script", errors),
                scan(resources, "beloong/npc_route", errors), scan(resources, "beloong/tutorial",errors), errors);
    }

    // 原版 scanDirectory 遇到语法错误会跳过文件，不能据此判断整批是否完整。
    private static Map<ResourceLocation, JsonElement> scan(ResourceManager manager, String path, List<String> errors) {
        var converter = FileToIdConverter.json(path);
        Map<ResourceLocation, JsonElement> files = new TreeMap<>();
        converter.listMatchingResources(manager).forEach((file, resource) -> {
            try (var reader = new JsonReader(resource.openAsReader())) {
                JsonElement json = GSON.getAdapter(JsonElement.class).read(reader);
                require(reader.peek() == JsonToken.END_DOCUMENT, "Trailing data");
                require(json != null && json.isJsonObject(), "Expected JSON object");
                files.put(converter.fileToId(file), json);
            } catch (IOException | RuntimeException e) {
                errors.add(file + ": " + e);
            }
        });
        return files;
    }

    static final class Book {
        Map<String, Line> stories = Map.of();
        List<Role> roles = List.of();
    }

    static final class Line {
        String actor, start, after, dimension;
        boolean prologue;
        StoryTimeData.Environment environment;
        List<Stage> stages;
        // Built once on the loading thread. The ordered list still owns progression.
        private transient Map<String,Stage> byId = Map.of();
        void indexStages() {
            var index = new HashMap<String,Stage>();
            for (Stage stage : stages) {
                if (index.put(stage.id,stage) != null) throw new IllegalArgumentException("Duplicate stage " + stage.id);
            }
            byId = Map.copyOf(index);
        }
        Stage at(String id) {
            return id == null ? null : byId.get(id);
        }
    }

    static final class Stage {
        String id, result, history, event, route, mirror, tutorial, cutscene, cutscene_actor;
        boolean hold, soul_use, narration, evacuate, route_after_flight;
        Trial trial;
        int delay;
        StoryTimeData.Environment environment;
        List<StoryTimeData.CgCue> cg_time_cues = List.of();
        boolean arrival;
        int[] waystone;
        Boolean dragon;
        double[] area;
        List<Action> enter = List.of(), finish = List.of();
        List<Hint> hints = List.of();
    }

    static final class Trial {
        String entity, advancement, ready_result;
        double[] spawn, bounds, watch, landing;
        int ticks;
    }

    static final class PageActions {
        String group;
        int index;
        List<Action> actions = List.of();
    }

    static final class Hint {
        List<PageActions> page_actions = List.of();
        String chatbox;
        List<Action> enter = List.of();
        List<StoryTimeData.PageCue> time_cues = List.of();
        int delay, waypoint;
        double radius;
        boolean required;
        List<String> endings = List.of("finish");
        boolean arrival;
    }

    static final class Role {
        String entity, name, tag, icon = "talk", right = "off", root = "start";
        double range = 5;
        boolean key = true, prompt = true, require_topic = true;
        Map<String, Node> nodes;
    }

    static final class Node {
        String speaker;
        boolean reply_first;
        List<String> pages;
        List<Choice> choices = List.of();
        List<Action> enter = List.of();
    }

    static final class Choice {
        String text, next, result, story, stage, read, chatbox, icon = "talk";
        boolean direct, automatic;
        String trial_phase;
        Map<String,String> branches = Map.of();
        Condition when;
        List<Action> actions = List.of();
    }

    static final class Condition {
        String advancement, dimension, item, species, read, completed;
        Boolean dragon, stalled;
        Double growth_min, growth_max;
        boolean negate;
    }

    static final class Action {
        String type, value, actor, once;
        double[] position;
        int duration = 100, amplifier, count;
        boolean particles;
    }

    static ResourceLocation id(String name) {
        return ResourceLocation.parse(name);
    }

    static EntityType<?> type(String name) {
        return BuiltInRegistries.ENTITY_TYPE.getOptional(id(name)).orElseThrow(
                () -> new IllegalArgumentException("Unknown actor " + name));
    }

    private static final Codec<Book> CODEC = Codec.PASSTHROUGH.comapFlatMap(input -> {
        try {
            JsonElement json = input.convert(JsonOps.INSTANCE).getValue().deepCopy();
            checkKeys(json, Book.class, "$");
            return DataResult.success(GSON.fromJson(json, Book.class));
        } catch (RuntimeException e) {
            return DataResult.error(e::toString);
        }
    }, book -> new com.mojang.serialization.Dynamic<>(JsonOps.INSTANCE, GSON.toJsonTree(book)));

    // 拼错条件字段可能误开放后续剧情。仅允许声明的字段以及 _comment。
    private static void checkKeys(JsonElement json, java.lang.reflect.Type target, String path) {
        require(!json.isJsonNull(), "Null field " + path);
        if (target instanceof java.lang.reflect.ParameterizedType collection) {
            var args = collection.getActualTypeArguments();
            if (collection.getRawType() == List.class) {
                if (!json.isJsonArray()) throw new IllegalArgumentException(path + " expected array, got " + json);
                int index = 0;
                for (var item : json.getAsJsonArray()) {
                    String label = args[0] == Stage.class && item.isJsonObject() && item.getAsJsonObject().has("id")
                            ? " " + item.getAsJsonObject().get("id") : "";
                    checkKeys(item, args[0], path + "[" + index++ + label + "]");
                }
            } else {
                for (var item : json.getAsJsonObject().entrySet())
                    checkKeys(item.getValue(), args[1], path + "." + item.getKey());
            }
        } else if (target instanceof Class<?> c && (c.getEnclosingClass() == NpcScripts.class
                || c.getEnclosingClass() == StoryTimeData.class)) {
            if (!json.isJsonObject()) throw new IllegalArgumentException(path + " expected object, got " + json);
            for (var field : json.getAsJsonObject().entrySet()) {
                if (field.getKey().equals("_comment")) continue;
                try {
                    var declared = c.getDeclaredField(field.getKey());
                    if (java.lang.reflect.Modifier.isTransient(declared.getModifiers()))
                        throw new NoSuchFieldException(field.getKey());
                    checkKeys(field.getValue(), declared.getGenericType(), path + "." + field.getKey());
                } catch (NoSuchFieldException e) {
                    throw new IllegalArgumentException("Unknown field " + path + "." + field.getKey() + " = " + field.getValue());
                }
            }
            if (c.getEnclosingClass() == StoryTimeData.class) StoryTimeData.normalize(json.getAsJsonObject(), c, path);
        } else if (target == boolean.class || target == Boolean.class) {
            require(json.getAsJsonPrimitive().isBoolean(), "Expected boolean");
        }
    }

    private static void require(boolean valid, String message) {
        if (!valid) throw new IllegalArgumentException(message);
    }

    private void actions(List<Action> list) {
        for (Action a : list) {
            if (a.actor != null) type(a.actor);
            switch (a.type) {
                case "give_item" -> require(a.once != null && !a.once.isBlank() && a.count > 0 && a.count <= 4096
                        && BuiltInRegistries.ITEM.containsKey(id(a.value)) && !a.value.equals("minecraft:air"), "Invalid item gift " + a.value);
                case "teleport" -> require(a.position != null && a.position.length == 3, "Expected xyz");
                case "rations", "coins", "stop_route", "stop_emote", "look", "retry" -> {}
                case "route" -> route(a.value);
                case "effect" -> require(BuiltInRegistries.MOB_EFFECT.containsKey(id(a.value)) &&
                        a.duration > 0 && a.amplifier >= 0, "Invalid effect");
                case "cg" -> require(CgRegistry.byName(a.value).isPresent(), "Unknown CG " + a.value);
                case "sound" -> require(BuiltInRegistries.SOUND_EVENT.containsKey(id(a.value)), "Unknown sound " + a.value);
                case "chatbox" -> id(a.value);
                case "read", "command", "shop", "emote" -> require(!a.value.isBlank(), "Missing action value");
                default -> throw new IllegalArgumentException("Unknown action " + a.type);
            }
        }
    }

    private void route(String name) {
        require(candidate.containsKey(id(name)), "Unknown route " + name);
    }

    private void validate(String name, Line line, Map<String, Line> stories) {
        id(name);
        if (line.actor != null) type(line.actor);
        if (line.start != null) advancement(line.start, false);
        if (line.dimension != null) id(line.dimension);
        Set<String> seen = new HashSet<>();
        for (String next = name; next != null; next = stories.get(next).after) {
            require(stories.containsKey(next) && seen.add(next), "Invalid story dependency " + next);
        }
        require(!line.stages.isEmpty(), "Empty story " + name);
        line.indexStages();
        for (Stage s : line.stages) {
            require(s.id.matches("[a-z0-9_.-]+") && !s.id.equals("done"), "Invalid stage " + s.id);
            int special = (s.trial!=null?1:0)+(s.narration?1:0)+(s.evacuate?1:0)+(s.soul_use?1:0);
            require(special==0 || special==1 && line.prologue && PrologueExit.NAME.equals(name) && !s.hold, "Invalid prologue objective "+s.id);
            if (s.evacuate) require(s==line.stages.getLast() && s.hints.stream().anyMatch(h->h.required
                    && "beloong:prologue/evacuation".equals(h.chatbox)), "Missing evacuation scene");
            if (s.narration) require("alarm".equals(s.id), "Invalid alarm stage");
            if (s.soul_use) require("soul_use".equals(s.id), "Invalid soul stage");
            if (s.trial!=null) {
                Trial t=s.trial;
                require("retry_trial".equals(s.result) && t.ticks>0 && "minecraft:iron_golem".equals(t.entity), "Invalid trial");
                require("ready_trial".equals(t.ready_result), "Missing trial confirmation");
                type(t.entity);
                advancement(t.advancement,false);
                require(t.bounds!=null && t.bounds.length==6 && Arrays.stream(t.bounds).allMatch(Double::isFinite), "Invalid trial bounds");
                for (double[] point : new double[][]{t.spawn,t.watch,t.landing}) {
                    require(point!=null && point.length==3, "Invalid trial point");
                    for(int k=0;k<3;k++) require(point[k]>=t.bounds[k] && point[k]<=t.bounds[k+3], "Trial point outside arena");
                }
            }
            require(s.narration || s.soul_use || s.result != null || s.event != null || s.area != null || s.history != null ||
                    s.dragon != null || s.arrival || s.hold || s.cutscene != null || s.tutorial != null
                    || s.hints.stream().anyMatch(h -> h.required), "Missing objective " + s.id);
            require(s.delay >= 0 && (!s.hold || s == line.stages.getLast()), "Invalid delay/hold " + s.id);
            if (s.cutscene != null) {
                require(CgRegistry.byName(s.cutscene).isPresent(), "Unknown cutscene " + s.cutscene);
                type(s.cutscene_actor);
            }
            if (s.tutorial != null) require(lessons.containsKey(id(s.tutorial)), "Unknown tutorial " + s.tutorial);
            if (s.area != null) {
                require(line.dimension != null && s.area.length == 6, "Area needs dimension and six coordinates");
                for (int i = 0; i < 3; i++) require(s.area[i] <= s.area[i+3], "Inverted bounds");
            }
            if (s.history != null) advancement(s.history, false);
            if (s.event != null) advancement(s.event, true);
            if (s.mirror != null) advancement(s.mirror, false);
            require(s.waystone == null || s.waystone.length == 3 && s.event != null && line.dimension != null,
                    "Waystone requires base xyz, dimension and a use event");
            if (s.route != null) {
                require(line.actor != null, "Route requires actor");
                route(s.route);
                require(line.dimension == null || candidate.get(id(s.route)).dimension().equals(id(line.dimension)),
                        "Wrong route dimension " + s.route);
            }
            require(!s.arrival || s.route != null, "Arrival requires route");
            require(!s.route_after_flight || s.route != null && "beloong:prologue/glide".equals(s.tutorial),
                    "Flight-gated route requires the gliding lesson");
            for (Hint h : s.hints) {
                require(h.chatbox != null && h.delay >= 0 && h.waypoint >= 0 && h.radius >= 0
                        && (h.radius == 0 || s.waystone != null), "Invalid hint");
                require(!(h.arrival || h.waypoint > 0) || s.route != null, "Missing hint route");
                require(!h.endings.isEmpty() && h.endings.stream().allMatch(e -> e.matches("[a-z0-9_.-]+")),
                        "Invalid scene endings");
                id(h.chatbox);
                actions(h.enter);
                for (var page : h.page_actions) {
                    require(page.group != null && !page.group.isBlank() && page.index >= 0 && !page.actions.isEmpty()
                            && page.actions.stream().allMatch(action -> "give_item".equals(action.type)), "Invalid page gift");
                    actions(page.actions);
                }
            }
            actions(s.enter);
            actions(s.finish);
        }
        if (line.prologue) require("beloong:mo".equals(line.actor) && "beloong:npc/root".equals(line.start),
                "Invalid prologue actor or start");
    }

    private void advancement(String name, boolean hidden) {
        var holder = advancements.get(id(name));
        require(holder != null, "Unknown advancement " + name);
        require(!hidden || holder.value().display().isEmpty(), "Expected hidden event " + name);
    }

    // 只检查静态路径。运行时物品、形态等条件由玩家达成，不能在重载时假定为真或假。
    private static boolean reachable(Role role, String story, Stage stage, String result) {
        if (!role.key && role.right.equals("off")) return false;
        var todo = new ArrayDeque<String>();
        Set<String> seen = new HashSet<>();
        todo.add(role.root);
        while (!todo.isEmpty()) {
            String node = todo.removeFirst();
            if (!seen.add(node)) continue;
            for (Choice c : role.nodes.get(node).choices) {
                if (story.equals(c.story) && !stage.id.equals(c.stage)) continue;
                if (stage.trial != null && story.equals(c.story)
                        && "ready".equals(c.trial_phase) != result.equals(stage.trial.ready_result)) continue;
                for (String target : c.branches.values()) if (!target.equals("$back")) todo.add(target);
                if (c.result != null && story.equals(c.story)) {
                    if (result.equals(c.result)) return true;
                    continue;
                }
                if (c.next != null && !c.next.equals("$back")) todo.add(c.next);
            }
        }
        return false;
    }

    static boolean validOutcome(Stage stage, Choice choice) {
        String expected = stage.result;
        if (stage.trial != null) {
            if ("ready".equals(choice.trial_phase)) expected = stage.trial.ready_result;
            else if (!"retry".equals(choice.trial_phase)) return false;
        } else if (choice.trial_phase != null) return false;
        return choice.result == null || choice.result.equals(expected);
    }

    private void validate(Role role, Map<String, Line> stories) {
        require(role.range >= 1 && role.range <= 12 && role.nodes.containsKey(role.root), "Invalid role " + role.entity);
        require(Set.of("off","any","empty_hand").contains(role.right), "Invalid right click policy");
        for (Node node : role.nodes.values()) {
            require(node.reply_first == node.pages.isEmpty() && node.pages.size() <= 64 && node.choices.size() <= 128,
                    "Invalid pages or choices");
            if (node.reply_first) require(node.choices.stream().anyMatch(c -> !c.automatic
                    && (c.next != null || c.result != null)), "Initial reply missing");
            actions(node.enter);
            Set<String> direct = new HashSet<>();
            for (Choice c : node.choices) {
                if (c.direct) require(node == role.nodes.get(role.root) && c.story != null &&
                        direct.add(c.story + "/" + c.stage + "/" + c.trial_phase)
                        && (c.next != null || !c.actions.isEmpty()), "Invalid direct entry");
                if (c.automatic) require(!node.reply_first && node.choices.size() == 1 && (c.result != null || c.next != null) && !c.direct,
                        "Automatic completion needs a unique result");
            }
            for (Choice c : node.choices) {
                require(c.text != null && (c.next == null || c.next.equals("$back") ||
                        role.nodes.containsKey(c.next)), "Unknown target " + c.next);
                if (c.story != null || c.stage != null || c.result != null || c.trial_phase != null) {
                    Line line = stories.get(c.story);
                    Stage s = line == null ? null : line.at(c.stage);
                    require(s != null && validOutcome(s,c), "Invalid story choice " + c.text);
                }
                if (c.when != null) {
                    Condition w = c.when;
                    if (w.stalled != null) require(c.story != null,"Missing guide story");
                    if (w.advancement != null) advancement(w.advancement, false);
                    if (w.item != null) require(BuiltInRegistries.ITEM.containsKey(id(w.item)), "Unknown item");
                    if (w.completed != null) require(stories.containsKey(w.completed), "Unknown prerequisite");
                }
                if (c.chatbox != null) id(c.chatbox);
                for (var branch : c.branches.entrySet()) {
                    require(c.chatbox != null && !branch.getKey().equals("finish") &&
                            branch.getKey().matches("[a-z0-9_.-]+") && (role.nodes.containsKey(branch.getValue())
                            || branch.getValue().equals("$back")), "Invalid scene branch " + branch);
                }
                actions(c.actions);
            }
        }
    }

    @Override
    protected void apply(Batch batch, ResourceManager resources, ProfilerFiller profiler) {
        Map<String, Line> stories = new LinkedHashMap<>();
        List<Role> all = new ArrayList<>();
        Map<EntityType<?>, List<Role>> index = new HashMap<>();
        PrologueBinding prologue;
        try {
            require(batch.errors.isEmpty(), String.join(", ", batch.errors));
            candidate.clear();
            lessons = com.zonlong.beloong.tutorial.TutorialDefinition.parse(batch.lessons);
            for (var entry : batch.routes.entrySet()) {
                var route = NpcRoute.CODEC.parse(JsonOps.INSTANCE, entry.getValue()).getOrThrow(
                        error -> new IllegalArgumentException(entry.getKey() + ": " + error));
                require(!route.waypoints().isEmpty(), "Empty route " + entry.getKey());
                candidate.put(entry.getKey(), route);
            }
            for (var entry : batch.scripts.entrySet()) {
                Book book = CODEC.parse(JsonOps.INSTANCE, entry.getValue()).getOrThrow(
                        error -> new IllegalArgumentException(entry.getKey() + ": " + error));
                book.stories.forEach((name, line) -> require(stories.put(name, line) == null, "Duplicate " + name));
                all.addAll(book.roles);
            }
            stories.forEach((name,line) -> validate(name, line, stories));
            for (var lesson : lessons.values()) {
                var goal = lesson.goal();
                if ("curse".equals(goal.type()) || "growth".equals(goal.type())) advancement(goal.advancement(),false);
                if (goal.type().equals("arena_combat")) {
                    type(goal.entity());
                    advancement(goal.advancement(),false);
                    StoryTimeData.load(resources,id(goal.retry_scene()),"retry_scene").validate(Set.of("finish"));
                }
            }
            StoryTimeData.validate(stories, resources);
            prologue = PrologueBinding.from(stories);
            for (Role role : all) {
                validate(role, stories);
                var variants = index.computeIfAbsent(type(role.entity), ignored -> new ArrayList<>());
                require(variants.stream().noneMatch(v -> Objects.equals(v.tag, role.tag)), "Duplicate role " + role.entity);
                variants.add(role);
            }
            index.replaceAll((key, variants) -> variants.stream()
                    .sorted(Comparator.comparing(r -> r.tag == null)).toList());
            Set<String> events = new HashSet<>();
            stories.forEach((name, line) -> {
                for (Stage stage : line.stages) {
                    if (stage.event != null) require(events.add(stage.event), "Shared event " + stage.event);
                    if (stage.result != null) require(all.stream().anyMatch(role -> reachable(role, name, stage, stage.result)),
                            "Unreachable outcome " + name + "/" + stage.id + "/" + stage.result);
                    if (stage.trial != null) require(all.stream().anyMatch(role -> reachable(role,name,stage,stage.trial.ready_result)),
                            "Unreachable confirmation " + name + "/" + stage.id);
                }
            });
        } catch (RuntimeException e) {
            BeLoongCore.LOGGER.error("[BeLoong] NPC scripts: rejected reload, keeping previous definitions", e);
            return;
        }
        com.zonlong.beloong.tutorial.TutorialDefinition.publish(lessons);
        current = new Snapshot(Map.copyOf(candidate), Collections.unmodifiableMap(stories),
                Map.copyOf(index), all.stream().mapToDouble(r -> r.range).max().orElse(0), prologue);
        BeLoongCore.LOGGER.info("[BeLoong] NPC scripts: loaded {} stories, {} roles and {} routes",
                stories.size(), all.size(), candidate.size());
    }
}
