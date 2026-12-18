package com.zonlong.beloong.mixin.minecraft;

import by.dragonsurvivalteam.dragonsurvival.common.capability.DragonStateProvider;
import by.dragonsurvivalteam.dragonsurvival.registry.attachments.ClawInventoryData;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/**
 * 在服务端结算延迟破坏时，临时持有龙之生存选中的爪槽工具。
 * 进度计算结束后龙之生存已归还工具，只有 tick 内紧接着发生的破坏需要补换手。
 */
@Mixin(ServerPlayerGameMode.class)
public class ServerPlayerGameModeClawSwapMixin {

    @Shadow(remap = false)
    @Final
    protected ServerPlayer player;

    @WrapOperation(
            method = "tick()V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/server/level/ServerPlayerGameMode;destroyBlock(Lnet/minecraft/core/BlockPos;)Z",
                    remap = false
            ),
            remap = false
    )
    private boolean beloong$destroyDelayedBlockWithClawTool(ServerPlayerGameMode gameMode, BlockPos pos,
                                                            Operation<Boolean> original) {
        if (!DragonStateProvider.isDragon(player)) {
            return original.call(gameMode, pos);
        }

        ClawInventoryData data = ClawInventoryData.getData(player);
        if (data.switchedTool) {
            return original.call(gameMode, pos);
        }

        data.swapStart(player, player.level().getBlockState(pos));
        boolean swapped = data.switchedTool;
        try {
            // 同步触发的连锁破坏也在这次换手期间结算。
            return original.call(gameMode, pos);
        } finally {
            if (swapped) {
                data.swapFinish(player);
            }
        }
    }
}
