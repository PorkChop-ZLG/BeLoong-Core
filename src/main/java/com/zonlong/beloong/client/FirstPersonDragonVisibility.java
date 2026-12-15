package com.zonlong.beloong.client;

import by.dragonsurvivalteam.dragonsurvival.client.DragonSurvivalClient;
import by.dragonsurvivalteam.dragonsurvival.client.util.RenderingUtils;
import by.dragonsurvivalteam.dragonsurvival.common.capability.DragonStateHandler;
import by.dragonsurvivalteam.dragonsurvival.common.capability.DragonStateProvider;
import by.dragonsurvivalteam.dragonsurvival.common.entity.DragonEntity;
import by.dragonsurvivalteam.dragonsurvival.common.handlers.DragonSizeHandler;
import by.dragonsurvivalteam.dragonsurvival.compat.Compat;
import by.dragonsurvivalteam.dragonsurvival.compat.create.SkyhookRendererHelper;
import by.dragonsurvivalteam.dragonsurvival.network.magic.SyncClimbFlag;
import by.dragonsurvivalteam.dragonsurvival.registry.attachments.DSDataAttachments;
import by.dragonsurvivalteam.dragonsurvival.registry.attachments.MovementData;
import by.dragonsurvivalteam.dragonsurvival.registry.attachments.TreasureRestData;
import by.dragonsurvivalteam.dragonsurvival.registry.dragon.body.emotes.DragonEmote;
import by.dragonsurvivalteam.dragonsurvival.server.handlers.ServerFlightHandler;
import by.dragonsurvivalteam.dragonsurvival.util.AnimationUtils;
import by.dragonsurvivalteam.dragonsurvival.util.DragonAnimations;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexSorting;
import com.zonlong.beloong.registry.ModDragonSpeciesTags;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;

/** 只处理世界里的第一人称龙身。每次按当前物种与动作重算，隐藏期间也能退出姿态。 */
public final class FirstPersonDragonVisibility {
    private FirstPersonDragonVisibility() {}

    public static boolean shouldHide(Player player, DragonEntity dragon) {
        if (!RenderingUtils.isFirstPerson(player) || dragon.isInInventory) {
            return false;
        }
        DragonStateHandler handler = DragonStateProvider.getData(player);
        if (!handler.isDragon() || !handler.species().is(ModDragonSpeciesTags.HIDE_FIRST_PERSON_ON_POSE)) {
            return false;
        }

        Minecraft mc = Minecraft.getInstance();
        Camera camera = mc.gameRenderer.getMainCamera();
        // Compat.displayNeck() 包含光影阴影、自由视角和本模组 CompatDisplayNeckMixin 的 CG 例外。
        if (camera.getEntity() != player || camera.isDetached() || mc.getEntityRenderDispatcher().camera != camera
                || RenderSystem.getVertexSorting() == VertexSorting.ORTHOGRAPHIC_Z || Compat.displayNeck()) {
            return false;
        }

        // 表情用于预览动画。任一表情播放期间（包括叠加表情）都暂停姿态隐藏。
        DragonEmote[] emotes = dragon.getCurrentlyPlayingEmotes();
        for (int slot = 0; slot < emotes.length; slot++) {
            DragonEmote emote = emotes[slot];
            // 与 DS 的 emotePredicate 同步，已到期但尚未清空的槽位不延长预览。
            if (emote != null && (emote.loops() || dragon.getTicksForEmote(slot) > 0)) {
                return false;
            }
        }
        return hideBasePose(player, dragon, handler);
    }

    /** 按 DragonEntity.predicate 的姿态分支顺序判断，避免仅凭 Shift 误隐藏飞行、下潜和攀爬。 */
    private static boolean hideBasePose(Player player, DragonEntity dragon, DragonStateHandler handler) {
        if ((handler.isOnMagicSource && !MovementData.getData(player).isMovingHorizontally())
                || player.isSleeping() || TreasureRestData.getData(player).isResting()) {
            return true;
        }
        if (SkyhookRendererHelper.isPlayerRidingSkyhook(player.getUUID())
                && AnimationUtils.doesAnimationExist(DragonSurvivalClient.DRAGON_MODEL, dragon,
                        DragonAnimations.CREATE_SKYHOOK_RIDING.getAnimation())) {
            return false;
        }
        if (player.isPassenger()) {
            return true;
        }
        if (player.getAbilities().flying || ServerFlightHandler.isFlying(player)) {
            return false;
        }
        if (player.getPose() == Pose.SWIMMING) {
            // 水中旋冲同样可能是 SWIMMING。保留旋冲时掠过镜头的身体。
            return !ServerFlightHandler.isSpin(player);
        }
        if (!player.onGround() || DragonEntity.isConsideredSwimmingForAnimation(player)
                || player.onClimbable() || player.getExistingData(DSDataAttachments.CLIMBABLE_DATA)
                        .map(data -> data.getClimbingType() != SyncClimbFlag.ClimbingType.NONE).orElse(false)
                || DragonEntity.DRAGONS_JUMPING.getOrDefault(player.getId(), false)) {
            return false;
        }
        return player.isShiftKeyDown() || (!DragonSizeHandler.canPoseFit(player, Pose.STANDING)
                && DragonSizeHandler.canPoseFit(player, Pose.CROUCHING));
    }
}
