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

/** 单段 NPC 挥击。最后求值，才能用前面控制器在同一帧写入的姿态收招。 */
public final class NpcAttackAnimationController extends AnimationController<NpcEntity> {
    private static final int ENTRY_TICKS = 1;
    private static final int FALLBACK_BLEND_TICKS = 4;
    private static final int RECOVERY_BLEND_TICKS = 2;
    // 原版近战间隔 20 刻，另外留出起手、换段和下一击前的空档。
    private static final int CLIP_BUDGET_TICKS = 17;

    private final String triggerName;
    private final String animationName;
    private final String recoveryName;
    private final RawAnimation attackOnly;
    private final RawAnimation attackWithRecovery;
    private final Map<String, RotationDelta> recoveryRotations = new HashMap<>();
    private int pendingSwingTick = -1;
    private boolean playing;
    private double recoverySpeed = 1;

    public NpcAttackAnimationController(NpcEntity npc, String triggerName, String animationName) {
        super(npc, "attack", ENTRY_TICKS, state -> PlayState.STOP);
        this.triggerName = triggerName;
        this.animationName = animationName;
        this.recoveryName = animationName + "_reset";
        this.attackOnly = RawAnimation.begin().thenPlayAndHold(animationName);
        this.attackWithRecovery = RawAnimation.begin().then(animationName, Animation.LoopType.PLAY_ONCE)
                .thenPlayAndHold(this.recoveryName);
        this.setAnimationSpeedHandler(ignored -> this.isRecoveryStage() ? this.recoverySpeed : 1);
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

            this.beginAttack(model, ticksSinceSwing);
        }

        if (!this.playing) {
            this.getBoneAnimationQueues().clear();
            return;
        }

        // 收招首帧由素材对齐挥击末帧。跳过 GeckoLib 的额外换段过渡，避免重用起手的骨骼快照。
        this.transitionLength(this.isRecoveryStage() ? 0 : ENTRY_TICKS);
        super.process(model, state, bones, snapshots, seekTime, crashWhenCantFindBone);
        if (this.getAnimationState() == State.STOPPED) {
            this.finishAttack();
            return;
        }

        double progress;
        if (this.isRecoveryStage()) {
            double duration = this.getCurrentAnimation().animation().length() / this.recoverySpeed;
            double blendDuration = Math.min(duration, RECOVERY_BLEND_TICKS);
            progress = (seekTime - this.tickOffset - duration + blendDuration) / blendDuration;
        } else if (this.getAnimationState() == State.PAUSED) {
            double elapsed = seekTime - this.tickOffset - this.getCurrentAnimation().animation().length();
            progress = elapsed / FALLBACK_BLEND_TICKS;
        } else {
            return;
        }

        if (progress > 0) {
            double amount = Math.min(progress, 1);
            double weight = amount * amount * (3 - 2 * amount);
            this.getBoneAnimationQueues().values().forEach(queue -> this.blendToBasePose(queue, weight));
        }
        if (progress >= 1) {
            this.finishAttack();
        }
    }

    private void beginAttack(GeoModel<NpcEntity> model, int ticksSinceSwing) {
        Animation attack = model.getAnimation(this.animatable, this.animationName);
        if (attack == null) {
            return;
        }

        Animation recovery = model.getAnimation(this.animatable, this.recoveryName);
        boolean hasRecovery = recovery != null && recovery.length() > 0;
        double tailDuration = FALLBACK_BLEND_TICKS;
        if (hasRecovery) {
            double budget = Math.max(1, CLIP_BUDGET_TICKS - attack.length());
            this.recoverySpeed = Math.max(1, recovery.length() / budget);
            tailDuration = 1 + recovery.length() / this.recoverySpeed;
        }

        // 未渲染的 NPC 也会收到挥手事件。回到视野时跳过已结束的一击。
        if (ticksSinceSwing < ENTRY_TICKS + attack.length() + tailDuration) {
            this.triggerableAnim(this.triggerName, hasRecovery ? this.attackWithRecovery : this.attackOnly);
            this.playing = super.tryTriggerAnimation(this.triggerName);
        }
    }

    private boolean isRecoveryStage() {
        var animation = this.getCurrentAnimation();
        return animation != null && this.recoveryName.equals(animation.animation().name());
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
