package com.zonlong.beloong.client.trophy;

import com.zonlong.beloong.BeLoongCore;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelState;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.IModelBuilder;
import net.neoforged.neoforge.client.model.geometry.IGeometryBakingContext;
import net.neoforged.neoforge.client.model.geometry.IGeometryLoader;
import net.neoforged.neoforge.client.model.geometry.SimpleUnbakedGeometry;

import java.util.function.Function;

/** 只在资源烘焙阶段构造姿态。模型与贴图随原版 ModelManager 一起重载。 */
public final class TrophyGeometry extends SimpleUnbakedGeometry<TrophyGeometry> {
    private final String boss;
    private final float size;
    private final float lift;

    private TrophyGeometry(String boss, float size, float lift) {
        this.boss = boss;
        this.size = size;
        this.lift = lift;
    }

    public static void register(ModelEvent.RegisterGeometryLoaders event) {
        event.register(ResourceLocation.fromNamespaceAndPath(BeLoongCore.MODID, "trophy"),
                (IGeometryLoader<TrophyGeometry>) (json, context) -> new TrophyGeometry(json.get("boss").getAsString(),
                        json.get("size").getAsFloat(), json.get("lift").getAsFloat()));
    }

    @Override
    protected void addQuads(IGeometryBakingContext context, IModelBuilder<?> builder, ModelBaker baker,
                            Function<Material, TextureAtlasSprite> sprites, ModelState state) {
        String source = context.getMaterial("body").texture().getNamespace();
        if (!source.equals("minecraft") && !ModList.get().isLoaded(source)) return;
        var mesh = new TrophyMesh(slot -> sprites.apply(context.getMaterial(slot)), context::hasMaterial);
        switch (boss) {
            case "ender_dragon" -> DragonPose.capture(mesh);
            case "wither", "warden" -> LayerPoses.vanilla(boss, mesh);
            case "the_gatekeeper", "lunar_monstrosity", "starlight_golem" -> StarlightPoses.capture(boss, mesh);
            case "ignis" -> IgnisPose.capture(mesh);
            case "netherite_monstrosity", "ender_guardian", "the_harbinger", "the_leviathan",
                    "ancient_remnant", "maledictus", "scylla" -> CataclysmPoses.capture(boss, mesh);
            case "gauntlet", "obsidilith", "night_lich", "void_blossom" -> GeoPoses.bomd(boss, mesh);
            case "dead_king" -> GeoPoses.deadKing(mesh, baker, sprites);
            case "fire_boss" -> GeoPoses.tyros(mesh, baker, sprites);
            case "dark_doppelganger" -> GeoPoses.doppelganger(mesh);
            case "sculptor" -> GeoPoses.sculptor(mesh);
            case "umvuthi" -> GeoPoses.umvuthi(mesh);
            case "ferrous_wroughtnaut", "frostmaw" -> MowziePoses.capture(boss, mesh);
            case "cloud_golem", "posessed_paladin", "the_obliterator" -> LegendaryPoses.capture(boss, mesh);
            default -> throw new IllegalArgumentException("Unknown trophy: " + boss);
        }
        int count = mesh.bake(builder, state, size, lift);
        BeLoongCore.LOGGER.debug("[BeLoong] trophy: baked {} with {} quads", boss, count);
    }
}
