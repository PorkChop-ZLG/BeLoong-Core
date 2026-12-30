package com.zonlong.beloong.item;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;

class EssenceResourcesTest {
    private static final Path RESOURCES = Path.of("src/main/resources");

    @Test
    void localizedSealedNames() throws IOException {
        for (String locale : new String[]{"zh_cn", "en_us"}) {
            var lang = JsonParser.parseString(Files.readString(RESOURCES.resolve(
                    "assets/beloong/lang/" + locale + ".json"))).getAsJsonObject();
            String template = lang.get("item.beloong.essence.sealed_name").getAsString();
            String execute = lang.get("dragon_ability.beloong.execute").getAsString();
            for (String element : new String[]{"metal", "wood", "water", "fire", "earth",
                    "wind", "thunder", "ice", "light", "dark"}) {
                String name = lang.get("item.beloong." + element + "_essence").getAsString();
                assertEquals(locale.equals("zh_cn") ? name + "（斩杀）" : name + " (Execute)",
                        String.format(Locale.ROOT, template, name, execute));
            }
        }
    }

    @Test
    void growthPreviewIsClientOnly() throws IOException {
        var mixins = JsonParser.parseString(Files.readString(RESOURCES.resolve("beloong.mixins.json"))).getAsJsonObject();
        for (String side : new String[]{"mixins", "client"}) {
            var names = mixins.getAsJsonArray(side).asList();
            assertEquals(side.equals("client") ? 1 : 0, names.stream()
                    .filter(name -> name.getAsString().equals("dragonsurvival.GrowthHUDMixin")).count());
            assertEquals(side.equals("mixins") ? 1 : 0, names.stream()
                    .filter(name -> name.getAsString().equals("dragonsurvival.MixinDragonGrowthHandler")).count());
        }
    }
}
