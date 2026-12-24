package com.zonlong.beloong.cg;

import com.finderfeed.fdlib.FDLibCalls;
import com.finderfeed.fdlib.systems.cutscenes.CutsceneData;
import com.zonlong.beloong.BeLoongCore;
import com.zonlong.beloong.entity.NpcEntity;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.UUID;

/**
 * 一条过场动画（CG）的**抽象配方** —— 每个 CG 一个子类，数值全部写死在子类里。
 *
 * <h2>职责边界</h2>
 * <ul>
 *   <li>子类只描述"**镜头怎么走**"（{@link #build}，纯函数）与"**目标播哪条动画**"（{@link #animationName}）；</li>
 *   <li>发不发包、什么顺序、失败怎么办 —— 全部由 {@link #play} 一个地方决定。</li>
 * </ul>
 *
 * <h2>为什么 {@code play} 是 {@code final}</h2>
 * 与 {@code NpcEntity.switchState} 那条"状态切换的唯一副作用集中点"同源：本系统刻意**不持有任何运行期状态**
 * （服务端在一个 tick 内烘好轨迹、触发动画、发两个包就撒手），所以"发什么包、按什么顺序、何时放弃"
 * 必须只有一份实现。若允许子类覆写，N 个 CG 类会长出 N 份略有差异的发包逻辑，
 * 而这类差异不会在编译期暴露、只会在实机上表现为"某一条 CG 偶尔不灵"。
 *
 * <h2>{@link #play} 里的四条预检（缺一条都会静默产生坏状态）</h2>
 * <ol>
 *   <li><b>方向退化</b>（观察者与锚点水平重合）⇒ 返回 0。{@link CgContext#of} 会返回 {@code null}；
 *       归一化一个零向量会得到 NaN，再喂进 {@code CameraPos} 就是一个看不出原因的坏镜头。</li>
 *   <li><b>{@link #build} 抛异常</b> ⇒ 捕获后返回 0。照 {@code EmoteAnimationLookup} 捕 {@code Throwable}
 *       的先例：宁可退化成"这一条没播放"，也不让某条 CG 的 bug 崩掉命令分发。</li>
 *   <li><b>轨迹列表为空、或 {@code time <= 0}</b> ⇒ 返回 0，<b>并且不触发动画</b>。★ 这条不是防御性编程，
 *       是一个**已核实的崩溃面**：fdlib 客户端 {@code CutsceneCameraHandler.startCutscene} 里
 *       {@code data.getCameraPositions().getFirst()} <b>没有任何判空</b>
 *       ⇒ 空列表会让**客户端在收包那一刻抛 {@code NoSuchElementException}**；
 *       而 {@code LinearCameraMotion}/{@code CatmullRomCameraMotion} 还会在**每 tick** 的
 *       {@code calculateCameraPosition} 里再抛一次。
 *       后半句（{@code time <= 0}）守的是 fdlib 的进度计算 {@code currentTime / cutsceneTime}
 *       —— 为 0 会算出 NaN 机位。本 CG 恒为 120，这道闸防的是**将来的 CG 类**。
 *       这条预检对应项目既有教训
 *       "**对方零校验时，预检必须由我们做**"（{@code memory/learned-patterns.md}）。</li>
 *   <li><b>声明了动画但目标不是 {@link NpcEntity}</b> ⇒ 返回 0。表情系统只存在于 NPC 基类上；
 *       静默跳过会让作者以为"动画播了只是没看见"。
 *       （正常路径上命令层已经先挡了一道，这里是**独立的第二道保险**，同
 *       {@code NpcEntity.resetToDefault} 里那句无条件 {@code setNoGravity(false)} 的取舍。）</li>
 * </ol>
 *
 * <p>除预检之外，{@link #play} 还会在发包前做一件**表现层**的事：
 * 若本 CG 声明了 {@link #viewerInvisibilityTicks(int)}，就给观察者上一个原版隐身效果
 * （理由与代价见该方法的注释 —— 简言之：fdlib 不隐藏玩家自己的身体）。
 *
 * <p>设计文档：{@code docs/plans/2026-09-30-cg-system-design.md}（§1 架构 / §2 组件 / §5 错误处理）。
 */
public abstract class CgAnimation {

    /** 多段串联过场的单条表情调度项（时刻相对 CG 起点，模式见 {@code NpcEntity.EMOTE_MODE_*}）。 */
    public record EmoteCue(int delayTicks, String animationName, int playbackMode) {}

    /** CG 的指令名（如 {@code mo_entrance}），也是 {@code CgRegistry} 的键。 */
    public abstract String name();

    /**
     * 要在目标身上播的动画名，交给表情系统（{@code NpcEntity.setEmote}）。
     * <p>
     * <b>空串 = 这条 CG 不动画</b>（只动相机）—— 于是"镜头类 CG"与"演出类 CG"共用同一套下发路径。
     */
    public abstract String animationName();

    /**
     * 把这条 CG 编排成一个过场。**纯函数**：不发包、不改世界、不读磁盘。
     *
     * @param ctx 只读上下文（锚点 = 目标位置，anchorToViewer = "锚点 → 观察者"的水平单位向量）
     * @return 过场数据；其 {@code time(...)} 必须与 {@code stopMode(AUTOMATIC)} 配套
     *         （fdlib 里只有 {@code AUTOMATIC} 会在播完后自行归还相机）
     */
    protected abstract CutsceneData build(CgContext ctx);

    /**
     * 过场期间给**观察者自己**上的隐身效果时长（tick）。{@code 0} = 不上（默认）。
     *
     * <h2>为什么需要它</h2>
     * fdlib 的过场只隐藏 HUD 与第一人称的"手"（`RenderHandEvent`），
     * <b>不隐藏玩家自己的身体</b>。原因我们核实到了源码级 —— NeoForge 给 `LevelRenderer`
     * 打了补丁（原文注释 {@code // Neo: render local player entity when it is not the camera entity}）：
     * <pre>
     *   &amp;&amp; (!(entity instanceof LocalPlayer) || camera.getEntity() == entity
     *       || (entity == minecraft.player &amp;&amp; !minecraft.player.isSpectator()))
     * </pre>
     * 相机换成 fdlib 的 {@code ClientCameraEntity} 之后，最后那个子条件为真
     * ⇒ <b>本地玩家会被渲染</b>。vanilla 第一人称之所以看不到自己，只是因为那时相机就是玩家本人。
     * <p>
     * 顺带纠正一个易犯的误判：fdlib 强制 {@code LocalPlayer#isControlledCamera()} 为 true
     * <b>并不影响渲染</b> —— 它只决定"还发不发玩家的移动/旋转包""input 是否灌进 xxa/zza"
     * "shift 是否控制垂直飞行"（{@code LocalPlayer:277/689/842}）。
     *
     * <h2>⚠️ 这条路的已知代价（用户 2026-09-30 实测后明确接受）</h2>
     * 走的是**原版隐身效果**，因此：
     * <ol>
     *   <li>效果会同步给其他玩家 ⇒ 这几秒里<b>别人也看不见你</b>；</li>
     *   <li>{@code isInvisible} 会改变<b>生物索敌</b>与 {@code isInvisibleTo} 的语义；</li>
     *   <li><b>它只隐藏"身体模型"这一层</b> —— {@code LivingEntityRenderer.render} 只对主模型做
     *       {@code isBodyVisible} 门控，而 {@code HumanoidArmorLayer} 与 {@code ItemInHandLayer}
     *       都<b>不检查隐身</b> ⇒ <b>盔甲 / 手持物 / 鞘翅照旧渲染</b>。
     *       机位在 t=0 恰在玩家眼位上，而 {@code armorCutoutNoCull} 不做背面剔除
     *       ⇒ 穿甲时可能看到"贴脸的盔甲几何"。<b>实机验收请脱甲、清空双手。</b></li>
     *   <li>若玩家已有一个<b>等级更高</b>的隐身，我们的实例会被挂进 {@code hiddenEffect}
     *       （{@code MobEffectInstance.update}）⇒ 隐身时长要等原效果结束后才生效，
     *       "按 CG 总时长自动结束"不再是字面事实。极端边界，知道即可。</li>
     *   <li>若玩家所在队伍开了 {@code seeFriendlyInvisibles}，自己与自己必然同队 ⇒
     *       {@code isInvisibleTo} 为 false ⇒ 身体会以约 15% 不透明度渲染出来。原版默认不开启。</li>
     * </ol>
     * <p>
     * 换来的是"**零新增状态、零恢复逻辑**" —— 效果到点自动结束，我们不需要（也无法）知道 CG 何时结束。
     * 这与"用原版系统当状态存储、自己只做只读闸门"是同一路取舍。
     *
     * @see #viewerInvisibilityAmplifier()
     */
    protected int viewerInvisibilityTicks(int totalTicks) {
        return 0;
    }

    /**
     * 隐身效果的等级（{@code amplifier}）。{@code 1} 即游戏内显示的"隐身 II"。
     *
     * @see #viewerInvisibilityTicks(int)
     */
    protected int viewerInvisibilityAmplifier() {
        return 0;
    }

    /** 声明本条过场结束时授予的进度。空值表示没有进度奖励。 */
    @Nullable
    protected ResourceLocation completionAdvancement() {
        return null;
    }

    /**
     * 整条过场链的总时长（tick）—— 包含 {@code nextCutscene} 链接的后续段。
     * <p>
     * 任何一段时长为 0/负数、或链上出现**同一个对象**（环）⇒ 返回 0，由 {@link #play} 拒绝播放。
     * 用 {@link IdentityHashMap} 按对象判环，而不是按 equals：{@code CutsceneData} 没有值语义，
     * "两个字段相同的不同过场"是完全合法的。
     * <p>
     * <b>为什么不能只看 {@code data.getCutsceneTime()}：</b>FDLib 的完成信号按整条时间轴判定，
     * 而 {@code getCutsceneTime()} 只描述单段；用单段时长算出的"完成时刻"会早于实际播放结束。
     */
    public static int totalCutsceneTicks(CutsceneData first) {
        IdentityHashMap<CutsceneData, Boolean> seen = new IdentityHashMap<>();
        int total = 0;
        for (CutsceneData data = first; data != null; data = data.getNextCutscene()) {
            if (seen.put(data, Boolean.TRUE) != null) {
                return 0;
            }
            if (data.getCutsceneTime() <= 0) {
                return 0;
            }
            total += data.getCutsceneTime();
        }
        return total;
    }

    /**
     * 表情动画在过场内的启动延迟（tick）。{@code 0} = 立即启动（默认）。
     * <p>
     * 声明了正值时，{@link #play} 不会立刻给演员设表情；改为在演出开始后的第
     * {@code animationDelayTicks()} tick 由 {@code CgCompletionHandler} 触发。
     * 配合 {@link #hidesActorBeforeAnimation()} 可以在开场黑场里藏住演员。
     */
    public int animationDelayTicks() {
        return 0;
    }

    /**
     * 演员在过场内解除隐藏的延迟（tick）。默认与 {@link #animationDelayTicks()} 一致；
     * 若希望演员早于表情动画现身（例如在纯黑转场中先现身、黑场消退后再起播动画），可单独覆写本方法。
     * 仅在 {@link #hidesActorBeforeAnimation()} 为 {@code true} 时生效。
     */
    public int actorRevealDelayTicks() {
        return this.animationDelayTicks();
    }

    /**
     * 动画开始前是否要隐藏演员本体（默认 {@code false}）。
     * <p>
     * 需配合正的 {@link #actorRevealDelayTicks()} 使用；隐藏标记是瞬态的同步数据，
     * 任何退出路径都会由 {@code CgCompletionHandler#release} 清掉。
     */
    public boolean hidesActorBeforeAnimation() {
        return false;
    }

    /**
     * 演员现身后、正式开播动画前是否将动画定格在第 0 帧（默认 {@code false}）。
     * <p>
     * 为 {@code true} 时，必须同时满足 {@link #hidesActorBeforeAnimation()} 为 {@code true}、
     * {@link #animationName()} 非空，且 {@link #actorRevealDelayTicks()} &lt; {@link #animationDelayTicks()}。
     */
    public boolean freezesFirstFrameBeforeAnimation() {
        return false;
    }

    /**
     * CG 托管表情时，由服务端在过场内主动清除表情切回基础姿态的延迟（tick）。{@code 0} = 不启用（默认）。
     * <p>
     * 设为正值时，动画以 {@link NpcEntity#EMOTE_MODE_CG_PLAY_AND_HOLD} 播放并在播完后保持最后一帧，
     * 直到过场开始后第 {@code emoteClearDelayTicks()} tick（通常位于结尾纯黑遮罩内）才清除表情。
     */
    public int emoteClearDelayTicks() {
        return 0;
    }

    /**
     * 多段表情串联时间表（默认空列表 = 走单条 {@link #animationName()} 逻辑）。
     * <p>
     * 非空时优先于 {@link #animationName()}，每条 {@link EmoteCue} 按相对过场起点的
     * {@code delayTicks} 顺序触发，适用于由多支资产动画拼接而成的长演出。
     */
    protected List<EmoteCue> emoteSequence() {
        return List.of();
    }

    /**
     * 开场第 0 tick 是否将演员朝向对齐并全程锁定面向观察者（默认 {@code false}）。
     * <p>
     * 贴脸特写类 CG 启用此开关后，演员在纯黑遮罩内即完成双端对齐，且过场期间不受旁人靠近干扰。
     */
    public boolean facesViewerOnStart() {
        return false;
    }

    /** 下发普通 CG，保留命令播放失败时补授进度的规则。 */
    public final int play(ServerPlayer viewer, Entity target) {
        Vec3 origin = target.isAddedToLevel() ? viewer.position() : projectionOrigin(viewer,target);
        return this.play(viewer, target, UUID.randomUUID(), origin, false);
    }

    /** 未入世界的私人演员可按场地给定机位基准，不改变指令播放使用的真实观众方位。 */
    protected Vec3 projectionOrigin(ServerPlayer viewer, Entity target) {
        return viewer.position();
    }

    /** 下发序章 CG，以入口落点计算构图，并等待客户端开播确认。 */
    public final int playOpening(ServerPlayer viewer, Entity target, UUID sessionId, Vec3 landing) {
        return this.play(viewer, target, sessionId, landing, true);
    }

    private int play(ServerPlayer viewer, Entity target, UUID sessionId, Vec3 viewOrigin, boolean opening) {
        if (!CgCompletionHandler.canPlay(viewer, opening)) {
            BeLoongCore.LOGGER.warn("[BeLoong] cg '{}': viewer {} already has a cutscene in progress",
                    this.name(), viewer.getGameProfile().getName());
            return 0;
        }
        NpcEntity actor = target instanceof NpcEntity npc ? npc : null;
        if (actor != null && CgCompletionHandler.actorIsBusy(actor, viewer)) {
            BeLoongCore.LOGGER.warn("[BeLoong] cg '{}': actor {} is already in another cutscene",
                    this.name(), actor.getUUID());
            return 0;
        }

        CgContext ctx = CgContext.of(viewer, target, viewOrigin);
        if (ctx == null) {
            return this.fail(viewer, opening, "viewer and target occupy the same horizontal position");
        }

        CutsceneData data;
        try {
            data = this.build(ctx);
        } catch (Throwable t) {
            return this.fail(viewer, opening, "building the cutscene threw: " + t);
        }

        int totalTicks = totalCutsceneTicks(data);
        if (data == null || totalTicks <= 0 || hasEmptyCameraTrack(data)) {
            return this.fail(viewer, opening, "empty camera track or nonpositive total duration");
        }

        List<EmoteCue> sequence = this.emoteSequence();
        boolean useSequence = !sequence.isEmpty();
        String animation = useSequence ? "" : this.animationName();
        boolean hidesActor = this.hidesActorBeforeAnimation();
        boolean facesViewer = this.facesViewerOnStart();
        if ((useSequence || !animation.isEmpty() || hidesActor || facesViewer) && actor == null) {
            return this.fail(viewer, opening,
                    "declared an animation, actor hiding, or facing lock for a target that is not an NPC");
        }
        int animationDelay = this.animationDelayTicks();
        if (!useSequence && (animationDelay < 0 || (!animation.isEmpty() && animationDelay >= totalTicks))) {
            return this.fail(viewer, opening,
                    "animation delay " + animationDelay + " is outside the cutscene's " + totalTicks + " ticks");
        }
        int revealDelay = hidesActor ? this.actorRevealDelayTicks() : 0;
        if (hidesActor && (revealDelay <= 0 || revealDelay >= totalTicks)) {
            return this.fail(viewer, opening,
                    "actor reveal delay " + revealDelay + " is outside the cutscene's " + totalTicks + " ticks");
        }
        if (hidesActor && !useSequence && !animation.isEmpty() && revealDelay > animationDelay) {
            return this.fail(viewer, opening,
                    "actor reveal delay " + revealDelay + " exceeds animation delay " + animationDelay);
        }
        boolean freezeFirstFrame = this.freezesFirstFrameBeforeAnimation();
        if (freezeFirstFrame && (useSequence || animation.isEmpty() || !hidesActor || revealDelay >= animationDelay)) {
            return this.fail(viewer, opening,
                    "freezeFirstFrame requires a single non-empty animation, actor hiding, and revealDelay < animationDelay");
        }

        int lastCueDelay = animationDelay;
        if (useSequence) {
            int prevDelay = -1;
            for (EmoteCue cue : sequence) {
                if (cue == null || cue.animationName() == null || cue.animationName().isEmpty()) {
                    return this.fail(viewer, opening, "emote sequence contains a null or empty animation name");
                }
                if (cue.delayTicks() < 0 || cue.delayTicks() >= totalTicks) {
                    return this.fail(viewer, opening,
                            "emote cue '" + cue.animationName() + "' delay " + cue.delayTicks()
                                    + " is outside the cutscene's " + totalTicks + " ticks");
                }
                if (cue.delayTicks() < prevDelay) {
                    return this.fail(viewer, opening, "emote sequence delays must be non-decreasing");
                }
                prevDelay = cue.delayTicks();
            }
            if (hidesActor && revealDelay > sequence.getFirst().delayTicks()) {
                return this.fail(viewer, opening,
                        "actor reveal delay " + revealDelay + " exceeds first emote cue delay "
                                + sequence.getFirst().delayTicks());
            }
            lastCueDelay = prevDelay;
        }

        int emoteClearDelay = this.emoteClearDelayTicks();
        if (emoteClearDelay < 0) {
            return this.fail(viewer, opening,
                    "emote clear delay " + emoteClearDelay + " must not be negative");
        }
        if (emoteClearDelay > 0) {
            if (!useSequence && animation.isEmpty()) {
                return this.fail(viewer, opening,
                        "declared emote clear delay " + emoteClearDelay + " without an animation");
            }
            if (emoteClearDelay <= lastCueDelay || emoteClearDelay >= totalTicks) {
                return this.fail(viewer, opening,
                        "emote clear delay " + emoteClearDelay + " must be strictly between last animation delay "
                                + lastCueDelay + " and total duration " + totalTicks);
            }
        }
        boolean delayAnimation = !useSequence && animationDelay > 0 && !animation.isEmpty();
        long now = viewer.serverLevel().getGameTime();
        long revealAt = hidesActor ? now + revealDelay : 0L;
        long animationTriggerAt = delayAnimation ? now + animationDelay : 0L;
        long emoteClearAt = emoteClearDelay > 0 ? now + emoteClearDelay : 0L;
        float lockedYaw = facesViewer ? ctx.viewerFacingYaw() : Float.NaN;

        List<EmoteCue> immediateCues = new ArrayList<>();
        List<CgCompletionHandler.ScheduledEmote> scheduledCues = new ArrayList<>();
        if (useSequence) {
            for (EmoteCue cue : sequence) {
                if (cue.delayTicks() == 0) {
                    immediateCues.add(cue);
                } else {
                    scheduledCues.add(new CgCompletionHandler.ScheduledEmote(
                            now + cue.delayTicks(), cue.animationName(), cue.playbackMode()));
                }
            }
        }

        BeLoongCore.LOGGER.debug(
                "[BeLoong] cg '{}': prepared totalTicks={}, revealDelay={}, animationDelay={}, emoteClearDelay={}, hideActor={}, freezeFirstFrame={}, sequenceCues={}, lockFacing={}",
                this.name(), totalTicks, revealDelay, delayAnimation ? animationDelay : 0,
                emoteClearDelay, hidesActor, freezeFirstFrame, sequence.size(), facesViewer);

        try {
            // 先暂停自动注视及其上次的请求，再触发表情和相机。
            if (!CgCompletionHandler.begin(viewer, sessionId, this.name(), totalTicks,
                    this.completionAdvancement(), actor, opening,
                    delayAnimation ? animation : null, animationTriggerAt,
                    hidesActor, revealAt, freezeFirstFrame, emoteClearAt,
                    scheduledCues, lockedYaw)) {
                return 0;
            }
            if (actor != null) {
                if (useSequence) {
                    for (EmoteCue cue : immediateCues) {
                        actor.setEmote(cue.animationName(), cue.playbackMode());
                        CgCompletionHandler.holdEmote(viewer, sessionId, actor.emoteRevision());
                    }
                } else if (!animation.isEmpty() && !delayAnimation) {
                    int mode = emoteClearDelay > 0
                            ? NpcEntity.EMOTE_MODE_CG_PLAY_AND_HOLD
                            : NpcEntity.EMOTE_MODE_NORMAL;
                    actor.setEmote(animation, mode);
                    CgCompletionHandler.holdEmote(viewer, sessionId, actor.emoteRevision());
                }
            }
            this.applyViewerInvisibility(viewer, totalTicks);

            // 通知包先到，客户端以 FDLib 的镜头接管确认实际开播。
            com.zonlong.beloong.npcstory.StoryTime.sync(viewer);
            viewer.connection.send(new CgStartedPayload(sessionId, this.name(), data.getCutsceneTime(),
                    opening || !target.isAddedToLevel()));
            FDLibCalls.startCutsceneForPlayer(viewer, data);
        } catch (Throwable t) {
            CgCompletionHandler.cancelFailedSend(viewer, sessionId);
            return this.fail(viewer, opening, "starting the cutscene threw: " + t);
        }

        String loggedAnimation = useSequence
                ? sequence.getFirst().animationName() + "(+" + (sequence.size() - 1) + ")"
                : animation;
        BeLoongCore.LOGGER.info(
                "[BeLoong] cg '{}' playing for {} on {} (animation='{}', anchor={}, anchorToViewer={}, cameraPos={}, keys={}, ticks={}, revealDelay={}, animationDelay={}, emoteClearDelay={})",
                this.name(), viewer.getGameProfile().getName(), target.getType(), loggedAnimation,
                ctx.anchor(), ctx.anchorToViewer(), data.getCameraPositions().getFirst().getPos(),
                data.getCameraPositions().size(), totalTicks, revealDelay,
                delayAnimation ? animationDelay : 0, emoteClearDelay);
        return 1;
    }

    private static boolean hasEmptyCameraTrack(CutsceneData first) {
        IdentityHashMap<CutsceneData, Boolean> seen = new IdentityHashMap<>();
        for (CutsceneData data = first; data != null; data = data.getNextCutscene()) {
            if (seen.put(data, Boolean.TRUE) != null) {
                return true;
            }
            if (data.getCameraPositions().isEmpty()) {
                return true;
            }
        }
        return false;
    }

    private int fail(ServerPlayer viewer, boolean opening, String reason) {
        BeLoongCore.LOGGER.warn("[BeLoong] cg '{}' for {} aborted: {}",
                this.name(), viewer.getGameProfile().getName(), reason);
        ResourceLocation advancement = this.completionAdvancement();
        if (!opening && advancement != null) {
            CgCompletionHandler.grantNow(viewer, advancement, this.name(), reason);
        }
        return 0;
    }

    private void applyViewerInvisibility(ServerPlayer viewer, int totalTicks) {
        int ticks = this.viewerInvisibilityTicks(totalTicks);
        if (ticks <= 0) {
            return;
        }
        boolean applied = viewer.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, ticks,
                this.viewerInvisibilityAmplifier(), false, false, false));
        if (!applied) {
            BeLoongCore.LOGGER.warn("[BeLoong] cg '{}': the viewer invisibility effect was rejected for {}",
                    this.name(), viewer.getGameProfile().getName());
        }
    }
}
