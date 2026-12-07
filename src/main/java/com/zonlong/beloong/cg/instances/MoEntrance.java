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
 * <h2>总时间轴（186 tick ≈ 9.3 秒，2026-12-07 静帧开场与黑场收尾）</h2>
 * <pre>
 *   tick        画面
 *   0  → 20     纯黑（开场 1.0 秒；仰角 24.75°，末隐藏，tick 18 现身并定格 descend[0]）
 *   20 → 40     纯黑 → 透明（亮入 1.0 秒；末保持 descend[0] 静止，机位 8.6 → 8.0 格轻推）
 *   40 → 42     透明保持 2 tick（确保 descend 零黑场叠加）
 *   42 → 162    descend 登场动画（120 tick，0–16 tick 仰角 24.75°，后续段照旧）
 *   162 → 164   动画收尾缓冲 2 tick（保持 descend 末帧）
 *   164 → 184   透明 → 纯黑（结尾淡出 1.0 秒；保持 descend 末帧）
 *   184 → 186   纯黑保持 2 tick（tick 185 在纯黑内清表情切 idle；CG 在纯黑下结束并归还镜头）
 *   +10 / +20   黑场继续 hold 10 tick，再用 20 tick 渐亮（黑场独立于 CG 生命周期）
 * </pre>
 * 演员（末）在 <b>0 → 18</b> 之间由 {@link #hidesActorBeforeAnimation()} 隐藏，
 * 开场纯黑结束前 2 tick（{@link #ACTOR_REVEAL_TICK} = 18）取消隐藏并定格在 {@code descend} 第 0 帧；
 * 亮入 1 秒 + 缓冲 2 tick 后于 {@link #ANIMATION_START_TICK} = 42 无缝破冻起播。
 *
 * <h2>相机分段（主体演出偏移 {@link #ANIMATION_START_TICK} = 42 tick；亮入段 tick 20 → 40 由 8.6 → 8.0 格 ease-out 轻推）</h2>
 * <pre>
 *   段  秒区间        tick       相机距离         仰角（游戏内 xRot）      缓动
 *   ①   0 → 0.8       0 → 16     8.0 格           保持 −24.75             —
 *   ②   0.8 → 1.2    16 → 24     8.0 格           −24.75 → −46.00        ease-in-out
 *   ③   1.2 → 2.2    24 → 44     8.0 格           保持 −46.00             —
 *   ④   2.2 → 2.5    44 → 50     8.0 → 3.5        −46.00 → 0（平视）      仰角 linear / 距离 ease-in-out
 *   ⑤   2.5 → 6.0    50 → 120    3.5 → 2.8        保持 0                  ease-out（后段慢推）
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

    /** 开场纯黑时长：0 tick 起直接全黑 1.0 秒（末隐藏，第 18 tick 现身并定格在 descend[0]）。 */
    private static final int OPENING_BLACK_STAY_TICKS = 20;

    /** 末现身并进入第 0 帧定格的时刻：开场纯黑结束前 2 tick，确保亮入前已稳定渲染到第 0 帧。 */
    private static final int ACTOR_REVEAL_TICK = OPENING_BLACK_STAY_TICKS - 2;

    /** 开场黑场消退时长：纯黑 → 透明（1.0 秒；期间末保持 descend[0] 静止，机位 8.6 → 8.0 格轻推）。 */
    private static final int OPENING_FADE_OUT_TICKS = 20;

    /** 黑场完全消退后、破冻开播前的透明缓冲（0.1 秒），确保 descend 零黑场叠加。 */
    private static final int POST_OPENING_GAP_TICKS = 2;

    /** 登场动画破冻起播时刻（= 20 + 20 + 2 = 42）。 */
    private static final int ANIMATION_START_TICK =
            OPENING_BLACK_STAY_TICKS + OPENING_FADE_OUT_TICKS + POST_OPENING_GAP_TICKS;

    /** 动画结束后、结尾淡出开始前的间隔（末保持 descend 末帧）。 */
    private static final int PRE_FADE_OUT_GAP_TICKS = 2;

    /** 结尾淡出开始时刻：透明 → 纯黑（= 42 + 120 + 2 = 164；全程保持 descend 末帧）。 */
    private static final int FADE_OUT_START_TICK =
            ANIMATION_START_TICK + ANIMATION_DURATION_TICKS + PRE_FADE_OUT_GAP_TICKS;

    /** 结尾淡出（透明 → 纯黑）用时（1.0 秒）。 */
    private static final int FADE_OUT_IN_TICKS = 20;

    /** 服务端在结尾 100% 纯黑遮罩内清除 descend 切回 idle 的时刻（= 164 + 20 + 1 = 185）。 */
    private static final int EMOTE_CLEAR_TICK = FADE_OUT_START_TICK + FADE_OUT_IN_TICKS + 1;

    /** CG 在达到纯黑后再保留的 tick 数，确保在纯黑遮罩内结束并归还镜头。 */
    private static final int FADE_OUT_BLACK_HOLD_IN_CG_TICKS = 2;

    /** 结尾纯黑总停留时间（fdlib 侧独立计时；归还镜头后剩余约 8 tick 纯黑盖住 5 tick 回 idle 过渡）。 */
    private static final int FADE_OUT_STAY_TICKS = 10;

    /** 结尾黑场从纯黑恢复到透明的用时（fdlib 侧独立计时，1.0 秒）。 */
    private static final int FADE_OUT_RECOVER_TICKS = 20;

    /**
     * 整条过场时长（tick）＝ 开场纯黑 20 + 消退 20 + 缓冲 2 + 动画 120 + 缓冲 2 + 淡出 20 + 纯黑保持 2 = 186。
     */
    private static final int TOTAL_DURATION_TICKS =
            FADE_OUT_START_TICK + FADE_OUT_IN_TICKS + FADE_OUT_BLACK_HOLD_IN_CG_TICKS;

    /** 玩家隐身在整条过场结束后再多留的 tick 数（206 tick = 10.3 秒）。 */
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

    /** 开场纯黑与亮入起点距离（格）：亮入 1.0 秒内由 8.6 轻推至 8.0 格（选项 A）。 */
    private static final double VIEW_DISTANCE_INTRO = 8.6D;

    /** 主体演出前段（anim 0–44）距离（格）。 */
    private static final double VIEW_DISTANCE_FAR = 8.0D;

    /** 下坠推近到位距离（格，anim 50）。 */
    private static final double VIEW_DISTANCE_LAND = 3.5D;

    /** 后段慢推终点与收尾末帧近景距离（格，anim 120 及结尾淡出）。 */
    private static final double VIEW_DISTANCE_FINAL = 2.8D;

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

    /** 登场动画在 CG 内延迟 {@link #ANIMATION_START_TICK} tick 破冻起播（纯黑 1.0s → 亮入 1.0s → 缓冲 2 tick）。 */
    @Override
    public int animationDelayTicks() {
        return ANIMATION_START_TICK;
    }

    /** 开场纯黑结束前 2 tick（第 18 tick）解除隐藏并同步定格在 descend 第 0 帧。 */
    @Override
    public int actorRevealDelayTicks() {
        return ACTOR_REVEAL_TICK;
    }

    /** 开场纯黑前段（0 → 18 tick）隐藏演员，避免在定格就位前露出站立姿态。 */
    @Override
    public boolean hidesActorBeforeAnimation() {
        return true;
    }

    /** 演员在开场纯黑中现身时即定格在 descend 第 0 帧，亮入后再无缝破冻起播。 */
    @Override
    public boolean freezesFirstFrameBeforeAnimation() {
        return true;
    }

    /** 动画播完后保持末帧进入结尾黑场，于第 185 tick（100% 纯黑遮罩内）切回 idle。 */
    @Override
    public int emoteClearDelayTicks() {
        return EMOTE_CLEAR_TICK;
    }

    /**
     * 观察者隐身时长按实际 CG 总时长动态派生（当前 186 + 余量 20 = 206 tick ≈ 10.3 秒；无粒子、不显示图标）。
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
        // 开场主黑场：tick 1..20 纯黑 1.0，tick 21..40 用 1.0 秒线性消退至透明。
        data.addScreenEffect(0, FDScreenEffects.SCREEN_COLOR,
                new ScreenColorData(0.0F, 0.0F, 0.0F, 1.0F),
                0, OPENING_BLACK_STAY_TICKS, OPENING_FADE_OUT_TICKS);
        // 首帧遮蔽补丁 ×2：绕开 FDLib ScreenEffect#isStayTime(0) 的 time > 0 缺陷（消除第 0 tick 50ms 漏闪）。
        // tick 0 合并遮蔽率 99.75%，tick 1..19 被主黑场 1.0 盖住，tick 20 结束自动移除，不影响主黑场消退。
        data.addScreenEffect(0, FDScreenEffects.SCREEN_COLOR,
                new ScreenColorData(0.0F, 0.0F, 0.0F, 1.0F),
                0, 0, OPENING_BLACK_STAY_TICKS);
        data.addScreenEffect(0, FDScreenEffects.SCREEN_COLOR,
                new ScreenColorData(0.0F, 0.0F, 0.0F, 1.0F),
                0, 0, OPENING_BLACK_STAY_TICKS);
        // 收场：保持 descend 末帧透明 → 纯黑（1.0s），tick 185 在纯黑内切回 idle，
        // tick 186 在纯黑内结束 CG，随后 fdlib 继续 hold 约 8 tick 盖住过渡再用 1.0s 渐亮。
        data.addScreenEffect(FADE_OUT_START_TICK, FDScreenEffects.SCREEN_COLOR,
                new ScreenColorData(0.0F, 0.0F, 0.0F, 1.0F),
                FADE_OUT_IN_TICKS, FADE_OUT_STAY_TICKS, FADE_OUT_RECOVER_TICKS);
        return data;
    }

    /**
     * 写死的**机位距离**曲线（格，水平）。
     * <p>
     * 开场纯黑保持 {@link #VIEW_DISTANCE_INTRO}，亮入 1.0 秒内用 {@link FDEasings#easeOut} 轻推到
     * {@link #VIEW_DISTANCE_FAR}；第⑤段与仰角下拉**同一窗口**用 {@link FDEasings#easeInOut} 推到
     * {@link #VIEW_DISTANCE_LAND}，之后到动画结束慢推到 {@link #VIEW_DISTANCE_FINAL}。
     */
    private static double distanceAt(double tick) {
        if (tick <= OPENING_BLACK_STAY_TICKS) {
            return VIEW_DISTANCE_INTRO;
        }
        int openingClearEnd = OPENING_BLACK_STAY_TICKS + OPENING_FADE_OUT_TICKS;
        if (tick < openingClearEnd) {
            double p = (tick - OPENING_BLACK_STAY_TICKS) / (double) OPENING_FADE_OUT_TICKS;
            return lerp(VIEW_DISTANCE_INTRO, VIEW_DISTANCE_FAR, FDEasings.easeOut((float) p));
        }
        double animTick = tick - ANIMATION_START_TICK;
        if (animTick <= T_SNAP_START) {
            return VIEW_DISTANCE_FAR;
        }
        if (animTick < T_SNAP_END) {
            double p = (animTick - T_SNAP_START) / (double) (T_SNAP_END - T_SNAP_START);
            return lerp(VIEW_DISTANCE_FAR, VIEW_DISTANCE_LAND, FDEasings.easeInOut((float) p));
        }
        if (animTick < ANIMATION_DURATION_TICKS) {
            double p = (animTick - T_SNAP_END) / (double) (ANIMATION_DURATION_TICKS - T_SNAP_END);
            return lerp(VIEW_DISTANCE_LAND, VIEW_DISTANCE_FINAL, FDEasings.easeOut((float) p));
        }
        return VIEW_DISTANCE_FINAL;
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
        double animTick = tick - ANIMATION_START_TICK;
        // 开场全黑、定格亮入、透明缓冲与主体演出 0–16 tick 全程保持仰角 24.75°。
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
