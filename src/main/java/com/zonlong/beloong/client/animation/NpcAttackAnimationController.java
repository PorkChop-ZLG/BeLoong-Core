package com.zonlong.beloong.client.animation;

import com.zonlong.beloong.entity.NpcEntity;
import net.minecraft.util.Mth;
import software.bernie.geckolib.animation.Animation;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.animation.EasingType;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.animation.keyframe.AnimationPoint;
import software.bernie.geckolib.animation.keyframe.AnimationPointQueue;
import software.bernie.geckolib.animation.keyframe.BoneAnimationQueue;
import software.bernie.geckolib.animation.state.BoneSnapshot;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.model.GeoModel;

import java.util.HashMap;
import java.util.Map;

/** 单段 NPC 攻击。最后求值，便于播完后过渡到同帧的基础姿态。 */
public final class NpcAttackAnimationController extends AnimationController<NpcEntity> {
    public static final int ENTRY_TICKS = 1;
    private static final int EXIT_BLEND_TICKS = 2;

    private final String triggerName;
    private final String animationName;
    private final Map<String, RotationDelta> recoveryRotations = new HashMap<>();
    private int pendingSwingTick = -1;
    private boolean playing;

    public NpcAttackAnimationController(NpcEntity npc, String triggerName, String animationName) {
        super(npc, "attack", ENTRY_TICKS, state -> PlayState.STOP);
        this.triggerName = triggerName;
        this.animationName = animationName;
        this.triggerableAnim(triggerName, RawAnimation.begin().thenPlayAndHold(animationName));
    }

    @Override
    public boolean tryTriggerAnimation(String name) {
        if (!this.triggerName.equals(name)) {
            return false;
        }

        this.pendingSwingTick = this.animatable.tickCount;
        return true;
    }

    @Override
    public void process(GeoModel<NpcEntity> model, AnimationState<NpcEntity> state, Map<String, GeoBone> bones,
                        Map<String, BoneSnapshot> snapshots, double seekTime, boolean crashWhenCantFindBone) {
        if (this.pendingSwingTick >= 0) {
            int ticksSinceSwing = this.animatable.tickCount - this.pendingSwingTick;
            this.pendingSwingTick = -1;
            this.finishAttack();

            // 视野外收到的挥手可能已经结束，重新进入视野时跳过已过期的一击。
            Animation attack = model.getAnimation(this.animatable, this.animationName);
            if (attack != null && ticksSinceSwing < ENTRY_TICKS + attack.length() + EXIT_BLEND_TICKS) {
                this.playing = super.tryTriggerAnimation(this.triggerName);
            }
        }

        if (!this.playing) {
            this.getBoneAnimationQueues().clear();
            return;
        }

        super.process(model, state, bones, snapshots, seekTime, crashWhenCantFindBone);
        if (this.getAnimationState() == State.STOPPED) {
            this.finishAttack();
        } else if (this.getAnimationState() == State.PAUSED) {
            double elapsed = seekTime - this.tickOffset - this.getCurrentAnimation().animation().length();
            double progress = Mth.clamp(elapsed / EXIT_BLEND_TICKS, 0, 1);
            if (progress > 0) {
                double weight = progress * progress * (3 - 2 * progress);
                this.getBoneAnimationQueues().values().forEach(queue -> this.blendToBasePose(queue, weight));
            }
            if (progress >= 1) {
                this.finishAttack();
            }
        }
    }

    private void finishAttack() {
        this.stopTriggeredAnimation();
        this.stop();
        this.playing = false;
        this.recoveryRotations.clear();
    }

    private void blendToBasePose(BoneAnimationQueue queue, double weight) {
        GeoBone bone = queue.bone();
        BoneSnapshot initial = bone.getInitialSnapshot();

        if (!queue.rotationXQueue().isEmpty()) {
            // 初次选最短旋转方向，随后沿同一方向跟随动态姿态，避免跨过 180° 时翻转。
            RotationDelta previous = this.recoveryRotations.getOrDefault(bone.getName(), RotationDelta.ZERO);
            boolean baseRotates = bone.hasRotationChanged();
            double x = blendRotation(queue.rotationXQueue(), baseRotates ? bone.getRotX() - initial.getRotX() : 0,
                    weight, previous.x());
            double y = blendRotation(queue.rotationYQueue(), baseRotates ? bone.getRotY() - initial.getRotY() : 0,
                    weight, previous.y());
            double z = blendRotation(queue.rotationZQueue(), baseRotates ? bone.getRotZ() - initial.getRotZ() : 0,
                    weight, previous.z());
            this.recoveryRotations.put(bone.getName(), new RotationDelta(x, y, z));
        }

        blend(queue.positionXQueue(), bone.hasPositionChanged() ? bone.getPosX() : initial.getOffsetX(), weight);
        blend(queue.positionYQueue(), bone.hasPositionChanged() ? bone.getPosY() : initial.getOffsetY(), weight);
        blend(queue.positionZQueue(), bone.hasPositionChanged() ? bone.getPosZ() : initial.getOffsetZ(), weight);

        blend(queue.scaleXQueue(), bone.hasScaleChanged() ? bone.getScaleX() : initial.getScaleX(), weight);
        blend(queue.scaleYQueue(), bone.hasScaleChanged() ? bone.getScaleY() : initial.getScaleY(), weight);
        blend(queue.scaleZQueue(), bone.hasScaleChanged() ? bone.getScaleZ() : initial.getScaleZ(), weight);
    }

    private static double blendRotation(AnimationPointQueue queue, double baseValue, double weight, double previousDelta) {
        double attackValue = EasingType.lerpWithOverride(queue.removeFirst(), null);
        double angle = baseValue - attackValue - previousDelta;
        double delta = previousDelta + Mth.wrapDegrees(angle * Mth.RAD_TO_DEG) * Mth.DEG_TO_RAD;
        double value = weight < 1 ? attackValue + delta * weight : baseValue;
        queue.addFirst(new AnimationPoint(null, 0, 0, value, value));
        return delta;
    }

    private static void blend(AnimationPointQueue queue, double baseValue, double weight) {
        AnimationPoint point = queue.pollFirst();
        if (point != null) {
            double value = Mth.lerp(weight, EasingType.lerpWithOverride(point, null), baseValue);
            queue.addFirst(new AnimationPoint(null, 0, 0, value, value));
        }
    }

    private record RotationDelta(double x, double y, double z) {
        private static final RotationDelta ZERO = new RotationDelta(0, 0, 0);
    }
}
