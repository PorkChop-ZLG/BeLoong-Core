package com.zonlong.beloong.mixin.fdbosses;

import com.finderfeed.fdbosses.content.entities.geburah.GeburahEntity;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.zonlong.beloong.compat.fdbosses.BossJumpTracker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import java.util.List;

@Mixin(value = GeburahEntity.Events.class, remap = false)
public abstract class GeburahEntityBoundaryMixin {
    @ModifyExpressionValue(method = "handleSinnerEffect", remap = false,
            at = @At(value = "INVOKE", remap = false,
                    target = "Lcom/finderfeed/fdbosses/BossTargetFinder;getEntitiesInCylinder(Ljava/lang/Class;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/phys/Vec3;FF)Ljava/util/List;"))
    private static List<GeburahEntity> beloong$checkHeight(List<GeburahEntity> found, PlayerTickEvent.Pre event) {
        return BossJumpTracker.sinner(found, event.getEntity());
    }
}
