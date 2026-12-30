package com.zonlong.beloong.ability;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class SkillBalanceTest {
    private static JsonObject read(String name) throws IOException {
        return JsonParser.parseString(Files.readString(Path.of(
                "src/main/resources/data/beloong/dragonsurvival/dragon_ability", name + ".json"))).getAsJsonObject();
    }

    private static JsonObject effect(JsonObject skill) {
        return skill.getAsJsonArray("actions").get(0).getAsJsonObject()
                .getAsJsonObject("target_selection").getAsJsonObject("applied_effects")
                .getAsJsonArray("entity_effect").get(0).getAsJsonObject();
    }

    private static double at(JsonObject field, int index) {
        return switch (field.get("type").getAsString()) {
            case "minecraft:linear" -> field.get("base").getAsDouble() + index * field.get("per_level_above_first").getAsDouble();
            case "minecraft:lookup" -> field.getAsJsonArray("values").get(index).getAsDouble();
            default -> throw new AssertionError(field);
        };
    }

    @Test void channel() throws IOException {
        var skill = read("life_heal");
        var activation = skill.getAsJsonObject("activation");
        assertEquals("dragonsurvival:channeled", activation.get("activation_type").getAsString());
        assertEquals(100, activation.get("cast_time").getAsInt());
        assertEquals(1200, activation.get("cooldown").getAsInt());
        assertEquals(10, skill.getAsJsonArray("actions").get(0).getAsJsonObject().get("trigger_rate").getAsInt());
        var upgrade = skill.getAsJsonObject("upgrade");
        assertEquals(6, upgrade.get("maximum_level").getAsInt());
        var drain = activation.getAsJsonObject("continuous_mana_cost");
        assertEquals("ticking", drain.get("type").getAsString());
        double[] healing = {1.25, 2.5, 5, 15, 30, 50};
        for (int i = 0; i < healing.length; i++) {
            assertEquals(Math.max(10, 50*i), at(upgrade.getAsJsonObject("growth_requirement"), i));
            assertEquals(healing[i], at(effect(skill).getAsJsonObject("heal_amount"), i));
            assertEquals(healing[i]/10, at(activation.getAsJsonObject("initial_mana_cost"), i));
            assertEquals(healing[i]/100, at(drain.getAsJsonObject("amount"), i));
        }
    }

    @Test void execute() throws IOException {
        var skill = read("execute");
        var activation = skill.getAsJsonObject("activation");
        var effect = effect(skill);
        assertEquals("dragonsurvival:passive", activation.get("activation_type").getAsString());
        assertFalse(effect.has("cooldown"), "Only activation owns the timer");
        assertEquals("beloong:execute", activation.getAsJsonObject("trigger").get("trigger_type").getAsString());
        var upgrade = skill.getAsJsonObject("upgrade");
        assertEquals(16, upgrade.get("maximum_level").getAsInt());
        for (int i = 0; i < 16; i++) {
            assertEquals(150 + 10*i, at(upgrade.getAsJsonObject("growth_requirement"), i));
            assertEquals(5 + i, at(effect.getAsJsonObject("threshold"), i));
            assertEquals(2400 - 80*i, at(activation.getAsJsonObject("cooldown"), i));
            assertEquals(999999, at(effect.getAsJsonObject("damage"), i));
            assertEquals(200, at(effect.getAsJsonObject("mark_duration"), i));
        }
    }
}
