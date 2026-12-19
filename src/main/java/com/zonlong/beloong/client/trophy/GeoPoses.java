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
import net.minecraft.world.item.ItemDisplayContext;
import net.neoforged.neoforge.client.model.IQuadTransformer;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.joml.Vector3f;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.cache.object.GeoCube;
import software.bernie.geckolib.cache.object.GeoQuad;
import software.bernie.geckolib.cache.object.GeoVertex;
import software.bernie.geckolib.loading.FileLoader;
import software.bernie.geckolib.loading.json.raw.Cube;
import software.bernie.geckolib.loading.json.raw.UVUnion;
import software.bernie.geckolib.loading.object.BakedModelFactory;
import software.bernie.geckolib.loading.object.GeometryTree;
import software.bernie.geckolib.util.RenderUtil;

import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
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
        mesh.capture("staff", 0, out -> heldItem(staff, out, p -> p.sub(.5f, .15f, .5f).mul(1.32f).add(grip)));
    }

    private static void heldItem(BakedModel item, VertexConsumer out, Consumer<Vector3f> transform) {
        for (var quad : item.getQuads(null, null, RandomSource.create(0), ModelData.EMPTY, null)) {
            int[] data = quad.getVertices();
            for (int i = 0; i < 4; i++) {
                int offset = i * IQuadTransformer.STRIDE;
                int pos = offset + IQuadTransformer.POSITION;
                int uv = offset + IQuadTransformer.UV0;
                var p = new Vector3f(Float.intBitsToFloat(data[pos]), Float.intBitsToFloat(data[pos + 1]),
                        Float.intBitsToFloat(data[pos + 2]));
                transform.accept(p);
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

    static void umvuthi(TrophyMesh mesh) {
        var model = load("mowziesmobs:geo/umvuthi.geo.json");
        var hidden = Set.of("leftEyelid", "rightEyelid");
        mesh.layers(out -> render(model, new PoseStack(), out, hidden));
        // 上游单独绘制太阳。静态版在相同挂点保留发光核心，省去脉冲透明光晕。
        GeoBone sun = model.getBone("sun_render").orElseThrow();
        PoseStack pose = new PoseStack();
        applyParents(pose, sun);
        RenderUtil.translateToPivotPoint(pose, sun);
        pose.translate(0, -.06, -.06);
        mesh.capture("sun", LightTexture.FULL_BRIGHT, out -> sunCore(pose, out));
    }

    private static void applyParents(PoseStack pose, GeoBone bone) {
        if (bone.getParent() != null) applyParents(pose, bone.getParent());
        RenderUtil.prepMatrixForBone(pose, bone);
    }

    private static void sunCore(PoseStack pose, VertexConsumer out) {
        // 将立方体六面细分后投影到球面，全部使用四边形。
        for (var dir : net.minecraft.core.Direction.values()) {
            Vector3f normal = dir.step();
            Vector3f u = normal.y == 0 ? new Vector3f(0, 1, 0) : new Vector3f(1, 0, 0);
            Vector3f v = normal.cross(u, new Vector3f());
            for (int i = -1; i <= 1; i++) {
                for (int j = -1; j <= 1; j++) {
                    for (int k = 0; k < 4; k++) {
                        float x = k == 1 || k == 2 ? 1 : -1;
                        float y = k >= 2 ? 1 : -1;
                        Vector3f p = new Vector3f(normal).mul(3).fma(i * 2 + x, u).fma(j * 2 + y, v).normalize(.41f);
                        out.addVertex(pose.last(), p).setUv(.5f + x * .1f, .5f + y * .1f);
                    }
                }
            }
        }
    }

    static void bomd(String boss, TrophyMesh mesh) {
        String path = boss.equals("night_lich") ? "lich" : boss;
        var model = load("bosses_of_mass_destruction:geo/" + path + ".geo.json");
        if (boss.equals("night_lich")) {
            // 固定在持书、执杖的姿势。
            rotate(model, "rightArm", 0, -60, 0);
            rotate(model, "humerusR", 0, 0, -42.5f);
            rotate(model, "rightForearm", -87.5f, 0, 80);
            rotate(model, "humerusL2", 0, 0, 55);
            rotate(model, "leftArm2", 0, 60, 0);
            rotate(model, "staff", 0, 0, -12.5f);
        } else if (boss.equals("void_blossom")) {
            rotate(model, "StemY", -10, 0, 0);
            rotate(model, "Stem2Y", 15, 0, 0);
            rotate(model, "Strem3Y", 32.5f, 0, 0);
            rotate(model, "Steam4Y", 37.5f, 0, 0);
            rotate(model, "Steam5", 32.5f, 0, 0);
            rotate(model, "Flower", 5, 0, 0);
        }
        mesh.layers(out -> render(model, new PoseStack(), out, Set.of()));
    }

    // Bedrock 模型的角度增量转换到 GeckoLib 局部坐标系。
    private static void rotate(BakedGeoModel model, String part, float x, float y, float z) {
        model.getBone(part).ifPresent(bone -> {
            bone.setRotX(bone.getRotX() - (float) Math.toRadians(x));
            bone.setRotY(bone.getRotY() - (float) Math.toRadians(y));
            bone.setRotZ(bone.getRotZ() + (float) Math.toRadians(z));
        });
    }

    private static final Set<String> ARMOR_SLOTS = Set.of("armorBipedBody", "armorBipedHead", "armorBipedRightArm", "armorBipedLeftArm",
            "armorBipedRightLeg", "armorBipedLeftLeg", "armorBipedRightFoot", "armorBipedLeftFoot",
            "armorBipedRightLeg2", "armorBipedLeftLeg2", "armorBipedRightFoot2", "armorBipedLeftFoot2");

    static void tyros(TrophyMesh mesh, ModelBaker baker, Function<Material, TextureAtlasSprite> sprites) {
        var model = load("irons_spellbooks:geo/tyros.geo.json");
        // FireBossModel 的普通持镰姿势，取静止时 bobBone 的第零帧。角度已是 GeckoLib 坐标。
        var arm = model.getBone("right_arm").orElseThrow();
        var hand = model.getBone("bipedHandRight").orElseThrow();
        arm.updateRotation((float) Math.toRadians(-30), (float) Math.toRadians(-30), (float) Math.toRadians(10) + .1f);
        hand.updateRotation((float) Math.toRadians(-5), 0, (float) Math.toRadians(-48));
        model.getBone("left_arm").orElseThrow().setRotZ(-.1f);

        // tyros_flame 是灵魂阶段的头顶序列帧，不能用躯干 UV 采样。
        PoseStack pose = new PoseStack();
        mesh.capture("body", 0, out -> render(model, pose, out, ARMOR_SLOTS));

        // GeoEntityRenderer 先应用手骨矩阵，BlockAndItemGeoLayer 再定位握点。
        applyParents(pose, hand);
        RenderUtil.translateAndRotateMatrixForBone(pose, hand);
        pose.translate(0, -1f / 16, -1f / 16);
        pose.mulPose(Axis.XP.rotationDegrees(-90));
        var scythe = Objects.requireNonNull(baker.bake(ResourceLocation.parse("irons_spellbooks:item/decrepit_scythe"),
                BlockModelRotation.X0_Y0, sprites));
        var held = scythe.applyTransform(ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, pose, false);
        pose.translate(-.5f, -.5f, -.5f);
        mesh.capture("weapon", 0, out -> heldItem(held, out, pose.last().pose()::transformPosition));
    }

    static void doppelganger(TrophyMesh mesh) {
        // 二重身使用 64×64 细臂皮肤。只在本次读取的副本上改手臂，保留施法者的肩部轴心和姿态。
        var source = FileLoader.loadModelFile(ResourceLocation.parse("irons_spellbooks:geo/abstract_casting_mob.geo.json"),
                Minecraft.getInstance().getResourceManager());
        for (var bone : source.minecraftGeometry()[0].bones()) {
            boolean right = bone.name().equals("right_arm");
            if (!right && !bone.name().equals("left_arm")) continue;
            for (int i = 0; i < bone.cubes().length; i++) {
                Cube cube = bone.cubes()[i];
                if (cube.size()[0] != 4 || cube.size()[1] != 12 || cube.size()[2] != 4) continue;
                // 内侧贴住躯干，外侧缩去一列。左袖原来是逐面 UV，需和基础层一起重新展开。
                boolean sleeve = cube.inflate() != null && cube.inflate() > 0;
                double[] uv = right ? new double[]{40, sleeve ? 32 : 16} : new double[]{sleeve ? 48 : 32, 48};
                double[] origin = cube.origin().clone();
                if (right) origin[0] += 1;
                bone.cubes()[i] = new Cube(cube.inflate(), cube.mirror(), origin, cube.pivot(), cube.rotation(),
                        new double[]{3, 12, 4}, new UVUnion(uv, null, true));
            }
        }
        var model = BakedModelFactory.DEFAULT_FACTORY.constructGeoModel(GeometryTree.fromModel(source));
        rotate(model, "right_arm", -27, 0, 14);
        rotate(model, "left_arm", -68, 0, -18);
        rotate(model, "right_leg", 9, 0, 4);
        rotate(model, "left_leg", -9, 0, -4);
        mesh.layers(out -> render(model, new PoseStack(), out, ARMOR_SLOTS));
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
