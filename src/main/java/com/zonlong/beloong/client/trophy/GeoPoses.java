package com.zonlong.beloong.client.trophy;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.BlockModelRotation;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.neoforged.neoforge.client.model.IQuadTransformer;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.joml.Vector3f;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.cache.object.GeoCube;
import software.bernie.geckolib.cache.object.GeoQuad;
import software.bernie.geckolib.cache.object.GeoVertex;
import software.bernie.geckolib.loading.FileLoader;
import software.bernie.geckolib.loading.object.BakedModelFactory;
import software.bernie.geckolib.loading.object.GeometryTree;
import software.bernie.geckolib.util.RenderUtil;

import java.util.Objects;
import java.util.Set;
import java.util.function.Function;

final class GeoPoses {
    // 单独解析一份，防止展示姿态写回 GeckoLib 的共享实体骨骼。
    private static BakedGeoModel load(String id) {
        var model = FileLoader.loadModelFile(ResourceLocation.parse(id), Minecraft.getInstance().getResourceManager());
        return BakedModelFactory.DEFAULT_FACTORY.constructGeoModel(GeometryTree.fromModel(model));
    }

    static void deadKing(TrophyMesh mesh, ModelBaker baker, Function<Material, TextureAtlasSprite> sprites) {
        var king = load("irons_spellbooks:geo/dead_king.geo.json");
        GeoBone arm = king.getBone("left_arm").orElseThrow();
        arm.setRotX(.48f);
        arm.setRotZ(-.14f);
        king.getBone("right_arm").orElseThrow().setRotZ(.15f);
        king.getBone("jaw").ifPresent(jaw -> jaw.setRotX(-.08f));
        var hidden = Set.of("stage_2_Head");
        PoseStack pose = new PoseStack();
        mesh.capture("body", 0, out -> render(king, pose, out, hidden));
        mesh.capture("glow", LightTexture.FULL_BRIGHT, out -> render(king, pose, out, hidden));

        // 副手血杖沿手腕挂点保持直立。直接复用原物品模型的面及纹理坐标。
        RenderUtil.prepMatrixForBone(pose, arm);
        Vector3f grip = pose.last().pose().transformPosition(new Vector3f(-7, 16, 0).div(16));
        var staff = Objects.requireNonNull(baker.bake(ResourceLocation.parse("irons_spellbooks:item/blood_staff"),
                BlockModelRotation.X0_Y0, sprites));
        mesh.capture("staff", 0, out -> bloodStaff(staff, grip, out));
    }

    private static void bloodStaff(BakedModel staff, Vector3f grip, VertexConsumer out) {
        for (var quad : staff.getQuads(null, null, RandomSource.create(0), ModelData.EMPTY, null)) {
            int[] data = quad.getVertices();
            for (int i = 0; i < 4; i++) {
                int offset = i * IQuadTransformer.STRIDE;
                int pos = offset + IQuadTransformer.POSITION;
                int uv = offset + IQuadTransformer.UV0;
                var p = new Vector3f(Float.intBitsToFloat(data[pos]), Float.intBitsToFloat(data[pos + 1]),
                        Float.intBitsToFloat(data[pos + 2]));
                p.sub(.5f, .15f, .5f).mul(1.32f).add(grip);
                out.addVertex(p).setUv(quad.getSprite().getUOffset(Float.intBitsToFloat(data[uv])),
                        quad.getSprite().getVOffset(Float.intBitsToFloat(data[uv + 1])));
            }
        }
    }

    static void sculptor(TrophyMesh mesh) {
        var sculptor = load("mowziesmobs:geo/sculptor.geo.json");
        // 排除试炼演出手套和握拳替换件，保留张开的双手与背负的法杖。
        var hidden = Set.of("gauntletUnparented", "gauntlet", "handClosedLeft", "handClosedRight");
        PoseStack pose = new PoseStack();
        mesh.capture("body", 0, out -> render(sculptor, pose, out, hidden));
        pose.translate(0, 1.55, .42);
        pose.mulPose(Axis.ZP.rotationDegrees(-53));
        pose.translate(2.5 / 16, -23.0 / 16, 0);
        var staff = load("mowziesmobs:geo/sculptor_staff.geo.json");
        mesh.capture("staff", 0, out -> render(staff, pose, out, Set.of()));
    }

    private static void render(BakedGeoModel model, PoseStack pose, VertexConsumer out, Set<String> hidden) {
        for (GeoBone bone : model.topLevelBones()) renderBone(bone, pose, out, hidden);
    }

    private static void renderBone(GeoBone bone, PoseStack pose, VertexConsumer out, Set<String> hidden) {
        if (hidden.contains(bone.getName())) return;
        pose.pushPose();
        RenderUtil.prepMatrixForBone(pose, bone);
        for (GeoCube cube : bone.getCubes()) {
            pose.pushPose();
            RenderUtil.translateToPivotPoint(pose, cube);
            RenderUtil.rotateMatrixAroundCube(pose, cube);
            RenderUtil.translateAwayFromPivotPoint(pose, cube);
            for (GeoQuad quad : cube.quads()) {
                if (quad == null) continue;
                for (GeoVertex v : quad.vertices()) {
                    out.addVertex(pose.last(), v.position()).setUv(v.texU(), v.texV());
                }
            }
            pose.popPose();
        }
        for (GeoBone child : bone.getChildBones()) renderBone(child, pose, out, hidden);
        pose.popPose();
    }
}
