package com.zonlong.beloong.cg.instances;

import com.finderfeed.fdlib.init.FDScreenEffects;
import com.finderfeed.fdlib.systems.cutscenes.CameraPos;
import com.finderfeed.fdlib.systems.cutscenes.CurveType;
import com.finderfeed.fdlib.systems.cutscenes.CutsceneData;
import com.finderfeed.fdlib.systems.cutscenes.EasingType;
import com.finderfeed.fdlib.systems.screen.screen_effect.instances.datas.ScreenColorData;
import com.finderfeed.fdlib.util.rendering.FDEasings;
import com.zonlong.beloong.cg.CgAnimation;
import com.zonlong.beloong.cg.CgContext;
import com.zonlong.beloong.entity.NpcEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

import java.util.List;
import java.util.function.DoubleFunction;
import java.util.function.DoubleUnaryOperator;

/**
 * 第二条 CG：**白龙的登场**（{@code white_dragon_entrance}）。
 *
 * <h2>设计要点（595 tick = 29.75 秒，5 镜分镜 + 4 次零残影真硬切）</h2>
 * <ul>
 *   <li>完整无压缩串联 {@code sit} → {@code stretch}(3.0s) → {@code lipstick}(9.75s) → {@code tea}(12.0s) → {@code idle}；</li>
 *   <li>全程可见、不隐藏白龙；与末同款按实际总时长给观察者施加原版隐身（{@code 595 + 20 = 615 tick}）；</li>
 *   <li>第 0 tick 纯黑遮罩内由 {@link #facesViewerOnStart()} 双端对齐并锁死白龙朝向面对观察者，
 *       屏蔽旁人靠近干扰，确保每段贴脸特写精准构图；</li>
 *   <li>为每段 {@link NpcEntity#EMOTE_MODE_CG_BLENDED_HOLD} 显式计入 GeckoLib 的 5 tick 过渡相位，
 *       让特写硬切点与口红显现（2.50s）、左手端杯（4.60s）零误差对齐。</li>
 * </ul>
 *
 * <h2>分镜表（方位角正 = 白龙左手/口红/茶杯侧；负 = 白龙右手/小镜/魔法牌/茶托侧）</h2>
 * <pre>
 *   Shot 1  [  0, 130)  130t  远景低机位坐姿呼吸 → 起身摇臂升镜全身展翼（含 1s 纯黑 + 1s 亮入）
 *   Shot 2  [130, 185)   55t  右前中近景：侧眸歪头、右手召小手镜、左手召口红
 *   Shot 3  [185, 330)  145t  核心特写 ①（7.25s 长镜头）：左前 +28°→+16° 贴脸 0.98 格对镜点绛唇
 *   Shot 4  [330, 427)   97t  右前绕拍中近景：魔术牌翻转消散、挥袖召茶托满茶、左手端杯
 *   Shot 5  [427, 595)  168t  核心特写 ②（8.40s 长镜头）：右前贴脸闭目轻啜看茶水下降 → 横摇缓拉回眸入黑
 * </pre>
 *
 * <p>设计文档：{@code docs/plans/2026-12-07-white-dragon-entrance-cg-design.md}。</p>
 */
public final class WhiteDragonEntrance extends CgAnimation {

    /** 指令里使用的名字：{@code /beloong npc <target> cg white_dragon_entrance} 或 {@code /beloong mynpc beloong:white_dragon cg white_dragon_entrance}。 */
    public static final String NAME = "white_dragon_entrance";

    private static final String ANIM_SIT = "sit";
    private static final String ANIM_STRETCH = "stretch";
    private static final String ANIM_LIPSTICK = "lipstick";
    private static final String ANIM_TEA = "tea";

    // ===================== 时间轴常量（tick，20 tick = 1 秒）=====================

    /** GeckoLib 主控制器默认融合过渡时长（tick），用于精确对齐硬切点。 */
    private static final int BLEND_TICKS = 5;

    /** 开场纯黑时长（1.0 秒，白龙在纯黑内完成转向并零过渡进入 sit 自然呼吸）。 */
    private static final int OPENING_BLACK_STAY_TICKS = 20;

    /** 开场黑场消退时长（1.0 秒）。 */
    private static final int OPENING_FADE_OUT_TICKS = 20;

    /** 亮入后继续静赏坐姿呼吸的留白（1.4 秒）。 */
    private static final int SIT_HOLD_AFTER_FADE_TICKS = 28;

    /** 起身伸懒腰起播时刻（= 20 + 20 + 28 = 68）。 */
    private static final int STRETCH_START_TICK =
            OPENING_BLACK_STAY_TICKS + OPENING_FADE_OUT_TICKS + SIT_HOLD_AFTER_FADE_TICKS;

    /** stretch 播完后（5 tick 融合 + 57 tick，49 tick 时已回正站立）切入 lipstick 的时刻（= 130）。 */
    private static final int LIPSTICK_START_TICK = STRETCH_START_TICK + 62;

    /** lipstick 资产原长（9.75 秒 = 195 tick）。 */
    private static final int LIPSTICK_DURATION_TICKS = 195;

    /** Cut 2：lipstick 第 2.50s（50 tick），口红刚完全显现切入贴脸特写（= 130 + 5 + 50 = 185）。 */
    private static final int LIPSTICK_CLOSEUP_TICK = LIPSTICK_START_TICK + BLEND_TICKS + 50;

    /** Cut 3：lipstick 100% 播完切入 tea 起手（= 130 + 5 + 195 = 330）。 */
    private static final int TEA_START_TICK = LIPSTICK_START_TICK + BLEND_TICKS + LIPSTICK_DURATION_TICKS;

    /** tea 资产原长（12.0 秒 = 240 tick）。 */
    private static final int TEA_DURATION_TICKS = 240;

    /** Cut 4：tea 第 4.60s（92 tick），左手端起茶杯瞬间切入贴脸品茶特写（= 330 + 5 + 92 = 427）。 */
    private static final int TEA_CLOSEUP_TICK = TEA_START_TICK + BLEND_TICKS + 92;

    /** tea 100% 播完时刻（= 330 + 5 + 240 = 575）。 */
    private static final int TEA_END_TICK = TEA_START_TICK + BLEND_TICKS + TEA_DURATION_TICKS;

    /** 结尾黑场渐黑起点（= 575，tea 播完即刻入黑并保持末帧）。 */
    private static final int FADE_OUT_START_TICK = TEA_END_TICK;

    /** 结尾渐黑时长（0.5 秒）。 */
    private static final int FADE_OUT_IN_TICKS = 10;

    /** 服务端在结尾 100% 纯黑内清除表情切回 idle 的时刻（= 575 + 10 + 1 = 586）。 */
    private static final int EMOTE_CLEAR_TICK = FADE_OUT_START_TICK + FADE_OUT_IN_TICKS + 1;

    /** CG 在纯黑内保留的收尾 tick 数（0.5 秒），在结尾 2.0 秒黑场走完一半时结束并归还镜头。 */
    private static final int FADE_OUT_BLACK_HOLD_IN_CG_TICKS = 10;

    /** 结尾纯黑总停留（1.0 秒；归还镜头后继续保持 10 tick / 0.5 秒纯黑）。 */
    private static final int FADE_OUT_STAY_TICKS = 20;

    /** 结尾黑场恢复透明时长（0.5 秒；结尾黑场总计 0.5 + 1.0 + 0.5 = 2.0 秒）。 */
    private static final int FADE_OUT_RECOVER_TICKS = 10;

    /** 整条 CG 总时长（= 575 + 10 + 10 = 595 tick = 29.75 秒）。 */
    private static final int TOTAL_DURATION_TICKS =
            FADE_OUT_START_TICK + FADE_OUT_IN_TICKS + FADE_OUT_BLACK_HOLD_IN_CG_TICKS;

    /** 玩家隐身在整条过场结束后再多留的 tick 数（595 + 20 = 615 tick = 30.75 秒）。 */
    private static final int INVISIBILITY_MARGIN_TICKS = 20;

    /** 隐身等级：{@code amplifier = 1} 即游戏内显示的"隐身 II"（与 {@link MoEntrance} 同款）。 */
    private static final int INVISIBILITY_AMPLIFIER = 1;

    // ===================== 五镜段长（合计 = 595 tick）=====================

    private static final int SHOT1_TICKS = LIPSTICK_START_TICK;
    private static final int SHOT2_TICKS = LIPSTICK_CLOSEUP_TICK - LIPSTICK_START_TICK;
    private static final int SHOT3_TICKS = TEA_START_TICK - LIPSTICK_CLOSEUP_TICK;
    private static final int SHOT4_TICKS = TEA_CLOSEUP_TICK - TEA_START_TICK;
    private static final int SHOT5_TICKS = TOTAL_DURATION_TICKS - TEA_CLOSEUP_TICK;

    private static final int SAMPLE_STEP = 1;

    private static final List<EmoteCue> EMOTE_SEQUENCE = List.of(
            new EmoteCue(0, ANIM_SIT, NpcEntity.EMOTE_MODE_CG_PLAY_AND_HOLD),
            new EmoteCue(STRETCH_START_TICK, ANIM_STRETCH, NpcEntity.EMOTE_MODE_CG_BLENDED_HOLD),
            new EmoteCue(LIPSTICK_START_TICK, ANIM_LIPSTICK, NpcEntity.EMOTE_MODE_CG_BLENDED_HOLD),
            new EmoteCue(TEA_START_TICK, ANIM_TEA, NpcEntity.EMOTE_MODE_CG_BLENDED_HOLD)
    );

    @Override
    public String name() {
        return NAME;
    }

    /** 本 CG 使用 {@link #emoteSequence()} 驱动四段动画串联，单动画入口留空。 */
    @Override
    public String animationName() {
        return "";
    }

    @Override
    protected List<EmoteCue> emoteSequence() {
        return EMOTE_SEQUENCE;
    }

    /** 第 0 tick 纯黑遮罩内对齐并全程锁死白龙朝向面向观察者，杜绝旁人靠近干扰。 */
    @Override
    public boolean facesViewerOnStart() {
        return true;
    }

    /** 结尾 100% 纯黑遮罩内切回 idle，避免姿态切换露馅。 */
    @Override
    public int emoteClearDelayTicks() {
        return EMOTE_CLEAR_TICK;
    }

    /** 观察者隐身时长按实际 CG 总时长动态派生（当前 595 + 余量 20 = 615 tick = 30.75 秒）。 */
    @Override
    protected int viewerInvisibilityTicks(int totalTicks) {
        return totalTicks + INVISIBILITY_MARGIN_TICKS;
    }

    @Override
    protected int viewerInvisibilityAmplifier() {
        return INVISIBILITY_AMPLIFIER;
    }

    @Override
    protected Vec3 projectionOrigin(ServerPlayer viewer, Entity target) {
        // 柜台两端有灯和盆栽。剧情机位始终以柜台正北为基准，侧方走来的玩家不把镜头带入摆件。
        return target.position().add(0,0,-1);
    }

    @Override
    protected CutsceneData build(CgContext ctx) {
        CutsceneData shot1 = buildShot1(ctx);
        CutsceneData shot2 = buildShot2(ctx);
        CutsceneData shot3 = buildShot3(ctx);
        CutsceneData shot4 = buildShot4(ctx);
        CutsceneData shot5 = buildShot5(ctx);

        shot1.nextCutscene(shot2);
        shot2.nextCutscene(shot3);
        shot3.nextCutscene(shot4);
        shot4.nextCutscene(shot5);
        return shot1;
    }

    /** Shot 1 [0, 130)：低机位远景坐姿 → 摇臂升镜全身展翼伸懒腰（挂开场防闪纯黑）。 */
    private static CutsceneData buildShot1(CgContext ctx) {
        // 柜台高至 y=114，开场视线须越过活板门和花盆。普通指令仍沿用低机位。
        double sittingEye = ctx.target().isAddedToLevel() ? 1.15D : 1.64D;
        CutsceneData data = buildSegment(ctx, SHOT1_TICKS,
                t -> {
                    double dist;
                    if (t <= OPENING_BLACK_STAY_TICKS) {
                        dist = 3.60D;
                    } else if (t <= STRETCH_START_TICK) {
                        double p = (t - OPENING_BLACK_STAY_TICKS) / (double) (STRETCH_START_TICK - OPENING_BLACK_STAY_TICKS);
                        dist = lerp(3.60D, 2.60D, FDEasings.easeOut((float) p));
                    } else {
                        double p = (t - STRETCH_START_TICK) / (double) (SHOT1_TICKS - STRETCH_START_TICK);
                        dist = lerp(2.60D, 2.15D, FDEasings.easeInOut((float) p));
                    }

                    double az;
                    if (t <= OPENING_BLACK_STAY_TICKS) {
                        az = -16.0D;
                    } else {
                        double p = (t - OPENING_BLACK_STAY_TICKS) / (double) (SHOT1_TICKS - OPENING_BLACK_STAY_TICKS);
                        az = lerp(-16.0D, -4.0D, FDEasings.easeInOut((float) p));
                    }

                    double eyeY;
                    if (t <= STRETCH_START_TICK) {
                        eyeY = sittingEye;
                    } else if (t < 118.0D) {
                        double p = (t - STRETCH_START_TICK) / (118.0D - STRETCH_START_TICK);
                        eyeY = lerp(sittingEye, 1.72D, FDEasings.easeInOut((float) p));
                    } else {
                        eyeY = 1.72D;
                    }
                    return ctx.orbitPos(dist, az, eyeY);
                },
                t -> {
                    double aimY;
                    if (t <= STRETCH_START_TICK) {
                        aimY = 0.98D;
                    } else if (t < 118.0D) {
                        double p = (t - STRETCH_START_TICK) / (118.0D - STRETCH_START_TICK);
                        aimY = lerp(0.98D, 1.58D, FDEasings.easeInOut((float) p));
                    } else {
                        aimY = 1.58D;
                    }
                    return ctx.localPoint(0.0D, aimY, 0.0D);
                },
                t -> 0.0D);

        // 开场主黑场 + 双层首帧防闪补丁（绕开 FDLib ScreenEffect#isStayTime(0) 的 time > 0 缺陷）。
        data.addScreenEffect(0, FDScreenEffects.SCREEN_COLOR,
                new ScreenColorData(0.0F, 0.0F, 0.0F, 1.0F),
                0, OPENING_BLACK_STAY_TICKS, OPENING_FADE_OUT_TICKS);
        data.addScreenEffect(0, FDScreenEffects.SCREEN_COLOR,
                new ScreenColorData(0.0F, 0.0F, 0.0F, 1.0F),
                0, 0, OPENING_BLACK_STAY_TICKS);
        data.addScreenEffect(0, FDScreenEffects.SCREEN_COLOR,
                new ScreenColorData(0.0F, 0.0F, 0.0F, 1.0F),
                0, 0, OPENING_BLACK_STAY_TICKS);
        return data;
    }

    /** Shot 2 [130, 185)：右前中近景，交代歪头侧眸与双手召出小手镜、口红。 */
    private static CutsceneData buildShot2(CgContext ctx) {
        return buildSegment(ctx, SHOT2_TICKS,
                t -> {
                    double p = t / (double) SHOT2_TICKS;
                    double eased = FDEasings.easeOut((float) p);
                    double dist = lerp(1.65D, 1.45D, eased);
                    double az = lerp(-24.0D, -18.0D, eased);
                    return ctx.orbitPos(dist, az, 1.58D);
                },
                t -> ctx.localPoint(0.0D, 1.52D, 0.05D),
                t -> 0.0D);
    }

    /** Shot 3 [185, 330)：核心特写长镜头 ①（7.25s），左前贴脸 3/4 侧颜刻画对镜涂口红。 */
    private static CutsceneData buildShot3(CgContext ctx) {
        final double peakEnd = 95.0D; // 全局 t = 280（lipstick 7.25s，涂唇核心结束）
        return buildSegment(ctx, SHOT3_TICKS,
                t -> {
                    double dist;
                    double az;
                    if (t <= peakEnd) {
                        double p = t / peakEnd;
                        double eased = FDEasings.easeInOut((float) p);
                        dist = lerp(1.10D, 0.98D, eased);
                        az = lerp(28.0D, 16.0D, eased);
                    } else {
                        double p = (t - peakEnd) / (SHOT3_TICKS - peakEnd);
                        double eased = FDEasings.easeOut((float) p);
                        dist = lerp(0.98D, 1.25D, eased);
                        az = lerp(16.0D, 10.0D, eased);
                    }
                    return ctx.orbitPos(dist, az, 1.70D);
                },
                t -> ctx.localPoint(0.0D, 1.66D, 0.08D),
                t -> {
                    if (t <= peakEnd) {
                        return 1.5D;
                    }
                    double p = (t - peakEnd) / (SHOT3_TICKS - peakEnd);
                    return lerp(1.5D, 0.0D, FDEasings.easeOut((float) p));
                });
    }

    /** Shot 4 [330, 427)：右前弧线中近景，跟拍魔法牌翻转消散、挥袖召茶托满茶与左手端杯。 */
    private static CutsceneData buildShot4(CgContext ctx) {
        return buildSegment(ctx, SHOT4_TICKS,
                t -> {
                    double p = t / (double) SHOT4_TICKS;
                    double eased = FDEasings.easeInOut((float) p);
                    double dist = lerp(1.58D, 1.38D, eased);
                    double az = lerp(-28.0D, -18.0D, eased);
                    return ctx.orbitPos(dist, az, 1.56D);
                },
                t -> ctx.localPoint(-0.04D, 1.50D, 0.06D),
                t -> 0.0D);
    }

    /** Shot 5 [427, 595)：核心特写长镜头 ②（8.40s），右前贴脸闭目品茶 → 慵懒回眸缓拉入黑。 */
    private static CutsceneData buildShot5(CgContext ctx) {
        final double sipEnd = 41.0D;   // 全局 t = 468（tea 6.65s，闭目轻啜完毕）
        final double pullEnd = 118.0D; // 全局 t = 545（tea 10.50s，回眸定格与茶具消散完毕）
        CutsceneData data = buildSegment(ctx, SHOT5_TICKS,
                t -> {
                    double dist;
                    double az;
                    double eyeY;
                    if (t <= sipEnd) {
                        double p = t / sipEnd;
                        double eased = FDEasings.easeOut((float) p);
                        dist = lerp(1.04D, 0.96D, eased);
                        az = lerp(-20.0D, -12.0D, eased);
                        eyeY = 1.69D;
                    } else if (t <= pullEnd) {
                        double p = (t - sipEnd) / (pullEnd - sipEnd);
                        double eased = FDEasings.easeInOut((float) p);
                        dist = lerp(0.96D, 1.75D, eased);
                        az = lerp(-12.0D, 8.0D, eased);
                        eyeY = lerp(1.69D, 1.66D, eased);
                    } else {
                        dist = 1.75D;
                        az = 8.0D;
                        eyeY = 1.66D;
                    }
                    return ctx.orbitPos(dist, az, eyeY);
                },
                t -> {
                    if (t <= sipEnd) {
                        return ctx.localPoint(0.03D, 1.67D, 0.08D);
                    }
                    if (t <= pullEnd) {
                        double p = (t - sipEnd) / (pullEnd - sipEnd);
                        double eased = FDEasings.easeInOut((float) p);
                        return ctx.localPoint(
                                lerp(0.03D, 0.0D, eased),
                                lerp(1.67D, 1.62D, eased),
                                lerp(0.08D, 0.0D, eased));
                    }
                    return ctx.localPoint(0.0D, 1.62D, 0.0D);
                },
                t -> {
                    if (t <= sipEnd) {
                        return -1.2D;
                    }
                    if (t <= pullEnd) {
                        double p = (t - sipEnd) / (pullEnd - sipEnd);
                        return lerp(-1.2D, 0.0D, FDEasings.easeInOut((float) p));
                    }
                    return 0.0D;
                });

        // 收场黑场：保持 tea 末帧渐黑 0.5s → t=586 纯黑内切 idle → t=595（纯黑走完一半）结束 CG 归还镜头 → 剩余 10 tick（0.5s）纯黑后渐亮 0.5s。
        int fadeOutLocalTick = FADE_OUT_START_TICK - TEA_CLOSEUP_TICK;
        data.addScreenEffect(fadeOutLocalTick, FDScreenEffects.SCREEN_COLOR,
                new ScreenColorData(0.0F, 0.0F, 0.0F, 1.0F),
                FADE_OUT_IN_TICKS, FADE_OUT_STAY_TICKS, FADE_OUT_RECOVER_TICKS);
        return data;
    }

    private static CutsceneData buildSegment(CgContext ctx, int durationTicks,
                                             DoubleFunction<Vec3> camPosAt,
                                             DoubleFunction<Vec3> aimPointAt,
                                             DoubleUnaryOperator rollDegAt) {
        CutsceneData data = CutsceneData.create()
                .time(durationTicks)
                .stopMode(CutsceneData.StopMode.AUTOMATIC)
                .moveCurveType(CurveType.LINEAR)
                .timeEasing(EasingType.LINEAR)
                .lookEasing(EasingType.LINEAR);
        List<CameraPos> track = ctx.track3D(durationTicks, SAMPLE_STEP, camPosAt, aimPointAt, rollDegAt);
        for (CameraPos pos : track) {
            data.addCameraPos(pos);
        }
        return data;
    }

    private static double lerp(double from, double to, double p) {
        return from + (to - from) * p;
    }
}
