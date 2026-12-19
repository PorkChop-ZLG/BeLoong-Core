package com.zonlong.beloong.client.trophy;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.ModelState;
import net.minecraft.core.Direction;
import net.neoforged.neoforge.client.model.IModelBuilder;
import net.neoforged.neoforge.client.model.pipeline.QuadBakingVertexConsumer;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

/** 临时收集实体模型的四边形，用同一包围盒归一化身体、装备与发光层。 */
final class TrophyMesh {
    private record Face(Vector3f[] points, float[] uv, TextureAtlasSprite sprite, int light) {}
    private final Function<String, TextureAtlasSprite> sprites;
    private final List<Face> faces = new ArrayList<>();
    private final Vector3f min = new Vector3f(Float.POSITIVE_INFINITY);
    private final Vector3f max = new Vector3f(Float.NEGATIVE_INFINITY);

    TrophyMesh(Function<String, TextureAtlasSprite> sprites) {
        this.sprites = sprites;
    }

    // 让原版及 Sodium 都能走 BufferBuilder 的原生顶点写入路径，临时缓冲在单层采集后释放。
    void capture(String slot, int light, Consumer<VertexConsumer> emit) {
        TextureAtlasSprite sprite = sprites.apply(slot);
        VertexFormat format = DefaultVertexFormat.POSITION_TEX;
        int stride = format.getVertexSize();
        int uvStart = format.getOffset(VertexFormatElement.UV0);
        try (ByteBufferBuilder storage = new ByteBufferBuilder(32768)) {
            BufferBuilder buffer = new BufferBuilder(storage, VertexFormat.Mode.QUADS, format);
            emit.accept(buffer);
            try (MeshData mesh = buffer.build()) {
                if (mesh == null) return;
                ByteBuffer data = mesh.vertexBuffer();
                for (int i = 0; i < mesh.drawState().vertexCount(); i += 4) {
                    Vector3f[] points = new Vector3f[4];
                    float[] uv = new float[8];
                    for (int v = 0; v < 4; v++) {
                        int start = (i + v) * stride;
                        points[v] = new Vector3f(start, data);
                        uv[2 * v] = Math.clamp(data.getFloat(start + uvStart), 0f, 1f);
                        uv[2 * v + 1] = Math.clamp(data.getFloat(start + uvStart + 4), 0f, 1f);
                    }
                    addFace(new Face(points, uv, sprite, light));
                }
            }
        }
    }

    private void addFace(Face face) {
        Vector3f[] p = face.points;
        if (normal(p).lengthSquared() < 1e-14f || !hasPixels(face)) return;
        for (Vector3f point : p) {
            min.min(point);
            max.max(point);
        }
        faces.add(face);
    }

    // 发光遮罩与盾牌共用本体 UV，绝大部分面为空，不能为每个面都叠一层。
    private static boolean hasPixels(Face face) {
        var image = face.sprite.contents();
        float u0 = 1, u1 = 0, v0 = 1, v1 = 0;
        for (int i = 0; i < 8; i += 2) {
            u0 = Math.min(u0, face.uv[i]);
            u1 = Math.max(u1, face.uv[i]);
            v0 = Math.min(v0, face.uv[i + 1]);
            v1 = Math.max(v1, face.uv[i + 1]);
        }
        int endX = (int) Math.ceil(u1 * image.width());
        int endY = (int) Math.ceil(v1 * image.height());
        for (int x = (int) (u0 * image.width()); x < endX; x++) {
            for (int y = (int) (v0 * image.height()); y < endY; y++) {
                if (!image.isTransparent(0, x, y)) return true;
            }
        }
        return false;
    }

    private static Vector3f normal(Vector3f[] points) {
        return new Vector3f(points[1]).sub(points[0]).cross(new Vector3f(points[2]).sub(points[0]));
    }

    int bake(IModelBuilder<?> builder, ModelState state, float size, float lift) {
        if (faces.isEmpty()) throw new IllegalStateException("Trophy has no visible faces");
        Vector3f span = new Vector3f(max).sub(min);
        float scale = size / Math.max(span.x, Math.max(span.y, span.z));
        Matrix4f transform = new Matrix4f().translation(.5f, .5f, .5f)
                .mul(state.getRotation().getMatrix()).translate(0, lift - .5f, 0).scale(scale)
                .translate(-(max.x + min.x) / 2, -min.y, -(max.z + min.z) / 2);
        QuadBakingVertexConsumer out = new QuadBakingVertexConsumer();
        for (Face face : faces) {
            Vector3f n = transform.transformDirection(normal(face.points)).normalize();
            out.setSprite(face.sprite);
            out.setDirection(Direction.getNearest(n.x, n.y, n.z));
            boolean overlay = face.light == LightTexture.FULL_BRIGHT;
            out.setShade(!overlay);
            out.setHasAmbientOcclusion(false);
            for (int i = 0; i < 4; i++) {
                Vector3f pos = transform.transformPosition(face.points[i]);
                if (overlay) pos.fma(.0006f, n);
                out.addVertex(pos).setColor(-1)
                        .setUv(face.sprite.getU(face.uv[i * 2]), face.sprite.getV(face.uv[i * 2 + 1]))
                        .setLight(face.light)
                        .setNormal(n.x, n.y, n.z);
            }
            builder.addUnculledFace(out.bakeQuad());
        }
        return faces.size();
    }
}
