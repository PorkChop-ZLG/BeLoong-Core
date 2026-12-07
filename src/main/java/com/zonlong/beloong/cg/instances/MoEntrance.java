package com.zonlong.beloong.cg.instances;

import com.finderfeed.fdlib.init.FDScreenEffects;
import com.finderfeed.fdlib.systems.screen.screen_effect.instances.datas.ScreenColorData;
import net.minecraft.resources.ResourceLocation;
import com.finderfeed.fdlib.systems.cutscenes.CameraPos;
import com.finderfeed.fdlib.systems.cutscenes.CutsceneData;
import com.finderfeed.fdlib.systems.cutscenes.CurveType;
import com.finderfeed.fdlib.systems.cutscenes.EasingType;
import com.finderfeed.fdlib.util.rendering.FDEasings;
import com.zonlong.beloong.cg.CgAnimation;
import com.zonlong.beloong.cg.CgContext;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * 第一条 CG：**末的登场**（{@code mo_entrance}）。
 *
 * <h2>总时间轴（178 tick ≈ 8.9 秒，2026-12-07 修订开场与初段视角）</h2>
 * <pre>
 *   tick        画面
 *   0  → 20     透明 → 纯黑（渐黑 1.0 秒；全程平视 0°，末隐藏）
 *   20 → 22     纯黑保持（tick 21 末现身；仍保持平视 0°）
 *   23 → 32     纯黑 → 透明（黑场消退 0.5 秒；仍保持平视 0°）
 *   32 → 34     透明保持 2 tick（平视 0°，确保 descend 零黑场叠加）
 *   34 → 154    descend 登场动画（120 tick，0–16 tick 仰角 24.75°，后续段照旧）
 *   154 → 156   动画收尾缓冲 2 tick
 *   156 → 176   透明 → 纯黑（结尾淡出 1.0 秒）
 *   176 → 178   纯黑保持 2 tick（CG 在纯黑下结束并归还镜头）
 *   +10 / +20   黑场继续 hold 10 tick，再用 20 tick 渐亮（黑场独立于 CG 生命周期）
 * </pre>
 * 演员（末）在 <b>0 → 21</b> 之间由 {@link #hidesActorBeforeAnimation()} 隐藏，
 * 渐黑 1 秒后（{@link #ACTOR_REVEAL_TICK} = 21，纯黑中）取消隐藏；开场全程保持平视 0°，
 * 黑场消退 0.5 秒后再于 {@link #ANIMATION_START_TICK} = 34 起播 {@code descend}。
 *
 * <h2>相机分段（偏移 {@link #ANIMATION_START_TICK} = 34 tick）</h2>
 * <pre>
 *   段  秒区间        tick       相机距离   仰角（游戏内 xRot）      缓动
 *   ①   0 → 0.8       0 → 16     8 格       保持 −24.75             —
 *   ②   0.8 → 1.2    16 → 24     8 格       −24.75 → −46.00        ease-in-out
 *   ③   1.2 → 2.2    24 → 44     8 格       保持 −46.00             —
 *   ④   2.2 → 2.5    44 → 50     8 → 3 格   −46.00 → 0（平视）      仰角 linear / 距离 ease-in-out
 *   ⑤   2.5 → 6.0    50 → 120    3 格       保持 0                  —
 * </pre>
 * 表里的 tick 是**动画内**相对时间；实现里统一加 {@link #ANIMATION_START_TICK} 换算成 CG 时间。
 * <b>第⑤段同时做两件事</b>：仰角下拉与相机推进挤在同一个 6 tick 窗口里（用户 2026-09-30 要求
 * "与此同时"）。两条曲线刻意用**不同的**缓动 —— 仰角 {@code linear}（字面"快速下拉"）、
 * 距离 {@code easeInOut}（字面"平滑推进"）。
 *
 * <h2>这个时间安排几乎消除了"末出画"</h2>
 * v2 曾经让镜头在 1.6 秒就转到平视，而末那时还在约 15 格高空 ⇒ **末完全出画约 0.8 秒**。
 * v3 把 −46° 一直保持到 **2.2 秒**（这段时间末正好从峰值往下走），再让"下拉 + 推进"与末自己的下坠
 * **同向收敛**。逐 tick 算"末相对镜头中心偏了多少度"（`h = (18.7 + AllBody.position.y) × 0.05`，
 * 角度 = `atan2(h − 1.62, d) − 相机仰角`）：
 * <pre>
 *   秒     距离    相机仰角   末的体高   相对镜头中心
 *   0.00   8.00    62.25°     9.43      −17.95°
 *   0.25   8.00    24.75°     2.70      −17.07°
 *   0.80   8.00    24.75°     3.85       −9.17°
 *   1.20   8.00    46.00°    10.67       +2.53°
 *   1.75   8.00    46.00°    15.35(峰值) +13.76°
 *   2.20   8.00    46.00°    11.45       +4.87°
 *   2.50   3.00     0.00°     2.10       +9.18°
 *   2.70   3.00     0.00°     0.43      −21.64°
 *   6.00   3.00     0.00°     0.90      −13.43°
 * </pre>
 * <b>全条最大偏移 = +27.51°，出现在 2.40 秒</b>（第⑤段过渡中途：机位已在 4.11 格、相机仰角 15.33°，
 * 而末还悬在 5.43 格）；另一端最小值是 0.55 秒的 −26.72°。
 * 默认 FOV 70 是**垂直**视场角 ⇒ 半角 35° ⇒ <b>末全程在画面内，最紧处仍有 7.5° 余量</b>。
 * <p>
 * ⚠️ 早先一版注释把 2.5 秒那一行写成 "+35.1°、刚好擦到边缘"，**那是错的**：
 * 它用 2.4 s 与 2.6933 s 两个关键帧做了 0.29 秒的线性插值，而这段资产其实**每约 0.027 秒就有一个关键帧**
 * （体高在 2.4→2.7 秒之间从 5.43 格掉到 0.43 格）。真实值在 2.5 秒是 +9.18°。
 * 教训：**关键帧密的地方不要跨帧粗插值** —— 想给结论就先逐帧算。
 * （上表用 v1 遗留的换算模型；v3 的仰角不依赖它，模型有偏差也只影响这段描述。）
 *
 * <h2>时间基</h2>
 * 秒 → tick 一律 {@code × 20}：{@code 0.25 / 0.8 / 1.2 / 2.2 / 2.5} 秒恰好是
 * {@code 5 / 16 / 24 / 44 / 50} tick —— **本版全部是整数**，没有取整问题。
 * <br>（历史：v2 的 {@code 1.72} 秒 × 20 = 34.4 曾需要取整，用户当时选了 35；v3 把它整段删掉了。）
 *
 * <h2>为什么整条轨迹可以在触发那一刻烘死成世界坐标</h2>
 * {@code descend} 的 {@code Root} 骨骼位移全程恒定为 {@code (0, 0.332, 0)} ⇒ <b>实体本身一动不动</b>
 * ⇒ 相机轨迹只依赖末的位置与**观察者的位置**（两者在整段 CG 里都不变），与末朝哪无关。
 * 这同时绕开了 fdlib 一个结构性缺口：它的朝向逻辑被写死成"关键点之间插值"
 * （{@code CutsceneExecutor} 构造器硬编码 {@code new NormalLookProcessor()}，private 且无 setter），
 * <b>无法自动看向移动目标</b> —— 而本 CG 不需要。
 *
 * <h2>调参入口（实机标定用）</h2>
 * 全部数值都是本类的具名常量。{@code docs/plans/2026-09-30-cg-system-plan.md} 的 T10
 * 有一张"症状 → 调哪个常量 → 往哪个方向调"的对照表。
 * <b>唯一不能单独改的是动画长度与 CG 总长</b> —— 相机曲线按"动画内相对时间"写死，换算依赖
 * {@link #ANIMATION_START_TICK}；{@link #TOTAL_DURATION_TICKS} 必须是"淡入 + 间隔 + 动画 + 间隔 +
 * 淡出"的和，由 {@code cg_invariants.py} 守着。
 *
 * <p>设计文档：{@code docs/plans/2026-09-30-cg-system-design.md}（§3 编排）。
 */
public final class MoEntrance extends CgAnimation {

    /** 指令里使用的名字：{@code /beloong cg <target> play mo_entrance}。 */
    public static final String NAME = "mo_entrance";

    /**
     * 要在末身上播的动画名。
     * <p>
     * 它在 {@code src/main/resources/assets/beloong/animations/mo.extra.animation.json} 里，
     * 由 {@code MoModel} 的 fallback 链加载，经表情系统（{@code NpcEntity} 的 {@code emote} 控制器）播放。
     * 名字查不到时表情系统会**优雅降级**（打一条英文 WARN、保持状态动画），CG 的相机照常播放。
     */
    private static final String ANIMATION_NAME = "descend";

    /**
     * 登场动画本身的时长（tick）。<b>必须等于 {@code descend} 的 {@code animation_length × 20}</b>：
     * {@code animation_length = 6} 秒 ⇒ 120 tick。
     * <p>
     * GeckoLib 的表情控制器按 {@code animation.length()} 判定播完，fdlib 按
     * {@code currentTime >= cutsceneTime} 判定结束；本类用"动画从这里开始 + 固定时长"把两者对齐。
     */
    private static final int ANIMATION_DURATION_TICKS = 120;

    // ===================== 淡入 / 淡出时间轴（tick）=====================

    /** 开场黑场开始（0 = CG 起点）。 */
    private static final int FADE_IN_START_TICK = 0;

    /** 开场渐黑时长：透明 → 纯黑（1.0 秒；此期间正视前方、末隐藏）。 */
    private static final int FADE_IN_DARKEN_TICKS = 20;

    /** 开场纯黑停留时长：在 100% 纯黑遮罩内完成末现身。 */
    private static final int FADE_IN_BLACK_STAY_TICKS = 2;

    /** 开场黑场消退时长：纯黑 → 透明（0.5 秒）。 */
    private static final int FADE_IN_CLEAR_TICKS = 10;

    /** 末现身的时刻：渐黑 1 秒刚达纯黑后。 */
    private static final int ACTOR_REVEAL_TICK = FADE_IN_DARKEN_TICKS + 1;

    /** 黑场完全消退后、登场动画开始前的透明缓冲，确保 descend 零黑场叠加。 */
    private static final int POST_FADE_IN_GAP_TICKS = 2;

    /** 登场动画开始时刻（= 渐黑 20 + 纯黑保持 2 + 消退 10 + 缓冲 2 = 34）。 */
    private static final int ANIMATION_START_TICK =
            FADE_IN_DARKEN_TICKS + FADE_IN_BLACK_STAY_TICKS + FADE_IN_CLEAR_TICKS + POST_FADE_IN_GAP_TICKS;

    /** 动画结束后、淡出开始前的间隔。 */
    private static final int PRE_FADE_OUT_GAP_TICKS = 2;

    /** 淡出开始时刻：透明 → 纯黑（= 34 + 120 + 2 = 156）。 */
    private static final int FADE_OUT_START_TICK =
            ANIMATION_START_TICK + ANIMATION_DURATION_TICKS + PRE_FADE_OUT_GAP_TICKS;

    /** 淡出（到纯黑）用时。 */
    private static final int FADE_OUT_IN_TICKS = 20;

    /** CG 在"已经纯黑"之后再保留的 tick 数，给 stopCutscene 留出纯黑遮罩。 */
    private static final int FADE_OUT_BLACK_HOLD_IN_CG_TICKS = 2;

    /** 黑场在 CG 结束后继续保持纯黑的时间（fdlib 侧独立计时）。 */
    private static final int FADE_OUT_STAY_TICKS = 10;

    /** 黑场从纯黑恢复到透明的用时（fdlib 侧独立计时）。 */
    private static final int FADE_OUT_RECOVER_TICKS = 20;

    /**
     * 整条过场时长（tick）＝ 渐黑 20 + 纯黑 2 + 消退 10 + 缓冲 2 + 动画 120 + 缓冲 2 + 淡出 20 + 纯黑保持 2 = 178。
     * <p>
     * ⚠️ 它不再等于动画长度：动画被安排在 {@link #ANIMATION_START_TICK} 开始，
     * 相机轨迹按动画内时间烘制（见 {@code distanceAt}/{@code elevationAt} 的偏移）。
     */
    private static final int TOTAL_DURATION_TICKS =
            FADE_OUT_START_TICK + FADE_OUT_IN_TICKS + FADE_OUT_BLACK_HOLD_IN_CG_TICKS;

    /** 玩家隐身在整条过场结束后再多留的 tick 数（覆盖客户端收包/接管余量）。 */
    private static final int INVISIBILITY_MARGIN_TICKS = 20;

    // ===================== 时间轴断点（tick）=====================

    /** ① 结束 / ② 开始：0.8 秒 —— 低位仰角保持结束，开始爬升。 */
    private static final int T_RISE_START = 16;

    /** ② 结束 / ③ 开始：1.2 秒 —— 爬升到位，此后一直保持到 2.2 秒。 */
    private static final int T_RISE_END = 24;

    /** ③ 结束 / ④ 开始：2.2 秒 —— 高位保持结束，开始"仰角下拉 + 相机推进"。 */
    private static final int T_SNAP_START = 44;

    /** ④ 结束 / ⑤ 开始：2.5 秒 —— 已到平视 + 3 格，此后**全程静止**。 */
    private static final int T_SNAP_END = 50;

    // ===================== 仰角（度；正 = 上看 = 游戏内 xRot 取负）=====================

    /** 主体演出初段（0–16 tick）仰角：游戏内 {@code xRot = −24.75}。 */
    private static final double PITCH_LOW_DEG = 24.75D;

    /** 高位仰角：游戏内 {@code xRot = −46.00}。 */
    private static final double PITCH_HIGH_DEG = 46.0D;

    /** 平视。 */
    private static final double PITCH_LEVEL_DEG = 0.0D;

    // ===================== 机位 =====================

    /** 第①～④段的机位距离（格）：用户给定"距离末 8 格"。 */
    private static final double VIEW_DISTANCE_FAR = 8.0D;

    /** 第⑤段推近后的机位距离（格）：用户给定"来到距离末 3 格"。 */
    private static final double VIEW_DISTANCE_NEAR = 3.0D;

    /**
     * 烘进轨迹的相机高度（相对末的脚底，格）。{@code 1.62} = 原版玩家站立眼高
     * （{@code Player.DEFAULT_EYE_HEIGHT}）；整段不变（用户要求推近后"依旧平视"）。
     * <p>
     * ⚠️ <b>这是"我们写进轨迹的高度"，不等于"最终渲染出来的高度"</b>：
     * fdlib 把相机挂在它自己的 {@code ClientCameraEntity} 上，而那个实体的眼高是 {@code 0.2 × 0.85}；
     * 原版 {@code Camera} 还会叠一层平滑眼高，切换后从玩家的 1.62 逐渐衰减过去
     * ⇒ <b>开场头几帧的实际机位会偏高，而且是平滑过渡的</b>。
     * <br>所以实机若觉得"开场略高"，<b>先别调 {@code PITCH_START_DEG}</b>（那是需求值，调它会连带
     * 改掉整段的视线落点），先确认是不是这个过渡造成的。
     */
    private static final double VIEW_EYE_HEIGHT = 1.62D;

    /**
     * 关键点采样间隔（tick）。本版取 <b>1</b>（121 个关键点）。
     * <p>
     * 取 1 而不是 2 的理由：第⑤段要在 **6 tick 内同时**转 46° 与推 5 格（约 7.7°/tick、0.83 格/tick），
     * 第①段是 5 tick 内转 37.5°。2 tick 的采样会把这两段切成可见的折线。
     * 1 tick 采样的代价只是包大一点（约 10 KB，每条 CG 只发一次）。
     */
    private static final int SAMPLE_STEP = 1;

    // ===================== 观察者隐身 =====================

    /** 隐身等级：{@code amplifier = 1} 即游戏内显示的"隐身 II"。 */
    private static final int INVISIBILITY_AMPLIFIER = 1;

    @Override
    public String name() {
        return NAME;
    }

    /**
     * 登场 CG 播完 ⇒ 授予 {@code beloong:npc/1_0}（"末的登场"）。
     * <p>
     * 它是第一段对话的窗口起点（{@code npc_dialogue/mo.json} 第一条回复写在 {@code [1_0, 1_1)}），
     * 也是"还要不要再播这段 CG"的判据（见 {@code NpcPrologueHandler}）。
     * 失败/中断的语义见 {@link com.zonlong.beloong.cg.CgAnimation#completionAdvancement()}。
     */
    @Override
    protected ResourceLocation completionAdvancement() {
        return ResourceLocation.parse("beloong:npc/1_0");
    }

    @Override
    public String animationName() {
        return ANIMATION_NAME;
    }

    /** 登场动画在 CG 内延迟 {@link #ANIMATION_START_TICK} tick 启动（渐黑 1s → 现身 → 消退 0.5s → 起表）。 */
    @Override
    public int animationDelayTicks() {
        return ANIMATION_START_TICK;
    }

    /** 渐黑 1 秒后（纯黑遮罩下）让末现身，随后黑场消退 0.5 秒（视角全程保持平视）。 */
    @Override
    public int actorRevealDelayTicks() {
        return ACTOR_REVEAL_TICK;
    }

    /** 渐黑 1 秒期间隐藏演员，避免在正视前方的渐黑画面里看到站立姿势的末。 */
    @Override
    public boolean hidesActorBeforeAnimation() {
        return true;
    }

    /**
     * 观察者隐身时长按实际 CG 总时长动态派生（当前 178 + 余量 20 = 198 tick ≈ 9.9 秒；无粒子、不显示图标）。
     * <p>
     * 理由与代价见 {@link CgAnimation#viewerInvisibilityTicks(int)} 的注释：fdlib 不隐藏玩家自己的身体，
     * 而 NeoForge 的 {@code LevelRenderer} 补丁会在"相机不是玩家"时把本地玩家渲染出来。
     */
    @Override
    protected int viewerInvisibilityTicks(int totalTicks) {
        return totalTicks + INVISIBILITY_MARGIN_TICKS;
    }

    @Override
    protected int viewerInvisibilityAmplifier() {
        return INVISIBILITY_AMPLIFIER;
    }

    @Override
    protected CutsceneData build(CgContext ctx) {

        // ⚠️ 三个 easing/curve 都必须是 LINEAR，见 CgContext.track 的 javadoc：
        //    fdlib 的关键点只能等距（t = i/(n-1) × 总时长），任何非线性映射都会让
        //    采样点与播放点错位；本 CG 的缓动已经全部烘进 distanceAt / elevationAt 的采样值里。
        CutsceneData data = CutsceneData.create()
                .time(TOTAL_DURATION_TICKS)
                .stopMode(CutsceneData.StopMode.AUTOMATIC)
                .moveCurveType(CurveType.LINEAR)
                .timeEasing(EasingType.LINEAR)
                .lookEasing(EasingType.LINEAR);

        List<CameraPos> track = ctx.track(
                TOTAL_DURATION_TICKS,
                SAMPLE_STEP,
                tick -> ctx.towardViewer(distanceAt(tick)).add(0.0D, VIEW_EYE_HEIGHT, 0.0D),
                MoEntrance::elevationAt);
        for (CameraPos pos : track) {
            data.addCameraPos(pos);
        }
        // 开场：透明 → 纯黑（1.0s）→ 纯黑保持（2 tick，内切仰视并现身）→ 消退（0.5s）。
        data.addScreenEffect(FADE_IN_START_TICK, FDScreenEffects.SCREEN_COLOR,
                new ScreenColorData(0.0F, 0.0F, 0.0F, 1.0F),
                FADE_IN_DARKEN_TICKS, FADE_IN_BLACK_STAY_TICKS, FADE_IN_CLEAR_TICKS);
        // 收场：透明 → 纯黑（1.0s），CG 在纯黑内结束后黑场继续 hold + 渐亮（stay/out 由 fdlib 独立计时）。
        data.addScreenEffect(FADE_OUT_START_TICK, FDScreenEffects.SCREEN_COLOR,
                new ScreenColorData(0.0F, 0.0F, 0.0F, 1.0F),
                FADE_OUT_IN_TICKS, FADE_OUT_STAY_TICKS, FADE_OUT_RECOVER_TICKS);
        return data;
    }

    /**
     * 写死的**机位距离**曲线（格，水平）。
     * <p>
     * 第①～④段恒为 {@link #VIEW_DISTANCE_FAR}；第⑤段（{@link #T_SNAP_START} → {@link #T_SNAP_END}，
     * 与仰角下拉**同一窗口**）用 {@link FDEasings#easeInOut} 平滑推到 {@link #VIEW_DISTANCE_NEAR}
     * （用户原话"平滑推进"）；之后恒为近距。
     */
    private static double distanceAt(double tick) {
        double animTick = tick - ANIMATION_START_TICK;
        if (animTick <= 0 || animTick <= T_SNAP_START) {
            return VIEW_DISTANCE_FAR;
        }
        if (animTick >= T_SNAP_END) {
            return VIEW_DISTANCE_NEAR;
        }
        double p = (animTick - T_SNAP_START) / (double) (T_SNAP_END - T_SNAP_START);
        return lerp(VIEW_DISTANCE_FAR, VIEW_DISTANCE_NEAR, FDEasings.easeInOut((float) p));
    }

    /**
     * 写死的**仰角**曲线（度，正 = 上看）。参数是过场内的 tick，**可能带小数**
     * —— 采样时刻由 {@link CgContext#track} 按 fdlib 的公式反算，见那里的说明。
     * <p>
     * 六段：甩低（{@code easeOut}）→ 保持 → 爬升（{@code easeInOut}）→ 长保持 → 下拉 → 平视保持。
     * <p>
     * 第⑤段用**线性**：用户原话是"快速下拉"，6 tick 转 46°（约 7.7°/tick），
     * 匀速下沉正好对应"快速"；而同一窗口里的距离刻意用 {@code easeInOut}（"平滑推进"）。
     * <p>
     * 其余缓动源用 fdlib 的 {@link FDEasings}（{@code easeOut} / {@code easeInOut}），
     * 与 FDBosses 自己的过场同一族函数，整包观感一致。
     */
    private static double elevationAt(double tick) {
        // 开场渐黑与黑场消退期间（tick < 34）全程平视 0°，不抬头仰视。
        double animTick = tick - ANIMATION_START_TICK;
        if (animTick < 0.0D) {
            return PITCH_LEVEL_DEG;
        }
        // 主体演出 0–16 tick 统一保持仰角 24.75°。
        if (animTick <= T_RISE_START) {
            return PITCH_LOW_DEG;
        }
        if (animTick <= T_RISE_END) {
            double p = (animTick - T_RISE_START) / (double) (T_RISE_END - T_RISE_START);
            return lerp(PITCH_LOW_DEG, PITCH_HIGH_DEG, FDEasings.easeInOut((float) p));
        }
        if (animTick <= T_SNAP_START) {
            return PITCH_HIGH_DEG;
        }
        if (animTick <= T_SNAP_END) {
            double p = (animTick - T_SNAP_START) / (double) (T_SNAP_END - T_SNAP_START);
            return lerp(PITCH_HIGH_DEG, PITCH_LEVEL_DEG, p);
        }
        return PITCH_LEVEL_DEG;
    }

    private static double lerp(double from, double to, double p) {
        return from + (to - from) * p;
    }
}
