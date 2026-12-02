package com.zonlong.beloong.client;

import com.zonlong.beloong.client.model.WhiteDragonModel;
import com.zonlong.beloong.entity.WhiteDragonEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;

public final class WhiteDragonRenderer extends NpcRenderer<WhiteDragonEntity> {
    // 头顶约为模型坐标 45，缩放后约两格高。
    private static final float MODEL_SCALE = 0.7F;

    public WhiteDragonRenderer(EntityRendererProvider.Context context) {
        super(context, new WhiteDragonModel());
        this.withScale(MODEL_SCALE);
    }
}
