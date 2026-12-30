package com.zonlong.beloong.compat.ironsspellbooks;

import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import org.junit.jupiter.api.Test;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.SlotResult;

import static net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_BASE;
import static net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE;
import static org.junit.jupiter.api.Assertions.*;

class GoldCrownHandlerTest {
    @Test
    void tagAndTooltip() throws IOException {
        Path resources = Path.of("src/main/resources");
        var tag = JsonParser.parseString(Files.readString(resources.resolve("data/curios/tags/item/head.json")))
                .getAsJsonObject();
        assertFalse(tag.get("replace").getAsBoolean());
        assertEquals("irons_spellbooks:gold_crown",
                tag.getAsJsonArray("values").get(0).getAsJsonObject().get("id").getAsString());
        for (String locale : new String[]{"zh_cn", "en_us"}) {
            var lang = JsonParser.parseString(Files.readString(resources.resolve(
                    "assets/beloong/lang/" + locale + ".json"))).getAsJsonObject();
            assertFalse(lang.get("tooltip.beloong.gold_crown.unique").getAsString().isBlank());
        }
    }

    @Test
    void onlyFunctionalHeadSlotsEvenIfHidden() {
        for (int i = 0; i < 4; i++) {
            assertTrue(GoldCrownHandler.functionalHead(new SlotContext("head", null, i, false, false)));
            assertFalse(GoldCrownHandler.functionalHead(new SlotContext("head", null, i, true, true)));
        }
        assertFalse(GoldCrownHandler.functionalHead(new SlotContext("curio", null, 0, false, true)));
    }

    @Test
    void preservesAmountAndOperationWithIndependentStableIds() {
        for (var source : new AttributeModifier[]{
                new AttributeModifier(ResourceLocation.parse("minecraft:armor.helmet"), 20, ADD_VALUE),
                new AttributeModifier(ResourceLocation.parse("irons_spellbooks:head"), 9900, ADD_VALUE),
                new AttributeModifier(ResourceLocation.parse("irons_spellbooks:head"), 0.90, ADD_MULTIPLIED_BASE),
                new AttributeModifier(ResourceLocation.parse("irons_spellbooks:head_upgrade_mana"), 9950, ADD_VALUE)}) {
            var mapped = GoldCrownHandler.asHeadwear(0, source);
            assertEquals(source.amount(), mapped.amount());
            assertEquals(source.operation(), mapped.operation());
            assertNotEquals(source.id(), mapped.id());
            assertEquals(mapped.id(), GoldCrownHandler.asHeadwear(0, source).id());
            assertNotEquals(mapped.id(), GoldCrownHandler.asHeadwear(1, source).id());
        }
    }

    @Test
    void helmetPriorityRecoveryAndDuplicateSuppression() {
        var first = new SlotResult(new SlotContext("head", null, 1, false, true), null);
        var extra = new SlotResult(new SlotContext("head", null, 3, false, true), null);
        assertEquals(-1, GoldCrownHandler.activeSlot(false, List.of()));
        assertEquals(1, GoldCrownHandler.activeSlot(false, List.of(first)));
        assertEquals(-1, GoldCrownHandler.activeSlot(true, List.of(first)));
        assertEquals(1, GoldCrownHandler.activeSlot(false, List.of(first, extra)));
        assertEquals(-1, GoldCrownHandler.activeSlot(true, List.of(first, extra)));
        assertEquals(3, GoldCrownHandler.activeSlot(false, List.of(extra)));
    }
}
