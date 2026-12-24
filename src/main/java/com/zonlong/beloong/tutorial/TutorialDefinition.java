package com.zonlong.beloong.tutorial;

import com.google.gson.*;
import java.util.*;
import net.minecraft.resources.ResourceLocation;

/** A lesson selects a result detector and a client guide. Neither can run a command. */
public record TutorialDefinition(String mode, Goal goal, List<Step> steps, String guide, int timeout) {
    public record Goal(String type, List<String> items, List<Trade> trades) {}
    public record Step(String id, String target, String text, List<String> keys) {
        public Step { keys = keys == null ? List.of() : List.copyOf(keys); }
    }
    public record Trade(String category,String merchant,int count) {}
    private static final Set<String> TYPES = Set.of("dragon_flying","dragon_gliding","dragon","consume","purchase",
            "sell","craft","rejection","land","waystone");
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
            result.put(id,d);
        });
        return Map.copyOf(result);
    }
    public static void publish(Map<ResourceLocation,TutorialDefinition> next) { entries = next; }
    public static TutorialDefinition get(String id) {
        return id == null ? null : entries.get(ResourceLocation.parse(id));
    }
}
