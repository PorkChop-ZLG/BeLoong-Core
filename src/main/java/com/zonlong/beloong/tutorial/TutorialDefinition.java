package com.zonlong.beloong.tutorial;

import com.google.gson.*;
import java.util.*;
import net.minecraft.resources.ResourceLocation;

/** A lesson selects a result detector and a client guide. Neither can run a command. */
public record TutorialDefinition(String mode, Goal goal, List<Step> steps, String guide, int timeout) {
    public record Goal(String type, List<String> items, List<Trade> trades,
                       String ability, Integer slot, Integer fallback_slot, String advancement, String entity,
                       double[] spawn, double[] bounds, int grace_ticks, String retry_scene, boolean nonlethal_explosion) {
        public boolean contains(double x, double y, double z) {
            return bounds != null && x>=bounds[0] && x<=bounds[3] && y>=bounds[1] && y<=bounds[4] && z>=bounds[2] && z<=bounds[5];
        }
    }
    public record Step(String id, String target, String text, List<String> keys) {
        public Step { keys = keys == null ? List.of() : List.copyOf(keys); }
    }
    public record Trade(String category,String merchant,int count) {}
    private static final Set<String> TYPES = Set.of("dragon_flying","dragon_gliding","dragon","consume","purchase",
            "sell","craft","rejection","land","waystone","ability_cast","ability_slot","arena_combat","treasure_rest","treasure_wake","growth","curse");
    private static volatile Map<ResourceLocation,TutorialDefinition> entries = Map.of();

    public static Map<ResourceLocation,TutorialDefinition> parse(Map<ResourceLocation,JsonElement> files) {
        Map<ResourceLocation,TutorialDefinition> result = new HashMap<>();
        var gson = new Gson();
        files.forEach((id,json) -> {
            var d = gson.fromJson(json,TutorialDefinition.class);
            if (!Set.of("hint","guide","strict").contains(d.mode) || !TYPES.contains(d.goal.type)
                    || d.timeout < 0 || d.guide == null || !d.guide.matches("[a-z_]+")
                    || d.steps == null || d.steps.isEmpty()) throw new IllegalArgumentException("Bad tutorial " + id);
            Set<String> seen = new HashSet<>();
            for (var step : d.steps) {
                if (step.id == null || step.id.isBlank() || !seen.add(step.id) || step.target == null || step.target.isBlank()
                        || step.text == null || step.text.isBlank() || step.keys.size() > 2 || d.steps.size() > 64)
                    throw new IllegalArgumentException("Bad step in " + id);
            }
            if (Set.of("purchase","sell").contains(d.goal.type)) {
                if (d.goal.trades.size() != (d.goal.type.equals("sell") ? 1 : 2))
                    throw new IllegalArgumentException("Bad trade list in " + id);
                for (Trade t : d.goal.trades) {
                    if (t.category.isBlank() || !seen.add(t.merchant) || t.count < 1 || t.count > 999)
                        throw new IllegalArgumentException("Bad trade in " + id);
                }
            }
            if (Set.of("consume","craft","rejection").contains(d.goal.type)) {
                if (d.goal.items == null || d.goal.items.isEmpty()) throw new IllegalArgumentException("No items " + id);
                d.goal.items.forEach(ResourceLocation::parse);
            }
            var g = d.goal;
            if ("growth".equals(g.type)) {
                if (g.items == null || g.items.size()!=2 || d.timeout<=0 || g.items.getFirst().equals(g.items.getLast()))
                    throw new IllegalArgumentException("Growth requires two distinct items and a timeout");
                g.items.forEach(ResourceLocation::parse);
            }
            if ("curse".equals(g.type)) {
                ResourceLocation.parse(g.ability);
                ResourceLocation.parse(g.advancement);
            }
            if (Set.of("ability_cast","ability_slot","arena_combat").contains(g.type)) {
                if (g.ability == null || ResourceLocation.tryParse(g.ability)==null)
                    throw new IllegalArgumentException("Missing ability " + id);
                Integer slot = g.type.equals("ability_cast") ? g.fallback_slot : g.slot;
                if (!g.type.equals("arena_combat") && (slot==null || slot<0 || slot>=4))
                    throw new IllegalArgumentException("Invalid ability slot " + id);
            }
            if (g.type.equals("arena_combat") || g.type.equals("treasure_rest")) {
                if (g.bounds==null || g.bounds.length!=6 || !Arrays.stream(g.bounds).allMatch(Double::isFinite)
                        || !g.contains(g.bounds[0],g.bounds[1],g.bounds[2]))
                    throw new IllegalArgumentException("Invalid bounds " + id);
            }
            if (g.type.equals("arena_combat")) {
                if (g.spawn==null || g.spawn.length!=3 || !g.contains(g.spawn[0],g.spawn[1],g.spawn[2])
                        || g.grace_ticks<0 || g.entity==null || g.retry_scene==null || g.advancement==null)
                    throw new IllegalArgumentException("Invalid combat target " + id);
                ResourceLocation.parse(g.entity);
                ResourceLocation.parse(g.retry_scene);
                ResourceLocation.parse(g.advancement);
            }
            result.put(id,d);
        });
        return Map.copyOf(result);
    }
    public static void publish(Map<ResourceLocation,TutorialDefinition> next) { entries = next; }
    public static TutorialDefinition get(String id) {
        return id == null ? null : entries.get(ResourceLocation.parse(id));
    }
}
