package com.zonlong.beloong.client.animation;

import com.zonlong.beloong.entity.NpcEntity;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.animation.keyframe.AnimationPoint;
import software.bernie.geckolib.animation.keyframe.AnimationPointQueue;
import software.bernie.geckolib.animation.keyframe.BoneAnimationQueue;
import software.bernie.geckolib.animation.state.BoneSnapshot;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.model.GeoModel;

import java.util.Map;

/**
 * NPC 主动画控制器（客户端专用）。
 * <ul>
 *   <li>CG 首帧定格时通过 {@code animationSpeedModifier = 0.0} 将时钟钉死在 {@code 0.00s}，
 *       解冻当帧置 {@code shouldResetTick = true} 在 {@link State#RUNNING} 中零过渡起播；</li>
 *   <li>姿态切换处于 {@link State#TRANSITIONING} 且 {@code transitionLength > 0} 时，
 *       将每根骨骼旋转过渡点的起始角归一化到目标角 {@code [-π, +π]} 范围内，
 *       根治多圈旋转动画（如 {@code descend}）切回 {@code idle} 时的多圈高速倒转。</li>
 * </ul>
 */
public final class NpcMainAnimationController extends AnimationController<NpcEntity> {
    private static final double TWO_PI = Math.PI * 2.0D;

    private boolean wasFrozen;

    public NpcMainAnimationController(NpcEntity npc, String name, int transitionTickTime,
                                      AnimationStateHandler<NpcEntity> stateHandler) {
        super(npc, name, transitionTickTime, stateHandler);
        this.setAnimationSpeedHandler(animatable -> animatable.isEmoteFrozen() ? 0.0D : 1.0D);
    }

    @Override
    public void process(GeoModel<NpcEntity> model, AnimationState<NpcEntity> state, Map<String, GeoBone> bones,
                        Map<String, BoneSnapshot> snapshots, double seekTime, boolean crashWhenCantFindBone) {
        boolean nowFrozen = this.animatable.isEmoteFrozen();
        if (this.wasFrozen && !nowFrozen && this.getAnimationState() == State.RUNNING) {
            this.shouldResetTick = true;
        }
        this.wasFrozen = nowFrozen;

        super.process(model, state, bones, snapshots, seekTime, crashWhenCantFindBone);

        if (this.getAnimationState() == State.TRANSITIONING && this.transitionLength > 0.0D) {
            for (BoneAnimationQueue queue : this.getBoneAnimationQueues().values()) {
                wrapTransitionRotation(queue.rotationXQueue());
                wrapTransitionRotation(queue.rotationYQueue());
                wrapTransitionRotation(queue.rotationZQueue());
            }
        }
    }

    private static void wrapTransitionRotation(AnimationPointQueue queue) {
        AnimationPoint point = queue.peekFirst();
        if (point == null || point.keyFrame() != null) {
            return;
        }
        double end = point.animationEndValue();
        double wrappedStart = end + wrapRadians(point.animationStartValue() - end);
        if (wrappedStart != point.animationStartValue()) {
            queue.removeFirst();
            queue.addFirst(new AnimationPoint(
                    null, point.currentTick(), point.transitionLength(), wrappedStart, end));
        }
    }

    private static double wrapRadians(double angle) {
        return angle - TWO_PI * Math.rint(angle / TWO_PI);
    }
}
