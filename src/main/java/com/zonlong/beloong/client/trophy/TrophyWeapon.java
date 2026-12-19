package com.zonlong.beloong.client.trophy;

import net.minecraft.client.renderer.block.model.FaceBakery;
import net.minecraft.client.renderer.block.model.ItemModelGenerator;
import net.minecraft.client.resources.model.BlockModelRotation;
import net.neoforged.neoforge.client.model.IQuadTransformer;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** 用原版生成物品模型的正反面和轮廓侧面，把武器握柄对齐静态手部挂点。 */
final class TrophyWeapon {
    static void capture(TrophyMesh mesh, Vector3f hand, float grip, float size, float yaw, float roll) {
        var sprite = mesh.weapon();
        var transform = new Matrix4f().translation(hand).rotateY(yaw).rotateZ(roll)
                .scale(size).translate(-grip, -grip, -.5f);
        var parts = new ItemModelGenerator().processFrames(-1, "weapon", sprite.contents());
        var bakery = new FaceBakery();
        mesh.capture("weapon", 0, out -> {
            for (var part : parts) {
                part.faces.forEach((direction, face) -> {
                    var quad = bakery.bakeQuad(part.from, part.to, face, sprite, direction,
                            BlockModelRotation.X0_Y0, part.rotation, true);
                    int[] data = quad.getVertices();
                    for (int i = 0; i < 4; i++) {
                        int offset = i * IQuadTransformer.STRIDE;
                        int pos = offset + IQuadTransformer.POSITION;
                        int uv = offset + IQuadTransformer.UV0;
                        Vector3f v = new Vector3f(Float.intBitsToFloat(data[pos]), Float.intBitsToFloat(data[pos + 1]),
                                Float.intBitsToFloat(data[pos + 2]));
                        out.addVertex(transform.transformPosition(v))
                                .setUv(sprite.getUOffset(Float.intBitsToFloat(data[uv])),
                                        sprite.getVOffset(Float.intBitsToFloat(data[uv + 1])));
                    }
                });
            }
        });
    }
}
