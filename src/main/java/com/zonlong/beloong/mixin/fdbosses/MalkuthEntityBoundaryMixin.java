package com.zonlong.beloong.mixin.fdbosses;

import com.finderfeed.fdbosses.content.entities.malkuth_boss.MalkuthEntity;
import com.finderfeed.fdbosses.content.entities.malkuth_boss.malkuth_boss_spawner.MalkuthBossSpawner;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.zonlong.beloong.compat.fdbosses.BossJumpTracker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import java.util.List;

@Mixin(value = MalkuthEntity.Events.class, remap = false)
public abstract class MalkuthEntityBoundaryMixin {
    @ModifyExpressionValue(method = "livingTick", remap = false,
            at = @At(value = "INVOKE", remap = false,
                    target = "Lcom/finderfeed/fdbosses/BossTargetFinder;getEntitiesInArc(Ljava/lang/Class;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec2;FFF)Ljava/util/List;"))
    private static List<MalkuthBossSpawner> beloong$checkHeight(List<MalkuthBossSpawner> found, PlayerTickEvent.Post event) {
        return BossJumpTracker.knight(found, event.getEntity());
    }
}
