package com.zonlong.beloong.client.model;

import com.zonlong.beloong.BeLoongCore;
import com.zonlong.beloong.entity.WhiteDragonEntity;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

public final class WhiteDragonModel extends GeoModel<WhiteDragonEntity> {
    private static final ResourceLocation MODEL =
            ResourceLocation.fromNamespaceAndPath(BeLoongCore.MODID, "geo/white_dragon.geo.json");
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(BeLoongCore.MODID, "textures/entity/white_dragon.png");
    private static final ResourceLocation ANIMATION =
            ResourceLocation.fromNamespaceAndPath(BeLoongCore.MODID, "animations/white_dragon.animation.json");
    private static final ResourceLocation EXTRA_ANIMATION =
            ResourceLocation.fromNamespaceAndPath(BeLoongCore.MODID, "animations/white_dragon.extra.animation.json");

    @Override
    public ResourceLocation getModelResource(WhiteDragonEntity entity) {
        return MODEL;
    }

    @Override
    public ResourceLocation getTextureResource(WhiteDragonEntity entity) {
        return TEXTURE;
    }

    @Override
    public ResourceLocation getAnimationResource(WhiteDragonEntity entity) {
        return ANIMATION;
    }

    @Override
    public ResourceLocation[] getAnimationResourceFallbacks(WhiteDragonEntity entity) {
        return new ResourceLocation[]{EXTRA_ANIMATION};
    }
}
