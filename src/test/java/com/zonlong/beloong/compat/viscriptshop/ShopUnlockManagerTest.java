package com.zonlong.beloong.compat.viscriptshop;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.InactiveProfiler;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.*;

class ShopUnlockManagerTest {

    private static ResourceLocation rl(String id) {
        return ResourceLocation.parse(id);
    }

    @Test
    void singletonReadsJsonThroughMinecraftReloadListener() {
        // parseFiles alone bypasses the Gson captured by the parent constructor.
        String json = """
                {"rules":[]}
                """;
        var file = new Resource(null, () -> new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8)));
        var resources = (ResourceManager) Proxy.newProxyInstance(ResourceManager.class.getClassLoader(),
                new Class<?>[]{ResourceManager.class}, (proxy, method, args) -> {
                    assertEquals("listResources", method.getName());
                    assertEquals("beloong/shop_unlocks", args[0]);
                    return Map.of(rl("beloong:beloong/shop_unlocks/mainline.json"), file);
                });
        var barrier = new PreparableReloadListener.PreparationBarrier() {
            @Override
            public <T> CompletableFuture<T> wait(T prepared) {
                assertEquals(Map.of(rl("beloong:mainline"), JsonParser.parseString(json)), prepared);
                return CompletableFuture.completedFuture(prepared);
            }
        };
        ShopUnlockManager.INSTANCE.reload(barrier, resources, InactiveProfiler.INSTANCE,
                InactiveProfiler.INSTANCE, Runnable::run, Runnable::run).join();
    }

    @Test
    void parsesArrayAndSingleAdvancementAndMergesSameFlagAcrossFiles() {
        Map<ResourceLocation, JsonElement> files = new LinkedHashMap<>();
        files.put(rl("beloong:b_extra"), JsonParser.parseString("""
                {
                  "rules": [
                    {
                      "flag": "beloong_prologue_complete",
                      "advancement": "beloong:beloong/skip_beginner_tutorial"
                    },
                    {
                      "flag": "beloong_chapter_2_complete",
                      "advancements": ["beloong:beloong/chapter_2_complete"]
                    }
                  ]
                }
                """));
        files.put(rl("beloong:a_main"), JsonParser.parseString("""
                {
                  "rules": [
                    {
                      "flag": "beloong_prologue_complete",
                      "advancements": ["beloong:beloong/finish_beginner_tutorial"]
                    },
                    {
                      "flag": "beloong_chapter_1_complete",
                      "advancements": ["beloong:beloong/chapter_1_complete"]
                    }
                  ]
                }
                """));

        ShopUnlockManager.Snapshot snapshot = ShopUnlockManager.parseFiles(files);
        assertEquals(3, snapshot.rules().size());
        assertEquals(
                List.of(rl("beloong:beloong/finish_beginner_tutorial"), rl("beloong:beloong/skip_beginner_tutorial")),
                snapshot.rules().get(0).advancements());
        assertEquals(List.of("beloong_prologue_complete"),
                snapshot.byAdvancement().get(rl("beloong:beloong/skip_beginner_tutorial")));
        assertEquals(List.of("beloong_chapter_1_complete"),
                snapshot.byAdvancement().get(rl("beloong:beloong/chapter_1_complete")));
    }

    @Test
    void skipsMalformedEntriesWithoutDroppingValidRules() {
        Map<ResourceLocation, JsonElement> files = Map.of(
                rl("beloong:bad_root"), JsonParser.parseString("[1, 2, 3]"),
                rl("beloong:mixed"), JsonParser.parseString("""
                        {
                          "rules": [
                            {"flag": "   ", "advancements": ["beloong:beloong/a"]},
                            {"flag": "missing_advs", "advancements": ["not a valid id!"]},
                            {"flag": "valid_flag", "advancements": ["beloong:beloong/ok", "bad id!"]}
                          ]
                        }
                        """)
        );

        ShopUnlockManager.Snapshot snapshot = ShopUnlockManager.parseFiles(files);
        assertEquals(1, snapshot.rules().size());
        assertEquals("valid_flag", snapshot.rules().get(0).flag());
        assertEquals(List.of(rl("beloong:beloong/ok")), snapshot.rules().get(0).advancements());
    }

    @Test
    void grantsOnlyMissingFlagsOnEarn() {
        ShopUnlockManager.Snapshot snapshot = ShopUnlockManager.parseFiles(Map.of(
                rl("beloong:main"), JsonParser.parseString("""
                        {
                          "rules": [
                            {"flag": "flag_a", "advancement": "beloong:beloong/ch1"},
                            {"flag": "flag_b", "advancement": "beloong:beloong/ch1"}
                          ]
                        }
                        """)
        ));

        Set<String> held = new HashSet<>(Set.of("flag_a"));
        List<String> granted = ShopUnlockManager.flagsToGrantOnEarn(snapshot, rl("beloong:beloong/ch1"), held::contains);
        assertEquals(List.of("flag_b"), granted);
        assertTrue(ShopUnlockManager.flagsToGrantOnEarn(snapshot, rl("beloong:beloong/other"), held::contains).isEmpty());
    }

    @Test
    void syncGrantsMatchingOrAdvancementsAndSkipsQueryWhenFlagAlreadyHeld() {
        ShopUnlockManager.Snapshot snapshot = ShopUnlockManager.parseFiles(Map.of(
                rl("beloong:main"), JsonParser.parseString("""
                        {
                          "rules": [
                            {
                              "flag": "beloong_prologue_complete",
                              "advancements": [
                                "beloong:beloong/finish_beginner_tutorial",
                                "beloong:beloong/skip_beginner_tutorial"
                              ]
                            },
                            {
                              "flag": "beloong_chapter_1_complete",
                              "advancements": ["beloong:beloong/chapter_1_complete"]
                            },
                            {
                              "flag": "beloong_chapter_2_complete",
                              "advancements": ["beloong:beloong/chapter_2_complete"]
                            }
                          ]
                        }
                        """)
        ));

        Set<String> heldFlags = Set.of("beloong_chapter_1_complete");
        Set<ResourceLocation> earned = Set.of(rl("beloong:beloong/skip_beginner_tutorial"));

        List<String> granted = ShopUnlockManager.flagsToGrantOnSync(
                snapshot,
                heldFlags::contains,
                adv -> {
                    if (adv.equals(rl("beloong:beloong/chapter_1_complete"))) {
                        fail("Should not query advancement for an already-held flag");
                    }
                    return earned.contains(adv);
                });

        assertEquals(List.of("beloong_prologue_complete"), granted);
    }
}
