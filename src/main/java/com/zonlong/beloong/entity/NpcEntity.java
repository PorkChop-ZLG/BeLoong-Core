package com.zonlong.beloong.entity;

import com.zonlong.beloong.entity.ai.NpcRouteGoal;
import com.zonlong.beloong.route.NpcRoute;
import com.zonlong.beloong.route.NpcRouteLoader;
import com.zonlong.beloong.BeLoongCore;
import com.zonlong.beloong.client.animation.NpcAttackAnimationController;
import com.zonlong.beloong.client.animation.NpcMainAnimationController;
import com.zonlong.beloong.client.model.EmoteAnimationLookup;
import com.zonlong.beloong.entity.ai.NpcAttackGoal;
import com.zonlong.beloong.entity.ai.NpcFlyingPathNavigation;
import com.zonlong.beloong.entity.ai.NpcGroundPathNavigation;
import com.zonlong.beloong.entity.ai.NpcLookControl;
import com.zonlong.beloong.entity.ai.NpcPlayerLookGoal;
import com.zonlong.beloong.npcstory.NpcPrologueHandler;
import com.zonlong.beloong.npcstory.NpcStory;
import com.zonlong.beloong.npcstory.NpcStoryLoader;
import com.zonlong.beloong.dialogue.NpcDialogueStage;
import com.zonlong.beloong.emote.NpcEmoteDurationPayload;
import com.zonlong.beloong.emote.NpcEmoteExpiryHandler;
import net.neoforged.neoforge.network.PacketDistributor;
import net.minecraft.core.SectionPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.FlyingMoveControl;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.Animation;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.EnumMap;
import java.util.Set;
import java.util.UUID;

/**
 * 本模组**通用 NPC 基类**。
 * <p>
 * 定位：整合包里的"站桩 NPC"。默认**不自主行动** —— 不游走、不索敌；走路与攻击只作为**能力**，
 * 由外部（命令、对话、脚本）经 {@link #moveTo(Vec3)} / {@link #attack} 驱动。
 * 「玩家靠近时面朝玩家」**不是**我们写的，而是原版 goal 链的默认结果（见下面"身朝"一节）。
 *
 * <h2>尽量用原版机制（2026-09-25 用户裁定）</h2>
 * 移动刻度、动画档位、持久性全部交回原版；只有三项原版确实没有的才自研
 * （绝对无敌 / 命令式 API / GeckoLib 离散动画）。设计文档：
 * {@code docs/plans/2026-09-25-npc-vanilla-ai-design.md}。
 *
 * <h2>定义性语义（子类要例外就自己覆写方法，这里不提供开关）</h2>
 * <ul>
 *   <li><b>无敌</b>：{@link #isInvulnerableTo} 只放行 {@code BYPASSES_INVULNERABILITY}
 *       （{@code /kill} 与虚空）—— 刻意留的管理后路；</li>
 *   <li><b>不可推动</b>：{@link #isPushable()} 恒 false；</li>
 *   <li><b>永不消失</b>：{@link #requiresCustomPersistence()} 恒 true；</li>
 *   <li><b>不可牵引</b>：{@link #canBeLeashed()} 恒 false；</li>
 *   <li><b>不被传送门送走</b>：{@link #canUsePortal(boolean)} 恒 false（创造/指令不受影响）；</li>
 *   <li><b>不被投射物命中</b>：{@link #canBeHitByProjectile()} 恒 false（钓竿因此失效）；</li>
 *   <li><b>按玩家可见</b>：{@link #broadcastToPlayer} 一律走 {@link #visibleTo}
 *       （见下面「多人兼容」一节）。**没有剧情的 NPC 恒为可见** ⇒ 现有子类行为一字不变。</li>
 * </ul>
 * 这些写成**覆写方法**而不是构造函数里 set：{@code /summon} 与刷怪蛋的流程是
 * "先 {@code create()}（构造函数在此运行）再 {@code load(标签)}"，而 {@code load()} 会把
 * {@code Invulnerable}（{@code Entity.java:1759}）、{@code PersistenceRequired}
 * （{@code Mob.java:437}）从标签读回，**标签里没有对应键时就覆盖成 false**。
 * 构造函数里的 {@code setXxx} 仍然保留，只为让字段本身与保存出的 NBT 一致。
 * <p>
 * 「永不消失」用的是**原版官方钩子** {@code Mob#requiresCustomPersistence()}（{@code Mob.java:736}）
 * —— {@code Mob#checkDespawn} 的闸门是 `!isPersistenceRequired() && !requiresCustomPersistence()`
 * （{@code Mob.java:749}），而前者正是为子类"我该不该按刷怪规则消失"设计的，
 * 原版先例：{@code AbstractFish:45}、{@code Axolotl:423}、{@code Raider:248}、{@code EnderMan:434}。
 *
 * <h2>为什么基类不覆写 {@code isNoAi()}</h2>
 * 首版地黄龙是"无 AI 雕像"，靠覆写 {@code isNoAi()} 恒 true 实现。那个覆写不只关掉了 goal：
 * {@code LivingEntity#travel()} 的**整个方法体**被 {@code isControlledByLocalInstance()} 包住
 * （{@code LivingEntity.java:2219-2220}），而它 = {@code isEffectiveAi()} = {@code !isNoAi()}
 * （{@code Entity.java:3215-3217}、{@code Mob.java:1420}）⇒ **连重力与位移积分一起没了**，
 * 实体其实是被"钉"在召唤点的。
 * 本基类因此**不碰** {@code isNoAi()}，重力自然生效。
 *
 * <h2>身朝：完全交给原版，**不要**覆写 {@code tickHeadTurn}</h2>
 * 「玩家靠近时面朝玩家」+「先扭头、后转身」都是原版机制**自带**的，前提是**不插手**：
 * <ul>
 *   <li><b>头</b>：{@code LookAtPlayerGoal} → {@code LookControl}，以 {@code getHeadRotSpeed()}
 *       （{@code Mob} 默认 10°/tick）把头转向玩家。站桩时头**不受**"不得偏离身体"的夹取
 *       （{@code LookControl#clampHeadRotationToBody} 只在有寻路时生效），所以头能先转过去。</li>
 *   <li><b>身体</b>：{@code Mob#tickHeadTurn} → {@code BodyRotationControl#clientTick()}。
 *       站桩时：头相对"上次稳定位置"转过 &gt;15° 就把身体夹到**离头不超过
 *       {@code getMaxHeadYRot()}（默认 75°）** ⇒ 身体稳定地滞后头最多 75°，这就是"头先转"；
 *       头停下约 11 tick 后 {@code rotateHeadTowardsFront} 的允许量**递减到 0**，
 *       身体被**逐步收到与头完全对齐** ⇒ "身体随后跟上"、最终整体面向玩家。
 *       （移动时则是 {@code yBodyRot = yRot}，贴行进方向。）</li>
 *   <li><b>同步</b>：{@code yBodyRot} <b>不参与网络同步</b>（只同步 {@code yRot}/{@code yHeadRot}），
 *       客户端的身朝是它自己用同一套 {@code BodyRotationControl} 算的 ⇒ 服务端写 {@code yBodyRot}
 *       对画面没有用，而"覆写 {@code tickHeadTurn}"在双端都会生效。</li>
 * </ul>
 * ⚠️ <b>不要为了"让站桩身体也能转到指定朝向"去覆写 {@code tickHeadTurn}</b>（本类干过，代价很大）：
 * 无论改成"身体以 0.3 插值追 {@code yRot}"还是"追 {@code yHeadRot}"，都会把上面那套
 * 75° 滞后关系一起废掉 —— 头与身体的相对角变得很小或恒为 0，而**头部 Molang
 * （{@code query.head_yaw}）吃的正是这个相对角**，于是症状是"不扭脖子、头身一体转"。
 * <p>
 * 将来若确实需要定制身朝，正统扩展点是覆写 {@code Mob#createBodyControl()} 返回
 * {@code BodyRotationControl} 的子类（原版自己在用：{@code Phantom:63}、{@code Armadillo:392}、
 * {@code Camel:635}、{@code Shulker:146}），而不是 {@code tickHeadTurn}。
 *
 * <h2>多人兼容：公共锚点与私有分身（2026-10-01）</h2>
 * 本模组的 NPC **可以移动**（区别于传统站桩 NPC）⇒ 单人时"剧情让 NPC 走开"没问题，
 * 多人时却会把**共享实体**的位置当成某个玩家的剧情状态 ⇒ 其他玩家的剧情推不动。
 * <p>
 * 根因不是"NPC 会动"，而是"剧情需要的那部分状态是**每人一份**，承载它的实体却只有一份"：
 * 对话按**实体类型**查表、回复可见性按**玩家**判（{@code NpcDialogueStage}），
 * 而位置/路线/表情挂在**实体**上。解决办法是把"需要每人一份的那部分"也变成每人一份的实体。
 * <p>
 * <b>分类规则：按"这个实体承载谁的状态"</b>（不是按"它能不能动"）：
 * <ul>
 *   <li><b>公共锚点</b>（{@link #owner} == null）：承载**零玩家状态**，永不因某个玩家的剧情而移动；
 *       对"**尚未获得剧情起点进度**"的玩家可见；</li>
 *   <li><b>私有分身</b>（{@link #owner} != null）：承载**恰好一个玩家**的全部剧情状态，只对该玩家可见。</li>
 * </ul>
 * <b>不变量</b>：任一玩家眼里，同一类型的 NPC 永远**恰好只有一个** ——
 * 未开始（未获得剧情起点进度）⇒ **什么都看不到**（有剧情声明的公共锚点自 2026-10-14 / 设计 D8 起**永不显示**，
 * 它只是私有分身生成的位置模板）；已开始 ⇒ 看到自己的分身。⚠️ 没有剧情声明的公共 NPC（地黄龙等）恒可见。
 * <p>
 * <b>实现地基是原版钩子，不自造系统</b>：覆写 {@link #broadcastToPlayer}（{@code Entity.java:3021}，默认 true）
 * ⇒ {@code ChunkMap.TrackedEntity.updatePlayer}（{@code ChunkMap.java:1327-1343}）会对该玩家
 * {@code removePairing} 且永不 {@code addPairing} ⇒ 该玩家客户端上**这个实体根本不存在**
 * （无渲染、无碰撞箱、无法右键），且**零自定义网络包、零客户端改动**。
 * （原版同款用法：{@code ServerPlayer.java:957-961} 让旁观者不接收自己。）
 * <p>
 * ⚠️ <b>{@link #visibleTo} 必须是纯函数</b>：它**每个追踪周期、对范围内每个玩家**被调用，
 * 只能依赖"实体 + 该玩家"，不得写实体字段、不得发包（改其行为前先读这一段）。
 * ⚠️ 不要误用 {@code Entity#isInvisibleTo}（{@code Entity.java:2420}）：那只是**渲染层**，
 * 实体仍在客户端，碰撞与交互都还在。
 * <p>
 * 设计文档：{@code docs/plans/2026-10-01-multiplayer-npc-design.md}（D1–D21）。
 *
 * <h2>子类必须提供</h2>
 * 实体类型绑定（见 {@code registry/ModEntities}）、碰撞箱（那里）、渲染器与模型
 * （{@code client/} 侧），以及属性表 —— 用 {@link #createNpcAttributes()} 作起点。
 */
public abstract class NpcEntity extends PathfinderMob implements GeoEntity {

    // ===================== 可覆写的默认值（约定 + 可覆写）=====================

    /** 待机动画名。子类资产里若叫别的名字就覆写本方法。 */
    protected String idleAnimationName() {
        return "idle";
    }

    /** 移动动画名。 */
    protected String walkAnimationName() {
        return "walk";
    }

    /**
     * 奔跑动画名 —— 只在"**有额外移速加成**时移动"才播，见 {@link #registerControllers}。
     * <p>
     * 资产里的 {@code run} 引用了 3 根本模型没有的骨骼（{@code Drip1-3}），
     * GeckoLib 对缺失骨骼是优雅忽略，只是观感略有缺失、不会崩。
     */
    protected String runAnimationName() {
        return "run";
    }

    /** 动画之间的过渡时长（tick）。0 = 硬切。 */
    protected int animationTransitionTicks() {
        return 5;
    }

    /**
     * 飞行动画名。默认 {@code "fly"} —— 原版飞生物也是这个命名习惯。
     * <p>
     * ⚠️ <b>这个名字必须真的存在于子类的动画资产里，否则会静默塌成 T-pose。</b>
     * GeckoLib 对"动画名找不到"是<b>不报错、不打日志</b>的
     * （{@code AnimationProcessor.java:44-64}：查不到返回 {@code null}、不置 {@code error}），
     * 于是该控制器拿到的是**空动画列表** ⇒ 骨骼不再被写 ⇒ 按复位机制回到
     * <b>静止姿态</b>。这不是"少一段动画"，是整体姿势垮掉。
     * <p>
     * 本类**刻意不加运行时回落保护**（用户裁定）：那需要引入客户端侧的
     * {@code GeckoLibCache} 耦合，代价大于收益。所以新增 NPC 时请自己确认资产里有这条动画。
     * <p>
     * 另注：非待机状态时**只播该状态这一条**，不进 idle/walk/run 分支 ——
     * 因为横向飞行会让 {@code walkAnimation} 非零（{@code LivingEntity.java:2373-2376}
     * 的 {@code includeHeight} 只决定是否算 Y 位移，X/Z 照算），
     * GeckoLib 的 {@code isMoving()} 会为真 ⇒ 不改的话腿会在空中走。
     * <p>
     * ⚠️ <b>但客户端只有"状态标志"，没有"飞行导航"</b>（{@link #setState} 在客户端直接
     * {@code return}，换字段是服务端独占的）⇒ GeckoLib 的
     * {@code query.can_fly / can_walk / can_swim / can_climb} 在客户端**恒为地面值**
     * （它们按 {@code getNavigation() instanceof ...} 现算）。
     * 本模组当前不受影响（{@code mo.animation.json} 里 {@code query.} 命中 0 次，用的是
     * 在 GeckoLib 下同样恒为 0 的 {@code ysm.*}）；但**将来若有人想在动画里用
     * {@code query.can_fly}，得先解决这件事**，别指望在客户端也换字段
     * —— 客户端不 tick 导航，换了只会引入状态分裂。
     */
    protected String flyAnimationName() {
        return "fly";
    }

    /** 未指定滑翔姿态的模型始终使用自身飞行动画。 */
    @Nullable
    protected GlideCycle glideCycle() {
        return null;
    }

    protected record GlideCycle(String glide, String flap, int glideTicks, int flapTicks) {}
    private int glideStartTick = -1;

    /**
     * 攻击动画名。默认 {@code "attack"}。
     * <p>
     * ⚠️ 与 {@link #flyAnimationName()} 是同一个坑：<b>资产里没有这条动画就不会播</b> ——
     * 客户端在触发前会预检（{@link #swing}），查不到就什么都不做。
     * 这比"静默塌成初始姿态"好，但仍不会报错；失败会留一条<b>英文 WARN</b>（见 {@code EmoteAnimationLookup}）。
     */
    protected String attackAnimationName() {
        return "attack";
    }

    /** 为使用完整挥击姿势的模型启用快速入场和动态收招。 */
    protected boolean blendsBackAfterAttack() {
        return false;
    }

    /**
     * 状态 → 动画名。{@link NpcState#IDLE} 不参与（它走 idle/walk/run 三选一，见 {@link #registerControllers}）。
     * <p>
     * <b>为什么动画名放在这个方法里、而不是塞进 {@link NpcState} 的枚举常量</b>：
     * 原版 {@code Armadillo.java:410} 那样把数据挂在枚举上很诱人，但
     * <b>同一个逻辑状态在不同模型上叫法不同</b>（Mo 与地黄龙的资产各自命名）⇒
     * 枚举只承载**逻辑状态**，动画名留给每个 NPC 覆写。
     * 子类通常只需覆写上面那几个单项方法，不必覆写本方法。
     */
    protected String stateAnimationName(NpcState state) {
        return switch (state) {
            case FLYING -> this.flyAnimationName();
            case IDLE -> this.idleAnimationName();
            case SIT -> "sit";
        };
    }

    /**
     * 看向 / 面朝玩家的距离（格）。
     * <p>
     * 由 {@link #registerGoals()} 里的 {@code LookAtPlayerGoal} 读取。
     * 曾经是 {@code public}（因为当时有一个在 {@code entity.ai} 包的自研 goal 要读它）；
     * 那个 goal 已删除，现在只有本类自己用，因此收回 {@code protected} —— 对外接口越小越好。
     */
    protected float facePlayerDistance() {
        return 8.0F;
    }

    /**
     * 脚下阴影半径（格）。默认 <b>0.5 = 原版玩家</b>。
     * <p>
     * <b>为什么这个默认值放在实体类里、而不是各个渲染器里</b>：
     * 阴影半径是"这个 NPC 看起来该有多大"的一部分，与
     * {@link #idleAnimationName()}、{@link #facePlayerDistance()} 同类，
     * 属于**通用 NPC 基类该给的默认**。子类要例外就在这里覆写，渲染器不用管。
     * <p>
     * <b>为什么必须有默认值（不能靠原版默认）</b>：
     * {@code EntityRenderer.java:31} 的 {@code shadowRadius} 字段<b>没有初值</b>（默认 0.0F），
     * 而阴影只在半径 &gt; 0 时才绘制（{@code EntityRenderDispatcher.java:168-169}
     * 的 {@code float f = entityrenderer.getShadowRadius(entity); if (f > 0.0F)}）。
     * GeckoLib 全仓不设这个值 ⇒ <b>"GeckoLib 实体没有影子"是默认现象</b>，
     * 曾让地黄龙与末都没有影子（代码审查 P1-7）。
     * <p>
     * <b>取值 0.5 的依据</b>：原版 {@code shadowRadius} 大致跟碰撞箱宽度走，实测：
     * 玩家/僵尸/骷髅（宽 0.6）是 {@code 0.5}（{@code PlayerRenderer.java:49}），
     * 马（宽 1.4）{@code 0.75}，蜘蛛（宽 1.4）{@code 0.8}，不死马 {@code 1.0}。
     * 通用 NPC 的默认碰撞箱就是玩家尺寸，故直接取玩家那一档。
     * <p>
     * 由 {@link com.zonlong.beloong.client.NpcRenderer#getShadowRadius} 读取 ——
     * 那条链路能成立是因为阴影绘制用的是<b>方法</b>
     * （{@code EntityRenderDispatcher.java:168}）而不是字段本身。
     * <p>
     * 注：数值与渲染缩放（如 {@code MoRenderer.MODEL_SCALE}）**无关** ——
     * 阴影由原版按碰撞箱画，不随模型缩放走。
     */
    public float shadowRadius() {
        return 0.5F;
    }

    // ===================== 属性默认值 =====================

    /**
     * 通用 NPC 的默认属性表。子类用它作起点追加或覆盖。
     * <p>
     * <b>{@code ATTACK_DAMAGE} 必须显式 add</b>：{@code createMobAttributes()} 只含
     * MAX_HEALTH / KNOCKBACK_RESISTANCE / MOVEMENT_SPEED / ARMOR / ARMOR_TOUGHNESS，
     * 没有攻击力（原版要 {@code Monster.createMonsterAttributes()} 才加）。
     * <p>
     * <b>移速 0.3 是"原版刻度"的值，含义与原版生物一致</b>（僵尸 0.23、铁傀儡 0.25、村民 0.5）。
     * 它与玩家的关系不是线性的：因为 {@code Mob#setSpeed} 会把速度值**同时**写进
     * {@code zza}（前进输入），生物的实际位移正比于 `(导航档位 × 属性)²`，而玩家正比于
     * `属性 × 输入幅度(1.0)`（{@code Player} 不是 {@code Mob} 的子类，{@code zza} 来自键盘）。
     * 所以：
     * <pre>
     *   位移比 = (档位 × 属性)² / 0.1        // 0.1 = 玩家默认移速属性（Player.java:231）
     *   档位 = 1.0 时，0.3² / 0.1 = 0.9     // ⇒ 约为走路玩家的九成，略慢
     * </pre>
     * 想要与玩家同速就把属性改成 {@code √0.1 ≈ 0.3162}；想更慢就继续减小
     * （比值恒等于 `属性² / 0.1`，只需改这一个数）。原版自己也承认这个平方：
     * {@code PathNavigation#doStuckDetection:312} 估算预期位移时显式平方了速度。
     * <p>
     * <b>"站桩不动"在属性层要两件东西，缺一不可</b>：
     * {@code KNOCKBACK_RESISTANCE}（挡攻击/近战击退）与
     * {@code EXPLOSION_KNOCKBACK_RESISTANCE}（挡爆炸位移）—— 两者各挡一条**互不相通**的
     * 代码路径，详见 {@code EXPLOSION_KNOCKBACK_RESISTANCE} 那行的注释。
     * <p>
     * ⚠️ <b>但"被水流冲走"是设计目的，不要当成漏挡去"修"</b> ——
     * 流体推动是第三条路径，本类**刻意不挡**，理由与机理见
     * {@link #isPushable()} 之后那段注释。
     */
    public static AttributeSupplier.Builder createNpcAttributes() {
        return PathfinderMob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 1000.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0D)
                // 爆炸推动走的是**另一个**属性，KNOCKBACK_RESISTANCE 挡不住它：
                // Explosion.java:294 `d10 = d13 * (1.0 - getAttributeValue(EXPLOSION_KNOCKBACK_RESISTANCE))`
                // —— 该属性默认 0（Attributes.java:52-53，范围 [0,1]），取 1.0 即把爆炸位移乘 0。
                .add(Attributes.EXPLOSION_KNOCKBACK_RESISTANCE, 1.0D)
                .add(Attributes.ATTACK_DAMAGE, 100.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.3D)
                // 飞行速度是**独立属性**：FlyingMoveControl.java:38 在空中读它，
                // 而属性不存在会抛异常（与 ATTACK_DAMAGE 同一个坑）⇒ 必须显式 add。
                // 原版飞行控制用此属性设置输入。水平加速度在 moveRelative 中独立调节。
                .add(Attributes.FLYING_SPEED, 0.6D);
    }

    @Override
    public void moveRelative(float amount, Vec3 relative) {
        if (this.isFlying() && !this.isPassenger() && !this.onGround() && !this.isInWater() && !this.isInLava()) {
            Vec3 before = this.getDeltaMovement();
            super.moveRelative(amount, relative);
            // 将原版已归一化的水平加速度提高至接近创造飞行，升降保持原来的加速度。
            Vec3 acceleration = this.getDeltaMovement().subtract(before);
            this.setDeltaMovement(before.add(acceleration.multiply(
                    FLY_HORIZONTAL_ACCELERATION_FACTOR, 1.0D, FLY_HORIZONTAL_ACCELERATION_FACTOR)));
            return;
        }
        super.moveRelative(amount, relative);
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        return new NpcGroundPathNavigation(this, level);
    }

    @Override
    public void move(MoverType type, Vec3 movement) {
        if (type != MoverType.SELF || this.moveTarget == null || this.level().isClientSide() || this.isPassenger()) {
            super.move(type, movement);
            return;
        }
        Vec3 from = this.position();
        super.move(type, movement);
        Vec3 to = this.position();
        // 挡在墙上或卡在飞行高度时，不能用两端连线绕开原版的转角检查。
        this.moveSample = from.equals(to) || this.horizontalCollision || (this.isFlying() && this.verticalCollision)
                ? null : new MoveSample(from, to, this.tickCount, this.moveRevision);
    }

    /** 一段确实发生过的自主位移。直接传送和其他来源的位移不能代替它。 */
    @Nullable
    public Vec3 previousMovementPosition() {
        MoveSample sample = this.moveSample;
        if (sample == null || sample.revision() != this.moveRevision || this.isPassenger()
                || this.tickCount - sample.tick() > 1 || !sample.to().equals(this.position())) {
            return null;
        }
        return sample.from();
    }

    // ===================== 状态 =====================

    /** 是否处于"被下令攻击"状态。只有它为 true 时 {@link NpcAttackGoal} 才会运行。 */
    private boolean attackCommandActive;

    /**
     * NPC 的**状态**（同步数据）。取值见 {@link NpcState}。
     * <p>
     * ⚠️ <b>它必须是同步数据，不能是普通字段。</b>
     * 状态有两个读者，一个在服务端、一个在<b>客户端</b>：
     * <ul>
     *   <li>服务端：{@link #switchState} 按状态换导航/移动控制与重力；{@link #tickMoveCommand()}
     *       判"是否到位"要用三维还是二维距离；</li>
     *   <li>客户端：{@link #registerControllers} 的动画谓词要据此选动画。</li>
     * </ul>
     * 普通字段只在服务端更新、不会发给客户端 ⇒ <b>客户端永远读到 {@link NpcState#IDLE}</b>
     * ⇒ 状态动画根本不会播，而且不报错（GeckoLib 静默失败那一族）。
     * <p>
     * <b>为什么存 {@code int} 而不用自定义序列化器</b>：模组被禁止调用
     * {@code EntityDataSerializers.registerSerializer}（{@code EntityDataSerializers.java:133-141}
     * 直接抛 {@code UnsupportedOperationException}，要求注册到
     * {@code NeoForgeRegistries.ENTITY_DATA_SERIALIZERS}）；用现成的 {@code INT} + {@code ByIdMap}
     * 可以完全绕开这件事。还原走 {@link NpcState#byId(int)}（越界回落待机）。
     * <p>
     * 范式：原版 {@code Allay} 的 {@code DATA_DANCING}（{@code Allay.java:84} 定义、
     * {@code :166-167} 注册、{@code :417,422} 读写）与 {@code Armadillo} 的状态访问器
     * （{@code Armadillo.java:55,82-85}）。{@code Entity.java:342} 的
     * {@code defineSynchedData(SynchedEntityData.Builder)} 是抽象方法，每个实体子类都要实现。
     */
    private static final EntityDataAccessor<Integer> DATA_STATE =
            SynchedEntityData.defineId(NpcEntity.class, EntityDataSerializers.INT);

    /**
     * <b>表情</b> —— 一个动画名，<b>空串表示"没有表情"</b>。
     * <p>
     * 与 {@link #DATA_STATE} 一样走同步数据（<b>双端可读</b>）：{@link #registerControllers}
     * 的动画谓词在<b>客户端</b>读它。
     * <p>
     * 用原版现成的 {@link EntityDataSerializers#STRING}（{@code ByteBufCodecs.STRING_UTF8}），
     * 先例是原版 {@code MinecartCommandBlock} 的 {@code DATA_ID_COMMAND_NAME} ——
     * 本项目已确认<b>模组不能注册自定义序列化器</b>（理由见 {@link #DATA_STATE} 的注释）。
     * 用空串而不是 {@code Optional}：{@code STRING} 不接受 {@code null}，
     * 而"没有表情"只需要一个哨兵值。
     * <p>
     * ⚠️ <b>刻意不落盘</b>（设计 D5）：表情是纯表现层，重登后直接回到状态动画。
     * 因此它<b>不出现在</b> {@link #addAdditionalSaveData} / {@link #readAdditionalSaveData} 里
     * —— 这一条由探针 {@code tools/YSMParser/probe_emote_java.py} 守着。
     * <p>
     * ⚠️ <b>一次性表情的"寿命"（2026-10-13 起）</b>：这个字段的语义是"**当前**表情"，
     * 而"播完了没有"原先只记在客户端的瞬态字段上 ⇒ 客户端一旦**重建实体实例**
     * （走出追踪半径 / 换维度 / 断线重连 / 别人中途加入），就会拿这个还留着的名字**从头再播一遍**。
     * 现在由客户端在起表时把**动画长度**申报给服务端（{@code NpcEmoteDurationPayload}），
     * 服务端到期把本字段清回 {@code ""}（{@code NpcEmoteExpiryHandler}）⇒ 播完即不再残留。
     * <b>{@code LOOP} 姿态（{@code sit} / {@code dance}）不上报、也不被清</b>，这是刻意的。
     * 到期时刻用 {@link #emoteSetAt()} 算，不是"现在" —— 理由见那个方法。
     */
    private static final EntityDataAccessor<String> DATA_EMOTE =
            SynchedEntityData.defineId(NpcEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Integer> DATA_EMOTE_REVISION =
            SynchedEntityData.defineId(NpcEntity.class, EntityDataSerializers.INT);

    /** 常规表情播放模式：使用默认过渡、申报动画时长并在本地到期后切回基础姿态。 */
    public static final int EMOTE_MODE_NORMAL = 0;
    /** CG 开场首帧定格模式：零过渡直达第 0 帧且播速为 0，不上报时长、不本地到期。 */
    public static final int EMOTE_MODE_FROZEN_FIRST_FRAME = 1;
    /** CG 正式播放并保持末帧模式：零过渡起播，播完后保持最后一帧（循环动画则持续循环）直至服务端显式清除。 */
    public static final int EMOTE_MODE_CG_PLAY_AND_HOLD = 2;
    /** CG 串联平滑过渡模式：保留默认 5 tick 融合过渡，不上报时长、不本地到期，直至下一段动画或服务端清除。 */
    public static final int EMOTE_MODE_CG_BLENDED_HOLD = 3;

    /** 表情播放模式（瞬态同步数据，不落盘；取值见 {@code EMOTE_MODE_*}）。 */
    private static final EntityDataAccessor<Integer> DATA_EMOTE_PLAYBACK_MODE =
            SynchedEntityData.defineId(NpcEntity.class, EntityDataSerializers.INT);

    /**
     * <b>过场前临时隐藏</b> —— 只覆盖"CG 起点到表情动画真正开始"这段窗口（开场淡入与建连余量）。
     * <p>
     * 与 {@link #DATA_EMOTE} 一样走同步数据：必须让<b>客户端</b>在渲染前读到它，普通字段做不到。
     * <b>刻意不落盘</b>：它描述的是"此刻正在演出"，重登后演出已经不存在，残留只会让 NPC 永久隐身。
     * <p>
     * 所有写入都集中在 {@code CgCompletionHandler}：开始演出的那一步置位，{@code release}
     * 无条件清位 —— 因此中途断线、被替换、超时等任何退出路径都不会留下隐藏标记。
     */
    private static final EntityDataAccessor<Boolean> DATA_CG_HIDDEN =
            SynchedEntityData.defineId(NpcEntity.class, EntityDataSerializers.BOOLEAN);

    /**
     * <b>过场朝向硬锁</b>（度；{@link Float#NaN} 表示未锁定，纯瞬态不落盘）。
     * <p>
     * 在需要以 NPC 正脸为轴心拍贴脸特写的 CG 中，第 0 tick 纯黑遮罩内写入目标偏航角，
     * 双端同步把 {@code yRot / yHeadRot / yBodyRot} 锁死并归零 {@code xRot}，既消除原版
     * {@code BodyRotationControl} 的 20 tick 慢速跟转延迟，又彻底杜绝旁人靠近干扰朝向。
     */
    private static final EntityDataAccessor<Float> DATA_CG_LOCKED_YAW =
            SynchedEntityData.defineId(NpcEntity.class, EntityDataSerializers.FLOAT);

    /**
     * 移动指令的目标点；{@code null} = 没有移动指令。<b>地面与飞行共用同一套。</b>
     * <p>
     * <b>为什么要把目标点存下来而不是只调一次 {@code getNavigation().moveTo(...)}</b>：
     * 原版寻路是**有距离上限**的，一次 {@code moveTo} 走不到远处。见
     * {@link #tickMoveCommand()} 的说明。飞行<b>同样</b>吃这个上限。
     */
    @Nullable
    private Vec3 moveTarget;

    /** 距下次重新寻路的 tick 数（节流用）。 */
    private int moveRepathCooldown;

    /**
     * 路线名（可为空 = 没有路线）。与 {@link #state} 一样**只在服务端有意义**：
     * 客户端不需要知道它在走什么路线（移动本身由原版同步）。
     */
    @Nullable
    private ResourceLocation routeName;

    /** 当前路点下标；等于路点数即"已抵达终点"（不另设"已完成"标记）。 */
    private int routeIndex;
    // 指派归属与终点回执随实体保存。routeRevision 只用于唤醒当前寻路任务。
    @Nullable private UUID routeVisit;
    @Nullable private UUID routeShape;
    @Nullable private NpcRoute resolvedRoute;
    private boolean reachedRouteEnd;

    /**
     * 私有分身的归属玩家；{@code null} = **公共锚点**（见类注释「多人兼容」一节）。
     * <p>
     * 刻意不做成"每个玩家一份的字段"：一个实体只属于一个玩家 —— 这正是"每人一份"的落点。
     */
    @Nullable
    private UUID owner;

    /** 出生时刻（游戏时间）；0 = 无租约。 */
    private long bornAt;

    /** 绝对到期时刻；0 = 无租约，{@code Long.MAX_VALUE} = 永久。 */
    private long expireAt;

    /** 迄今离目标最近的水平距离平方；用于"卡住就放弃"的有界失败判断。 */
    private double moveBestDistSqr = Double.MAX_VALUE;

    /** 连续多少次重新寻路都没有更靠近目标。 */
    private int moveNoProgressCount;

    public enum MoveResult { ACTIVE, ARRIVED, CANCELLED, FAILED }

    private long moveRevision;
    private MoveResult moveResult = MoveResult.CANCELLED;
    private boolean routeMove;
    private boolean routeStalled;
    private long routeRevision;

    private record MoveSample(Vec3 from, Vec3 to, int tick, long revision) {}

    @Nullable
    private MoveSample moveSample;

    /** 通关后按 {@code keep_after_finish=true} 保留的分身（持久化；离线到期分支据此不删）。 */
    private boolean keptAfterFinish;

    /**
     * 进入飞行**之前**那个原版 {@code PathNavigation} 实例。
     * <b>非 {@code null} 即表示"当前处于飞行模式"</b>（{@link #switchState} 用它判断要不要先退出飞行）。
     * <p>
     * ⚠️ <b>必须存原实例、不能"新建一个同款的"。</b>
     * 原版 {@code FloatGoal} 的<b>构造器</b>里就有
     * {@code mob.getNavigation().setCanFloat(true)}（{@code FloatGoal.java:13}），
     * 而它由 {@code Mob} 构造期调用的 {@code registerGoals()}（{@code Mob.java:152}）执行
     * ⇒ 这个副作用<b>只发生一次，打在最初那个实例上</b>。
     * 若关飞行时换成新建的实例，{@code canFloat} 会退回 {@code NodeEvaluator} 的默认
     * {@code false} 且**永远不会自己恢复**，入水行为随之改变：
     * {@code Mob#jumpInLiquidInternal} 会从 {@code +0.04 × SWIM_SPEED} 变成 {@code +0.3}
     * （约 7.5 倍，表现为在水里弹跳），地面寻路对水的 {@code PathType} 与
     * {@code GroundPathNavigation#getSurfaceY} 也跟着变。
     * <p>
     * 存原实例还顺带保住了任何别的既有状态。原版同一手法：
     * {@code Drowned.java:58-59} 持有 {@code waterNavigation} / {@code groundNavigation} 两个字段。
     * <p>
     * <b>⚠️ 但移动控制 {@code MoveControl} 刻意**不**这样暂存</b>（2026-09-27 修实机 bug 时改的）：
     * 它身上没有任何值得保留的状态，而"暂存再换回"可能让它带着一个**过期的 {@code MOVE_TO}**
     * 复活 ⇒ 详见 {@link #disableFlight()}。
     */
    @Nullable
    private PathNavigation groundNavigation;

    /** 地面到位判定半径（格），相对导航实际引导的方块停靠点计量（{@link #navigationAnchor(Vec3)}）。 */
    private static final double MOVE_ARRIVE_DISTANCE = 1.0D;

    /** 路线的路点用方块坐标，允许脚底和目标高度相差两格。 */
    public static final double ROUTE_WAYPOINT_Y_TOLERANCE = 2.0D;

    /**
     * 重新寻路的节流间隔（tick）。
     * <p>
     * 20 = 每秒最多失败重试一次。确实取得进展的短路径走完可立即续下一段。
     */
    private static final int MOVE_REPATH_INTERVAL = 20;

    /** 路线受阻进入低频重试态后的重寻路间隔（tick；2 秒一次，避免无谓搜索）。 */
    private static final int ROUTE_STALL_REPATH_INTERVAL = 40;

    /** 单点指令连续无进展放弃阈值，以及路线进入低频重试与记录一次 WARN 的阈值。 */
    private static final int MOVE_MAX_NO_PROGRESS = 5;

    /**
     * 地面超远分段趋近的触发阈值（格）：对齐原版 {@code PathNavigationRegion} 的半宽
     * （{@code FOLLOW_RANGE(16) + regionOffset(8) = 24}）。
     */
    private static final double RELAY_TRIGGER_DISTANCE = 24.0D;

    /** 超远中继步长候选（格，严格小于 {@code FOLLOW_RANGE=16}；靠区块边界时逐档回退）。 */
    private static final double[] RELAY_STEPS = {14.0D, 10.0D, 6.0D};

    /**
     * 飞行时的到位判定半径（格）。比地面那个 1.0 略宽 ——
     * 空中没有"贴地"这个约束，窄了会让 NPC 在目标点附近来回蹭。
     */
    private static final double FLY_ARRIVE_DISTANCE = 1.5D;
    private static final ResourceLocation ROUTE_FLIGHT_SPEED =
            ResourceLocation.fromNamespaceAndPath("beloong", "npc_route_flight");
    private static final double FLY_HORIZONTAL_ACCELERATION_FACTOR = 4.2D;

    /**
     * 飞行移动控制的转向速率（度/tick）。
     * <p>
     * 20 是原版飞生物的值：{@code Bee.java:139}、{@code Allay.java:122} 都传 20。
     */
    private static final int FLY_MAX_TURN = 20;

    protected NpcEntity(EntityType<? extends PathfinderMob> entityType, Level level) {
        super(entityType, level);
        this.lookControl = new NpcLookControl(this);
        // 与下面两个覆写并存：让字段本身与保存出的 NBT 一致；语义由覆写保证。
        setInvulnerable(true);
        setPersistenceRequired();
    }

    /**
     * 同步数据表。本类只加一项 {@link #DATA_STATE}，默认 {@link NpcState#IDLE}
     * —— <b>"状态默认是待机站桩"这条需求在数据层就体现为这个默认值</b>。
     */
    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_STATE, NpcState.IDLE.id());

        // 表情的默认值是空串 = 没有表情。它不落盘，但**必须**在这里定义：
        // 同步数据表是客户端读表情的唯一来源（见 DATA_EMOTE 的注释）。
        builder.define(DATA_EMOTE, "");
        builder.define(DATA_EMOTE_REVISION, 0);
        builder.define(DATA_EMOTE_PLAYBACK_MODE, EMOTE_MODE_NORMAL);
        builder.define(DATA_CG_HIDDEN, false);
        builder.define(DATA_CG_LOCKED_YAW, Float.NaN);
    }

    // ===================== 定义性语义 =====================

    /**
     * 无敌 —— 这是 {@code LivingEntity#hurt} 的**第一道闸门**
     * （{@code LivingEntity.java:1084}），覆写它即可挡住一切普通伤害，
     * 且不依赖会被 NBT 覆盖的 {@code invulnerable} 字段。
     * <p>
     * 放行的只有 {@code bypasses_invulnerability} 标签里的两项
     * （{@code minecraft:out_of_world} 与 {@code minecraft:generic_kill}）
     * ⇒ {@code /kill} 与虚空仍能移除它。
     * <p>
     * <b>为什么不能改用原版的 {@code setInvulnerable(true)}</b>：原版
     * {@code Entity#isInvulnerableTo}（{@code Entity.java:2681-2686}）在无敌判断里**显式放行创造模式玩家**
     * （{@code && !source.isCreativePlayer()}），即"创造玩家能打无敌实体"是**有意设计**；
     * 而本 NPC 要的是连创造也打不动。
     */
    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        return !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || super.isInvulnerableTo(source);
    }

    /** 站桩 NPC 不该被玩家推着走。原版先例：{@code Warden:555}、{@code Bat:85}、{@code Parrot:392}。 */
    @Override
    public boolean isPushable() {
        return false;
    }

    // ===================== 刻意【不】阻挡的位移来源 =====================

    /*
     * 流体流：**被水流冲走是设计目的**（用户裁定 2026-09-27），故此处刻意不覆写
     * isPushedByFluid，本类也不对它做任何处理。
     *
     * 留这段注释是因为：代码审查总报告 P1-3 曾把"流体能推动 NPC"列为待修缺陷，
     * 而这个位置正是将来有人想去"修"它时会找的地方。不要再加这个覆写。
     *
     * 机理备查（若哪天需求变了，改法就在这里）：流体推动走的是独立路径 ——
     * Entity#updateFluidHeightAndDoFluidPushing() 直接把流速矢量 add 进 deltaMovement
     * （Entity.java:3391 的 setDeltaMovement(...add(interim.flowVector))），
     * 与 isPushable() / KNOCKBACK_RESISTANCE 都无关。真正做判断的是
     * Entity.java:3358 的 isPushedByFluid(fluidType)（带 FluidType 的重载；
     * 无参版在 NeoForge 已 @Deprecated 且本版本里无人引用），
     * IEntityExtension 的默认实现是 self().isPushedByFluid() && type.canPushEntity(self())。
     */

    /**
     * 永不消失 —— 用原版**官方钩子**而不是覆写 {@code isPersistenceRequired()}。
     * <p>
     * {@code Mob#checkDespawn}（{@code Mob.java:746-749}）的闸门是
     * {@code !isPersistenceRequired() && !requiresCustomPersistence()}，
     * 而这个方法正是原版留给子类表达"我的存续不该由刷怪规则决定"的
     * （先例：{@code AbstractFish:45}、{@code Axolotl:423}、{@code Raider:248}、{@code EnderMan:434}）。
     * <p>
     * 构造函数里仍然 {@code setPersistenceRequired()}：那是**字段**，让保存出的 NBT 与语义一致。
     */
    @Override
    public boolean requiresCustomPersistence() {
        return true;
    }

    /**
     * <b>不可牵引</b> —— 玩家手持栓绳右键无效，且绳子不会被消耗。
     * <p>
     * 依据：原版"用绳子点生物"的唯一入口是 {@code Entity#interact}（{@code Entity.java:2014-2037}），
     * 它的条件只有 {@code canHaveALeashAttachedToIt()}（{@code :2026}），而后者
     * = {@code canBeLeashed() && !isLeashed()}（{@code Leashable.java:33-35}）；
     * {@code Mob} 的默认实现是 {@code !(this instanceof Enemy)}（{@code Mob.java:1404-1407}）
     * —— 我们不是 {@code Enemy} ⇒ **必须显式覆写才能拒绝**。
     * <p>
     * ⚠️ 被牵的后果远不止"被挪走"：{@code Mob#leashTooFarBehaviour()} 会调
     * {@code goalSelector.disableControlFlag(Goal.Flag.MOVE)}（{@code Mob.java:1398-1402}），
     * 直接掐死路线系统赖以移动的 flag；而且牵引状态会**存进实体存档**。
     * ⚠️ 本类刻意**不做**"每 tick 自愈"（发现被牵就 dropLeash）—— 存量由使用者手动处理（用户裁定）。
     */
    @Override
    public boolean canBeLeashed() {
        return false;
    }

    /**
     * <b>不被传送门送走</b> —— 站在下界/末地传送门方块里也不会被传送。
     * <p>
     * 依据：{@code Entity#handlePortal()}（{@code Entity.java:2270-2290}）在 {@code :2274} 用
     * {@code canUsePortal(false)} 决定要不要走传送流程；默认实现在 {@code :2781-2783} 是
     * {@code (allowPassengers || !isPassenger()) && isAlive()} ⇒ 我们满足 ⇒ 必须显式覆写。
     * <p>
     * ⚠️ <b>刻意不动 {@code canChangeDimensions}</b>：它在同一段里位于 {@code :2281}，
     * 在**目标解析之后**才被问 ⇒ 覆写它会把创造模式、{@code /execute in … run tp} 之类
     * **指令与模组的强制传送一并挡掉**，而用户明确要求"指令仍可移动 NPC"。
     */
    @Override
    public boolean canUsePortal(boolean allowPassengers) {
        return false;
    }

    /**
     * <b>不被投射物命中</b> —— 箭、雪球、鸡蛋、风弹、**钓鱼竿的浮标**、**末影珍珠等投掷物**
     * （{@code ThrowableProjectile} 同样只查 {@code canHitEntity}）都穿它而过。
     * <p>
     * 依据：{@code Projectile#canHitEntity} 的**第一句**就是
     * {@code if (!target.canBeHitByProjectile()) return false;}（{@code Projectile.java:257-258}）；
     * 而钓竿钩中实体那一步**没有任何排除条件**（{@code FishingHook#onHitEntity:270-275} 直接
     * {@code setHookedEntity(result.getEntity())}）⇒ 挡在这一层最准。
     * <p>
     * ⚠️ <b>不要改用 {@code isPickable()}</b>：它同时是**客户端准星选取**的依据
     * （{@code Entity.java:1663-1667}，{@code canBeHitByProjectile} 的默认实现也用到它）
     * ⇒ 改成 false 之后玩家**根本点不到这个 NPC**，右键对话会直接失效。
     * 本覆写只影响"投射物能否命中"，准星与右键交互完全不受影响。
     */
    @Override
    public boolean canBeHitByProjectile() {
        return false;
    }

    // ===================== 基础 AI（全部是原版 goal）=====================

    /**
     * 基础 AI —— **全部由原版 goal 组成，没有一个是自研的**（攻击 goal 除外，见下）。
     * <p>
     * 优先级与 {@code Goal.Flag} 的关系是最容易踩的地方
     * （{@code GoalSelector} 用 {@code lockedFlags} 仲裁：低优先级 goal 只要与正在运行的
     * 高优先级 goal 有 Flag 交集，就**无法启动**）：
     * <ul>
     *   <li>{@code NpcAttackGoal}（{@code MeleeAttackGoal} 子类）占 <b>MOVE + LOOK</b>，
     *       而 {@code LookAtPlayerGoal} 占 <b>LOOK</b>。若攻击 goal 优先级更低，
     *       "玩家在跟随距离内"时它会被 look goal **永久挡死** ⇒ 永远打不到人（且不报错）。
     *       所以攻击 goal 排在 <b>3</b>，比 look goal 的 5 更靠前。</li>
     *   <li><b>刻意没有 {@code RandomLookAroundGoal}</b>（原版被动生物的标准项，本类加过又移除）：
     *       它表面上"只动头、不产生位移"，但站桩时原版 {@code BodyRotationControl} 会**把身体拖向头**
     *       （见类注释"身朝"一节）⇒ 净效果是 NPC **自主间歇性转身**，与
     *       "默认面朝一个方向、不自主转动"直接冲突。实机验证后由用户裁定移除。
     *       <b>将来若要"站着四处张望"，先想清楚要不要连身体一起转</b> —— 只转头而不动身体
     *       做不到，除非覆写 {@code createBodyControl()}（与"尽量用原版"相悖）。</li>
     * </ul>
     * <b>这里刻意没有"把身体转向玩家"的 goal</b>：站桩时身体由原版
     * {@code BodyRotationControl} 追着头走（见类注释"身朝"一节），
     * {@code LookAtPlayerGoal} 把头转向玩家后身体会滞后跟上 —— 于是"先扭头、后转身"与
     * 头部 Molang 的输入都是白拿的。
     */
    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(3, new NpcAttackGoal(this, 1.0D, true));
        // 路线 goal 排在攻击 goal（3）**之后**：它只占 MOVE、不占 LOOK ⇒
        // 攻击中会被 lockedFlags 挡死（= "攻击期间暂停路线"，用户裁定 D7），
        // 而与 LookAtPlayerGoal（占 LOOK）无交集 ⇒ 从不挡"边走边看玩家"。
        this.goalSelector.addGoal(4, new NpcRouteGoal(this));
        // probability 给 1.0：默认的 0.02 会让它平均 2.5 秒才看你一眼。
        // lookTime 40~80 tick 一轮、到期立刻重启 ⇒ 实际是持续跟随。
        this.goalSelector.addGoal(5, new NpcPlayerLookGoal(this, facePlayerDistance()));
    }

    /**
     * 每 tick 的服务端 AI 兜底（{@code Mob#serverAiStep} 内部调用，需要 AI 生效）。
     * <p>
     * <b>调用时机很关键</b>：{@code Mob.java:792 goalSelector.tick()} →
     * {@code :797 navigation.tick()} → <b>{@code :800} 本方法</b>。
     * 也就是说本方法在 <b>goal 仲裁之后</b>运行 —— 下面续行路指令正是靠这一点
     * 才不会被任何 goal 的拆解抹掉。
     *
     * <h4>① 攻击指令的失效兜底</h4>
     * 目标死亡、或目标变成创造 / 旁观玩家时，{@code MeleeAttackGoal.canUse()} 会返回 false；
     * 但若该 goal **从未启动过**，它的 {@code stop()} 就不会被调用 ⇒
     * {@code attackCommandActive} 与 {@code getTarget()} 会一直挂着
     * （实体永久保留一个已死的目标，{@link NpcAttackGoal} 还会每 20 tick 白轮询一次）。
     *
     * <h4>② 移动指令的持续续路（地面与飞行共用）</h4>
     * 见 {@link #tickMoveCommand()}。
     */
    @Override
    protected void customServerAiStep() {
        if (this.attackCommandActive) {
            LivingEntity target = this.getTarget();
            // 与 MeleeAttackGoal.canUse() 的排除条件保持一致
            if (target == null || !target.isAlive() || !EntitySelector.NO_CREATIVE_OR_SPECTATOR.test(target)) {
                this.stopAttacking();
            }
        }

        this.tickMoveCommand();
    }

    // ===================== 外部驱动 API（只在服务端生效）=====================

    /**
     * 移动到目标点 —— <b>唯一的移动入口</b>（旧的 {@code walkTo} 与 {@code flyTo} 已合并）。
     * <p>
     * <b>"怎么走"由当前状态决定</b>，调用方不需要知道也不该判断：
     * {@link NpcState#FLYING} ⇒ 空中飞；其它移动模式 ⇒ 地面走。这不需要特判 ——
     * 两者共用同一套"登记目标 + 续路"的机制，导航本身就是按状态换过的。
     * <p>
     * <b>本方法只登记目标点，不直接下发路径</b> —— 真正的 {@code getNavigation().moveTo(...)}
     * 在 {@link #tickMoveCommand()} 里做，原因是原版寻路有距离上限（见该方法）。
     * <p>
     * 档位固定给原版惯例的 {@code 1.0}（= 该生物的基础速度，即
     * {@link #createNpcAttributes()} 里那个 0.3，约为走路玩家的九成）。
     * 原版 goal 也是这么用的：各自挑一个档位交给寻路
     * （{@code MeleeAttackGoal} 给 1.0、{@code FollowParentGoal}/{@code TemptGoal} 给 1.25、
     * {@code PanicGoal} 给 2.0），而位移对档位是**平方**关系 —— 这就是原版的速度语义。
     * <p>
     * 2026-09-29：这里原本还有一条"处于姿态时先隐式退出到 IDLE"的约束（姿态会被移动指令挤出）。
     * 姿态已迁入表情系统、不再是状态（见 {@link NpcState} 的类注释），而<b>表情不影响移动</b>
     * ⇒ 本方法现在只登记目标，<b>不做任何状态切换</b>。
     * <p>
     * ⚠️ 它会**直接覆盖当前移动目标**，不排队、不报错。要取消就用 {@link #stopMoving()}。
     */
    public void moveTo(Vec3 pos) {
        this.startMove(pos, false);
    }

    /** 路线与单点指令共用移动层，返回能归属到本次下发的结果标识。 */
    public long moveAlongRoute(Vec3 pos) {
        return this.startMove(pos, true);
    }

    /**
     * 停止移动（{@code move} 的反面）—— <b>只停寻路，不碰状态、不碰攻击</b>。
     * <p>
     * 于是"地面停下就是站桩待机、空中停下就是原地悬停"是**自然结果**：
     * 状态没变、只是没有移动目标了（飞行态的悬停本来就等于"飞行中 + 没有移动目标"，
     * 见 {@link #switchState}）。这里**不需要任何特判** —— 这也是它和 {@code reset} 的区别：
     * {@code reset} 会把状态也打回待机。
     */
    public void stopMoving() {
        if (this.level().isClientSide()) {
            return;
        }
        this.clearMotionCommands();
    }

    /**
     * 命令它去攻击某个目标。传 {@code null} 取消攻击（等价于 {@link #stopAttacking()}）。
     * <p>
     * ⚠️ <b>它会先取消当前移动指令</b>（"追着打"与"去某点"是两件事）。
     * <p>
     * 2026-09-29：原本这里还有"处于姿态时先隐式退出到 IDLE"这一条，已随姿态机制删除
     * （姿态迁入表情系统，且<b>表情不影响移动与攻击</b>）。
     */
    public void attack(@Nullable LivingEntity target) {
        if (this.level().isClientSide()) {
            return;
        }
        // 2026-09-29（用户裁定）：**任何 attack 指令都清表情**。
        // 理由：表情会整层盖住状态动画，不清的话玩家分不清"指令到底生效没有"。
        // ⚠️ 这一句**必须在下面的幂等判断之前** —— 于是"已是 idle 再下发 state idle"
        // 同样会清表情（这正是用户要的语义）。
        // 代价（已确认接受）：表情不再能跨状态存在，"坐着飞"这类组合不再可能。
        this.clearEmote();
        this.clearMotionCommands();
        this.attackCommandActive = target != null;
        this.setTarget(target);
    }

    /**
     * 停止攻击（{@code attack} 的反面）—— <b>只清攻击，不碰状态、不碰移动</b>。
     * <p>
     * 用户口径：地面攻击后停下就回到站桩待机、空中攻击后停下就回到悬停 ——
     * 同样是"状态没变、只是动作没了"的自然结果。
     * <p>
     * ⚠️ 它**不停寻路**：攻击轴与移动轴是**正交**的。
     * 旧的 {@code clearAttackCommand()} 里那句 {@code getNavigation().stop()} 已按新契约删除。
     */
    public void stopAttacking() {
        if (this.level().isClientSide()) {
            return;
        }
        this.attackCommandActive = false;
        this.setTarget(null);
    }

    // ===================== 攻击表现：挂在**原版挥砍事件**上的两个钩子 =====================

    /**
     * 每次挥砍都会被调用 —— 本模组的「攻击动画」与「攻击清表情」都挂在这**一个原版事件**上。
     *
     * <h4>为什么是它（而不是自己造一个信号）</h4>
     * <ol>
     *   <li><b>它是原版唯一的挥砍事件</b>：{@code MeleeAttackGoal.java:150-155} 的
     *       {@code checkAndPerformAttack} 里，{@code this.mob.swing(MAIN_HAND)}（{@code :153}）
     *       紧跟着 {@code this.mob.doHurtTarget(target)}（{@code :154}）
     *       ⇒ <b>与伤害结算同帧</b>（用户裁定的"挥砍同帧"）。</li>
     *   <li><b>它自带边沿判定</b>：{@code LivingEntity.java:1864} 的
     *       {@code if (!this.swinging || this.swingTime >= this.getCurrentSwingDuration() / 2 || this.swingTime < 0)}
     *       ⇒ <b>每次调用就是"一次新挥砍"</b>，我们不需要自己跟踪上升沿。</li>
     *   <li><b>它两侧都会走到</b>：服务端由 goal 调用（{@code :153}）；客户端由
     *       {@code ClientPacketListener#handleAnimate} 调用，而那个包由
     *       {@code LivingEntity.java:1868-1875} 在服务端广播
     *       ⇒ <b>零新增同步字段、零新增网络包</b>。</li>
     * </ol>
     * 于是"服务端清表情、客户端触发攻击动画"挂在**同一次事件**上，两侧天然一致。
     */
    @Override
    public void swing(InteractionHand hand) {
        super.swing(hand);
        if (this.level().isClientSide()) {
            // 客户端按服务端的挥手事件点播。缺少攻击资源时保留基础姿态。
            if (EmoteAnimationLookup.find(this, this.attackAnimationName()) != null) {
                this.cache.getManagerForId(this.getId()).tryTriggerAnimation(ATTACK_TRIGGER);
            }
            return;
        }
        // 服务端：**攻击行为清掉当前表情**（用户裁定）—— 与 `attack` 指令的口径一致。
        // 这里的 clearEmote() 自带 isClientSide 守门，故上面客户端分支直接 return 更清楚。
        this.clearEmote();
    }

    // ========== 表情（一层动画覆盖：盖住状态动画；`state`/`move`/`attack`/`reset` 都会清掉它）==========

    /**
     * 当前表情动画名，<b>空串表示没有表情</b>。双端可读。
     * <p>
     * 有值时，主控制器优先选择有效的表情；表情结束后在同一控制器内切换回基础动作。
     * <p>
     * ⚠️ 表情<b>只覆盖动画</b>，不干预移动与攻击（设计 D2）：所以"边走边播 sit"会呈现
     * "坐着滑行"，这是明确接受的代价。
     */
    public String emote() {
        return this.entityData.get(DATA_EMOTE);
    }

    /** 当前表情指令的序号。每次同名重播也会产生一个新序号。 */
    public int emoteRevision() {
        return this.entityData.get(DATA_EMOTE_REVISION);
    }

    /**
     * 服务端：**最后一次**把表情设成当前值的时刻（{@code gameTime}，单位 tick）。
     * <p>
     * <b>它存在的唯一理由是"让重复申报幂等"。</b>一次性表情的长度由客户端申报
     * （见 {@code NpcEmoteDurationPayload}），而客户端在**每次重新追踪**时都会再申报一次
     * （新追踪的实体实例会重新识别当前播放序号）。若用"现在 + 长度"算到期，
     * 玩家在末旁边来回走就会把清除时刻**无限推后 ⇒ 永远清不掉**。
     * 改用"设置时刻 + 长度"，同一轮申报的结果**恒等**。
     * <p>
     * 与 {@link #emote()} 一起、**只在 {@link #setEmote} 里写** ⇒ {@code emote()} 非空时它必然大于 0
     * （表情不落盘，读档后两者同时归零）⇒ 受理申报时不需要额外判断。
     * <p>
     * 普通字段：不落盘、不同步 —— 它只是"服务端记的账"，客户端不需要知道。
     */
    private long emoteSetAt;

    /** {@link #emoteSetAt} 的只读访问器（{@code emote} 包算到期时刻要用）。 */
    public long emoteSetAt() {
        return this.emoteSetAt;
    }

    /**
     * 设置表情。<b>只在服务端生效</b>（与 {@link #setState} 同构）。
     * <p>
     * ⚠️ <b>名字不做任何校验</b>：动画名是<b>客户端</b>的资产数据，服务端无从知道。
     * 客户端会在播放前预检、查不到就静默不播，因此拼错既不会报错也不会静默变成别的动画，
     * 但也不会有任何反馈 —— 这是设计 D4 明确接受的代价。
     * <p>
     * 除写字段外还做两件事，**每次调用都做**（含清空、含同名）：
     * <ol>
     *   <li>刷新 {@link #emoteSetAt()} —— 一次性表情的到期时刻由它算
     *       （含义与"为什么不能用 now"见该方法的说明）；</li>
     *   <li>作废该实体的待清计划（{@link NpcEmoteExpiryHandler#cancel}）——
     *       换了表情就绝不能按旧计划把**新**表情清掉。</li>
     * </ol>
     * 每次指令都递增播放序号，以便客户端区分同名重播。
     */
    public void setEmote(String animationName) {
        this.setEmote(animationName, EMOTE_MODE_NORMAL);
    }

    /**
     * 设置表情与播放模式。<b>只在服务端生效</b>（{@code playbackMode} 取值见 {@code EMOTE_MODE_*}）。
     * 空动画名会强制把播放模式复位为 {@link #EMOTE_MODE_NORMAL}。
     */
    public void setEmote(String animationName, int playbackMode) {
        if (this.level().isClientSide()) {
            return;
        }
        String normalized = animationName == null ? "" : animationName;
        int resolvedMode = normalized.isEmpty() ? EMOTE_MODE_NORMAL : normalizeEmotePlaybackMode(playbackMode);
        this.entityData.set(DATA_EMOTE, normalized);
        this.entityData.set(DATA_EMOTE_PLAYBACK_MODE, resolvedMode);
        this.entityData.set(DATA_EMOTE_REVISION, this.emoteRevision() + 1);
        this.emoteSetAt = this.level().getGameTime();
        NpcEmoteExpiryHandler.cancel(this);
    }

    /**
     * 仅切换当前表情的播放模式（不递增 {@link #DATA_EMOTE_REVISION}），供 CG 将首帧定格无缝解冻为播放态。
     * 仅服务端生效；当前无表情时强制归零。
     */
    public void setEmotePlaybackMode(int playbackMode) {
        if (this.level().isClientSide()) {
            return;
        }
        if (this.emote().isEmpty()) {
            this.entityData.set(DATA_EMOTE_PLAYBACK_MODE, EMOTE_MODE_NORMAL);
            return;
        }
        this.entityData.set(DATA_EMOTE_PLAYBACK_MODE, normalizeEmotePlaybackMode(playbackMode));
    }

    /** 当前表情播放模式（双端可读）。 */
    public int emotePlaybackMode() {
        return this.entityData.get(DATA_EMOTE_PLAYBACK_MODE);
    }

    /** 当前是否处于 CG 首帧定格态（播速应为 0）。 */
    public boolean isEmoteFrozen() {
        return this.emotePlaybackMode() == EMOTE_MODE_FROZEN_FIRST_FRAME && !this.emote().isEmpty();
    }

    /** 当前是否处于 CG 托管播放并保持末帧/循环态。 */
    public boolean isEmoteCgHeld() {
        int mode = this.emotePlaybackMode();
        return (mode == EMOTE_MODE_CG_PLAY_AND_HOLD || mode == EMOTE_MODE_CG_BLENDED_HOLD)
                && !this.emote().isEmpty();
    }

    private static int normalizeEmotePlaybackMode(int mode) {
        return mode == EMOTE_MODE_FROZEN_FIRST_FRAME
                || mode == EMOTE_MODE_CG_PLAY_AND_HOLD
                || mode == EMOTE_MODE_CG_BLENDED_HOLD
                ? mode : EMOTE_MODE_NORMAL;
    }

    /** 清除表情（等价于 {@code setEmote("")}）。{@code play … stop} 与 {@code reset} 都走它。 */
    public void clearEmote() {
        this.setEmote("");
    }

    /**
     * 现在是否因为"过场动画还没开始"而被临时隐藏。客户端渲染层据此跳过本体。
     * <p>
     * 只在演出窗口内为 {@code true}；动画开始的同一 tick 由
     * {@code CgCompletionHandler#triggerPendingAnimation} 清掉，之后恢复正常渲染。
     */
    public boolean isCutsceneHidden() {
        return this.entityData.get(DATA_CG_HIDDEN);
    }

    /** 设置过场前隐藏。<b>只在服务端生效</b>，与 {@link #setEmote} 同构。 */
    public void setCutsceneHidden(boolean hidden) {
        if (this.level().isClientSide()) {
            return;
        }
        this.entityData.set(DATA_CG_HIDDEN, hidden);
    }

    /** 当前是否启用了过场朝向硬锁（双端可读）。 */
    public boolean hasCutsceneLockedYaw() {
        return Float.isFinite(this.entityData.get(DATA_CG_LOCKED_YAW));
    }

    /** 过场锁定的偏航角（度）；未锁定时为 {@link Float#NaN}。 */
    public float cutsceneLockedYaw() {
        return this.entityData.get(DATA_CG_LOCKED_YAW);
    }

    /** 锁定过场朝向并立即在服务端对齐身体与头部。仅服务端生效。 */
    public void setCutsceneLockedYaw(float yaw) {
        if (this.level().isClientSide() || !Float.isFinite(yaw)) {
            return;
        }
        this.entityData.set(DATA_CG_LOCKED_YAW, yaw);
        this.applyCutsceneLockedYaw(yaw);
    }

    /** 解除过场朝向硬锁。仅服务端生效。 */
    public void clearCutsceneLockedYaw() {
        if (this.level().isClientSide()) {
            return;
        }
        if (Float.isFinite(this.entityData.get(DATA_CG_LOCKED_YAW))) {
            this.entityData.set(DATA_CG_LOCKED_YAW, Float.NaN);
        }
    }

    private void applyCutsceneLockedYaw(float yaw) {
        this.setYRot(yaw);
        this.yRotO = yaw;
        this.setYHeadRot(yaw);
        this.yHeadRotO = yaw;
        this.setYBodyRot(yaw);
        this.yBodyRotO = yaw;
        this.setXRot(0.0F);
        this.xRotO = 0.0F;
    }

    @Override
    public void tick() {
        super.tick();
        float lockedYaw = this.cutsceneLockedYaw();
        if (Float.isFinite(lockedYaw)) {
            this.applyCutsceneLockedYaw(lockedYaw);
        }
    }

    // ===================== 状态机 =====================

    /**
     * 当前有效状态。乘客关系由原版同步，基础移动模式由 {@link #DATA_STATE} 同步。
     */
    public NpcState state() {
        Entity vehicle = this.getVehicle();
        return vehicle != null && vehicle.shouldRiderSit() ? NpcState.SIT : this.movementState();
    }

    private NpcState movementState() {
        return NpcState.byId(this.entityData.get(DATA_STATE));
    }

    @Override
    public boolean startRiding(Entity vehicle, boolean force) {
        if (!super.startRiding(vehicle, force)) {
            return false;
        }
        if (!this.level().isClientSide() && vehicle.shouldRiderSit()) {
            this.clearEmote();
        }
        return true;
    }

    /** 是否处于飞行模式。便捷方法，等价于 {@code state() == NpcState.FLYING}。 */
    public boolean isFlying() {
        return this.state() == NpcState.FLYING;
    }

    /**
     * 切换状态。<b>只在服务端生效</b>（换导航/移动控制是服务端的事，AI 也只在服务端跑）。
     * <p>
     * <b>幂等</b>：与当前状态相同时<b>不重建</b>那两个字段。
     * 这不是洁癖 —— 重复执行等于把正在执行的移动路径丢掉，
     * 症状是"连按两次同一个状态指令，NPC 定在半空不动"。
     * <p>
     * ⚠️ <b>但"离开飞行"这一路即使在幂等分支里也要先 {@code setNoGravity(false)}。</b>
     * 因为 {@code NoGravity} 是原版持久化的、也能被外部写入
     * （{@code /data merge entity <npc> {NoGravity:1b}}、第三方模组），
     * 而状态不保证与它同步 ⇒ <b>"状态说没在飞"不等于"重力已经恢复"</b>。
     * 若把 {@code setNoGravity(false)} 只放在 {@link #disableFlight()} 里，
     * 那么处于脱钩状态的 NPC 执行本方法会变成**静默的 no-op**，只有 {@code reset} 能救。
     * <p>
     * 重力和导航由基础移动模式控制，坐姿由载具关系派生。
     * 子类要定制状态的**表现**（动画名）请覆写 {@link #stateAnimationName(NpcState)}。
     */
    public final void setState(NpcState next) {
        if (this.level().isClientSide() || next == NpcState.SIT) {
            return;
        }
        // 2026-09-29（用户裁定）：**任何 state 指令都清表情**。
        // 理由：表情会整层盖住状态动画，不清的话玩家分不清"指令到底生效没有"。
        // ⚠️ 这一句**必须在下面的幂等判断之前** —— 于是"已是 idle 再下发 state idle"
        // 同样会清表情（这正是用户要的语义）。
        // 代价（已确认接受）：表情不再能跨状态存在，"坐着飞"这类组合不再可能。
        this.clearEmote();
        if (next != NpcState.FLYING) {
            this.setNoGravity(false);      // 先闭合不变式，再做幂等判断
        }
        if (next == this.movementState()) {
            return;
        }
        this.entityData.set(DATA_STATE, next.id());
        this.switchState(next);
    }

    /**
     * 状态切换的**唯一**副作用集中点 —— 所有"进入某状态要做什么 / 离开某状态要收回什么"
     * 都写在这里，别处不许再散落一份。
     * <p>
     * ⚠️ <b>第一步无条件收掉上一个状态的副作用，且不留任何提前 return。</b>
     * 这是飞行那一轮的实机教训（当时的 I-3）：只要存在一条提前返回路径，
     * 就可能留下"状态说没飞、实体却浮着"的不一致 —— 那是最难查的一类 bug。
     * <p>
     * 当前只有 {@link NpcState#FLYING} 有副作用（换导航/移动控制 + 关重力）；
     * 其余状态只要求"不处于飞行"。**将来某个状态若需要更多副作用，加在这里。**
     * <p>
     * 2026-09-29：这里原本还有"进入姿态就取消移动与攻击指令"一条。姿态迁入表情系统后，
     * 剩下的两个状态都是移动模式 ⇒ <b>切换状态不再取消任何指令</b>
     * （移动指令保留并按新模式重新执行：同一条 {@code move} 在地面是"走"、在飞行是"飞"），
     * <b>表情会被状态切换清掉</b>（2026-09-29 用户裁定：`state`/`move`/`attack`/`reset` 都清表情）。
     */
    private void switchState(NpcState next) {
        if ((this.groundNavigation != null) != (next == NpcState.FLYING)
                && this.moveResult == MoveResult.ARRIVED) {
            // An unconsumed result belongs to the old mode's arrival metric.
            this.moveResult = MoveResult.CANCELLED;
        }
        // ① 无条件收掉"飞行"的副作用。判据是"暂存里还留着原导航"，
        //    而不是读 state()（此刻 entityData 已经是新状态了）。
        if (this.groundNavigation != null) {
            this.disableFlight();
        }

        // ② 装上新状态的副作用
        if (next == NpcState.FLYING) {
            this.enableFlight();
        }
        // 2026-09-29：这里原本还有一个"进入姿态就作废移动与攻击指令"的分支。
        // 姿态已迁入表情系统、不再是状态；而剩下的两态都是移动模式
        // ⇒ 切换状态**不再取消任何指令**（表情也不受状态切换影响）。
    }

    /**
     * 切到飞行模式 —— 走原版飞生物那套配方，我们只多做了"运行期换字段"这一件事。
     *
     * <h4>配方来源</h4>
     * NeoForge 21.1.236 里只有 4 个生物用 {@code FlyingMoveControl}：
     * {@code Bee} / {@code Parrot} / {@code Allay} / {@code WitherBoss}，
     * <b>全部是 {@code PathfinderMob} 后裔</b>，与本类同源。它们是在**构造期**换字段，
     * 我们挪到运行期；换字段本身是合法的，因为那两个字段不是 final，且每 tick 现读：
     * <pre>
     *   Mob.java:109   protected MoveControl moveControl;      ← 非 final
     *   Mob.java:112   protected PathNavigation navigation;   ← 非 final
     *   Mob.java:205,213   getMoveControl()/getNavigation() 现读字段（只额外判载具）
     *   Mob.java:797,804   serverAiStep 里也是现读 ⇒ 换掉当 tick 生效
     * </pre>
     *
     * <h4>为什么必须显式 setNoGravity(true)</h4>
     * {@code FlyingMoveControl} 只在<b>有移动目标时</b>才自己置 true
     * （{@code FlyingMoveControl.java:21}），而 {@code hoversInPlace=true} 时它
     * <b>空闲也不会关掉</b>（{@code :49-51} 的 {@code if (!this.hoversInPlace)}）。
     * ⇒ <b>"悬停" = 飞行中 + 没有移动目标</b>，不需要独立状态；
     * 但**关飞行时必须自己收回来**，那是 {@link #disableFlight()} 的责任。
     *
     * <h4>⚠️ 子类注册 goal 的两条红线（因为本类会在运行期换导航）</h4>
     * <ol>
     *   <li><b>不得把 {@code getNavigation()} 强转成 {@code GroundPathNavigation}</b> ——
     *       飞行时它是 {@code FlyingPathNavigation}，会 {@code ClassCastException} 崩服。
     *       原版踩这个坑的 goal 不少：{@code RestrictSunGoal.java:22,28}、
     *       {@code DoorInteractGoal.java:57}、{@code MoveThroughVillageGoal.java:91}。
     *       判类型请用 {@code GoalUtils}（{@code GoalUtils.java:13} 用的是 {@code instanceof}）。</li>
     *   <li><b>不得在构造期把 {@code getNavigation()} 存进字段</b> ——
     *       换字段之后那些 goal 操作的是**孤儿对象**：不崩，但"以为在走路其实没人 tick"。
     *       原版先例：{@code AvoidEntityGoal.java:24,56}、{@code FollowOwnerGoal.java:17,26}、
     *       {@code FollowMobGoal.java:23,36}。</li>
     * </ol>
     * 本类自己注册的三个 goal（{@code FloatGoal} / {@link NpcAttackGoal} /
     * {@code LookAtPlayerGoal}）都不违反这两条。
     */
    private void enableFlight() {
        // 先把原导航暂存起来，关飞行时原样换回（理由见 groundNavigation 的注释）。
        // 移动控制**不暂存** —— 它没有值得保留的状态，且换回一个可能停在旧 MOVE_TO 上的实例
        // 会带来"状态切走了它还在往旧目标挪"的问题，见 disableFlight()。
        this.stopOwnMotion();
        this.resetMoveProgress();
        this.groundNavigation = this.navigation;

        this.moveControl = new FlyingMoveControl(this, FLY_MAX_TURN, true);
        final FlyingPathNavigation flying = new NpcFlyingPathNavigation(this, this.level());
        // 三个开关照原版飞生物（Bee.java:565-567 / Allay.java:159-161）：
        // 站桩 NPC 不该开门、不该"浮在液体上"，但要能穿门（否则室内飞不动）。
        flying.setCanOpenDoors(false);
        flying.setCanFloat(false);
        flying.setCanPassDoors(true);
        this.navigation = flying;

        this.setNoGravity(true);
        // ⚠️ **刻意不设任何移动目标** —— "开启飞行"不等于"起飞"。
        // 用户 2026-09-27 改定的口径：状态切到 FLYING 就在**当前位置原地悬停**；
        // 要上天请再下一条 `move <空中坐标>`。
        // 这顺带从根上消灭了一整类问题：只要存在向上推力，在 noGravity 下
        // 重力恒为 0（{@code Entity.java:1173-1175} 的 {@code getGravity()}，且该方法
        // {@code final}、覆写不了）、竖直方向只剩 ×0.98 的衰减
        // （{@code LivingEntity.java:2341}）⇒ 推力一停要滑行约 50 倍速度的距离；
        // 而 {@code FlyingMoveControl.java:46} 对 Y 是 bang-bang（无比例项）、不会自行收力。
        // **不上升就没有这段滑行。**
    }

    /**
     * 切回地面模式。
     * <p>
     * ⚠️ <b>本方法刻意没有任何提前 return，保证 {@code setNoGravity(false)} 一定执行到。</b>
     * "浮空、但没人知道自己在飞"是最难查的一类状态：它不落地，又不接受地面移动控制。
     * <p>
     * <b>导航换回"原实例"、移动控制则用"新实例"</b>，两者不同是刻意的：
     * <ul>
     *   <li><b>导航</b>必须有原实例 —— {@code FloatGoal} 构造器打的 {@code setCanFloat(true)}
     *       只作用于最初那个对象（见 {@link #groundNavigation}）；</li>
     *   <li><b>移动控制</b>没有值得保留的状态（{@code operation} / {@code wantedX,Y,Z} /
     *       {@code speedModifier} 全是瞬态），而暂存实例**可能停在旧的一次 {@code MOVE_TO} 上**
     *       ⇒ 换回后它会朝那个过期的 {@code wantedPosition} 走一拍，必要时还会
     *       {@code getJumpControl().jump()}（{@code MoveControl.java:109}），
     *       表现为"状态已经切走了，它却还在往旧目标挪"。新实例从 {@code operation = WAIT} 起步，
     *       没有这类残留。</li>
     * </ul>
     * <p>
     * 顺序上"先停旧路径、再换字段"是有意的：否则旧 {@code FlyingPathNavigation} 还持有
     * 下一个路点，而 {@code moveControl} 已经换成地面版，会出现一拍
     * "地面移动控制执行空中路点"的错配。
     * 同理，换回的那个地面导航也要 {@code stop()} 一次 ——
     * 它在被换下时可能还留着起飞前的旧路径，不清掉的话 NPC 一落地就接着走那条旧路。
     * <p>
     * 另外 {@link #clearMotionCommands()} 会清理 NPC 自身的移动输入，
     * 那一句清掉的是**实体的输入字段**（{@code xxa}/{@code yya}/{@code speed}），
     * 与这里换对象是两件事、缺一不可 —— 详见该方法的 javadoc。
     */
    private void disableFlight() {
        this.setRouteFlightMultiplier(1.0D);
        // 只清"输入字段 + 寻路"，**保留 moveTarget**：状态切换承诺的是"移动指令保留、按新模式重新执行"
        // （见 NpcState 的类注释）。若连目标一起清掉，飞行中下的 move 会在落地后凭空消失。
        this.stopOwnMotion();            // 清 xxa / yya / speed（含 zza），但不碰 moveTarget
        this.resetMoveProgress();
        this.setNoGravity(false);

        this.moveControl = new MoveControl(this);

        if (this.groundNavigation != null) {
            this.groundNavigation.stop();     // 清掉它被换下时残留的旧路径
            this.navigation = this.groundNavigation;
        } else {
            // 理论上不可达（enableFlight 总会暂存），留作防御
            this.navigation = new GroundPathNavigation(this, this.level());
        }
        this.groundNavigation = null;
    }

    /**
     * 恢复到"刚被召唤出来的状态"：{@link NpcState#IDLE}、无移动、无攻击、地面站桩。
     * <p>
     * 它也是"路线"的终点：{@code reset} 会一并清掉路线（用户裁定 D6，与 {@code stop} 一致）。
     * <p>
     * 它是 {@code state … idle} + {@code stop} + {@code attack … stop} 三条的合并 ——
     * 存在的意义就是"一条命令回到默认"，不必记三条。
     * <p>
     * <b>末尾那句 {@code setNoGravity(false)} 是无条件执行的，不能写成 {@code if (isFlying())}。</b>
     * 理由见 {@link #setState}：{@code NoGravity} 是原版持久化的、也能被外部写入，
     * 而状态不保证与它同步 ⇒ 脱钩状态下加判断就正好修不回来。
     * （{@link #setState} 自己也会清一次，这里是**独立的第二道保险**，刻意不省。）
     */
    public void resetToDefault() {
        if (this.level().isClientSide()) {
            return;
        }
        this.stopMoving();
        // 与 stop 指令一致：reset 也要清路线（D6）。⚠️ 清路线放在这里与命令层，
        // **不放进 stopMoving()** —— 否则 attack() 的 clearMotionCommands() 会误伤路线（D7）。
        this.clearRoute();
        this.stopAttacking();
        // 2026-09-29：补上遗漏的一步 —— reset 也要清表情。
        // （原先漏了；现由探针 S2 的 B12 守着，防止再漏。）
        this.clearEmote();
        // 过场前隐藏与朝向锁都是纯瞬态；reset 必须把它们恢复，否则异常中断后会残留。
        this.setCutsceneHidden(false);
        this.clearCutsceneLockedYaw();
        this.setState(NpcState.IDLE);
        this.navigation.stop();
        this.setNoGravity(false);
    }

    // ===================== 路线（设计见 docs/plans/2026-09-30-npc-route-system-design.md）=====================

    /** 当前路线名；没有路线时为空。 */
    @Nullable
    public ResourceLocation routeName() {
        return this.routeName;
    }

    /**
     * 当前路线的解析结果；**没有路线、或数据文件不存在时返回 {@code null}**。
     * <p>
     * 调用方（{@code NpcRouteGoal}）必须按 fail-closed 处理 {@code null} ⇒ **挂起**，
     * 而不是当成"已完成"（用户裁定 D8）。这也是"路线文件被改名/删除"时的唯一表现。
     */
    @Nullable
    public NpcRoute route() {
        NpcRoute route = NpcRouteLoader.INSTANCE.get(this.routeName);
        if (route != null && route != resolvedRoute) {
            resolvedRoute = route;
            String mode = "inherit".equals(route.movement()) ? "" : ":" + route.movement();
            UUID shape = UUID.nameUUIDFromBytes((route.dimension() + ":" + route.arrivalRadius()
                    + ":" + route.waypoints() + mode).getBytes(java.nio.charset.StandardCharsets.UTF_8));
            if (!shape.equals(routeShape) || routeIndex != route.size()) reachedRouteEnd = false;
            if (!reachedRouteEnd) routeIndex = Math.min(routeIndex, route.size() - 1);
            routeShape = shape;
        }
        return route;
    }

    @Nullable
    public UUID routeVisit() {
        return routeVisit;
    }

    /** 提前完成沿途目标时保留当前路点，只有原归属仍匹配才移交。 */
    public void transferRoute(UUID previous, UUID next) {
        if (previous.equals(routeVisit) && !routeFinished()) routeVisit = next;
    }

    /** 读取前同步新的路线形状，缩短路线最多移到终点前，必须实际抵达。 */
    public int routeIndex() {
        route();
        return this.routeIndex;
    }

    /** 已抵达终点？（路线缺失时返回 false —— 缺失走"挂起"那条路，不是"已完成"。） */
    public boolean routeFinished() {
        NpcRoute route = this.route();
        return route != null && reachedRouteEnd;
    }

    /** 当前路点；没有路线 / 已抵达 / 数据缺失时为 {@code null}。 */
    @Nullable
    public Vec3 routeWaypoint() {
        NpcRoute route = this.route();
        return route == null ? null : route.waypoint(this.routeIndex);
    }

    /**
     * 指派路线。**下标一律归零**，即使指派的是同一条 —— 用户裁定：
     * 重新指派是一个明确的动作，就该重走一遍（设计 D5）。
     * <p>
     * ⚠️ 这里**不做**"路线是否存在"的判断：那是**命令层**的职责（两条命令都先查、未知即拒绝，
     * 与设计 D8 的"拒绝而不是静默写入"一致）。本方法只负责写状态 —— 所以它不校验、也不打日志。
     * 真正的"路线数据缺失"由 {@code NpcRouteGoal#canUse} 在运行期按名字报一次 WARN（那条路径
     * 还覆盖了**旧存档恢复**与 **{@code /reload} 之后文件消失**，它们都不经过命令层）。
     */
    public void setRoute(@Nullable ResourceLocation id) {
        setRoute(id, null);
    }

    public void setRoute(@Nullable ResourceLocation id, @Nullable UUID visit) {
        if (this.level().isClientSide()) {
            return;
        }
        this.stopRouteMove(this.moveRevision);
        this.setRouteFlightMultiplier(1.0D);
        if (this.resolvedRoute != null && this.resolvedRoute.airborne() && this.isFlying()) {
            this.setState(NpcState.IDLE);
        }
        ++this.routeRevision;
        this.routeName = id;
        this.routeVisit = visit;
        this.resolvedRoute = null;
        this.routeShape = null;
        this.reachedRouteEnd = false;
        this.routeIndex = 0;
    }

    /**
     * 清掉路线（{@code stop} 与 {@code reset} 走这里 —— 用户裁定 D6）。
     * <p>
     * ⚠️ <b>刻意不放进 {@link #stopMoving()}</b>：{@code attack()} 会调 {@code clearMotionCommands()}，
     * 而"攻击不该毁掉路线"是刻意的（D7）。分工：{@code stopMoving} 只管移动，路线由命令层与
     * {@link #resetToDefault()} 清。
     */
    public void clearRoute() {
        this.setRoute(null);
    }

    /** 推进到下一个路点；只有寻路任务确认了最后一个路点才会写入完成回执。 */
    public void advanceRouteIndex() {
        NpcRoute route = this.route();
        if (route != null && this.routeIndex < route.size()) {
            ++this.routeIndex;
            this.reachedRouteEnd = this.routeIndex == route.size();
        }
    }

    private long startMove(Vec3 pos, boolean route) {
        if (this.level().isClientSide()) {
            return 0L;
        }
        this.clearEmote();
        this.stopOwnMotion();
        ++this.moveRevision;
        this.moveResult = MoveResult.ACTIVE;
        this.routeMove = route;
        this.moveTarget = pos;
        this.resetMoveProgress();
        return this.moveRevision;
    }

    private void resetMoveProgress() {
        this.moveRepathCooldown = 0;
        this.moveBestDistSqr = Double.MAX_VALUE;
        this.moveNoProgressCount = 0;
        this.routeStalled = false;
        this.moveSample = null;
    }

    public MoveResult moveResult(long revision) {
        return revision == this.moveRevision ? this.moveResult : MoveResult.CANCELLED;
    }

    /** 当前路线移动是否已连续无进展并转入低频重试（供路线 Goal 记录一次性 WARN 与终点兜底）。 */
    public boolean isRouteMoveStalled(long revision) {
        return revision == this.moveRevision && this.routeMove
                && this.moveResult == MoveResult.ACTIVE && this.routeStalled;
    }

    /** 路线被抢占或挂起时，不能顺带清掉之后收到的单点移动。 */
    public void stopRouteMove(long revision) {
        if (revision == this.moveRevision && this.routeMove && this.moveResult == MoveResult.ACTIVE) {
            if (this.isFlying() && !this.isPassenger()) this.setDeltaMovement(Vec3.ZERO);
            this.stopMoving();
        }
    }

    /** 只重试受阻的这一段，保留远离起点的路点下标。 */
    public boolean needsRouteHelp() {
        return isRouteMoveStalled(this.moveRevision) && this.route() != null && !routeFinished();
    }

    public void retryWaypoint() {
        if (level().isClientSide() || this.route() == null || routeFinished()) return;
        this.stopRouteMove(this.moveRevision);
        ++this.routeRevision;
    }

    public long routeRevision() {
        return this.routeRevision;
    }

    /** 只改本路线自己的临时属性。分身重载后由 Goal 按已保存的路点重新赋值。 */
    public void setRouteFlightMultiplier(double multiplier) {
        var speed = this.getAttribute(Attributes.FLYING_SPEED);
        if (speed == null || this.level().isClientSide()) return;
        var current = speed.getModifier(ROUTE_FLIGHT_SPEED);
        if (multiplier == 1.0D) {
            if (current != null) speed.removeModifier(ROUTE_FLIGHT_SPEED);
        } else if (current == null || current.amount() != multiplier - 1.0D) {
            speed.addOrUpdateTransientModifier(new AttributeModifier(ROUTE_FLIGHT_SPEED, multiplier - 1.0D,
                    AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
    }

    /**
     * 地面的**到位判定半径**（格）—— 供路线 goal 给自己的抵达半径设下限。
     * <p>
     * 若路线的 {@code arrival_radius} 比它更小，就会出现：移动层判"已到位"并清掉目标，
     * 而 goal 判"还没到"又立刻补发 ⇒ **两者每 tick 打架**（并且每次都清一次表情）。
     * 故 goal 取 {@code max(路线半径, 本值 + 0.5)}。暴露成方法而不是把常量改 public，
     * 是为了让"这是移动层的语义"这件事留在移动层这边。
     */
    public static double groundArriveDistance() {
        return MOVE_ARRIVE_DISTANCE;
    }

    // ===================== 多人：归属与可见性 =====================

    /** 私有分身的归属玩家；{@code null} = 公共锚点。 */
    @Nullable
    public UUID owner() {
        return this.owner;
    }

    /**
     * 设置归属。**只在服务端生效**（与 {@link #setRoute} 同构：客户端不持有这类权威状态）。
     * <p>
     * 传 {@code null} 即"变回公共锚点"。
     */
    public void setOwner(@Nullable UUID owner) {
        if (this.level().isClientSide()) {
            return;
        }
        this.owner = owner;
    }

    /** 已经报过"私有但没有剧情声明"的实体（每个实体只报一次，避免每追踪周期刷屏）。 */
    private static final Set<java.util.UUID> WARNED_ORPHAN = new java.util.HashSet<>();

    /** 是否是**私有分身**（有主）。 */
    public boolean isPrivate() {
        return this.owner != null;
    }

    /**
     * 原版钩子：<b>这个实体要不要发给该玩家</b>。
     * <p>
     * {@code ChunkMap.TrackedEntity.updatePlayer}（{@code ChunkMap.java:1327-1343}）每个追踪周期
     * 逐玩家调用它：返回 {@code false} ⇒ 对该玩家 {@code removePairing} 且永不 {@code addPairing}
     * ⇒ 该玩家客户端上**这个实体根本不存在**（无渲染、无碰撞箱、无法右键）。
     * 本类只做转发，判定写在可覆写的 {@link #visibleTo} 里。
     */
    @Override
    public boolean broadcastToPlayer(ServerPlayer player) {
        return this.visibleTo(player);
    }

    /**
     * <b>交互闸门</b>：该玩家此刻能不能与这只 NPC **对话**（右键 / 回复包两条路径共用）。
     * <p>
     * ⚠️ 它与 {@link #visibleTo} <b>刻意不同</b>：调试视角只改"看得见"，<b>不改"能交互"</b>
     * （用户 2026-10-14 的 D9 裁定）。规则：
     * <ul>
     *   <li><b>无主</b>：没有剧情声明的公共 NPC 可以对话。剧情锚点的右键重开单独受理。</li>
     *   <li><b>有主</b>：已结束开场准备的分身可与主人对话。</li>
     * </ul>
     * <p>
     * ⚠️ 2026-10-14 修：原实现只在右键路径拒绝"非本人私有分身"，于是**开启调试视角后可以右键
     * 公共锚点**并打开它的对话（用户实机发现）—— 与 D9"只看不动"矛盾。现在两条路径统一走本方法。
     */
    public boolean isTalkableBy(net.minecraft.world.entity.player.Player player) {
        // 演出开始前本体不可见，也不能在此时被右键打开对话（否则会在淡入黑场里弹出窗口）。
        if (this.isCutsceneHidden()) {
            return false;
        }
        if (this.owner == null) {
            return NpcStoryLoader.INSTANCE.get(this.getType()) == null;
        }
        return player.getUUID().equals(this.owner) && !NpcPrologueHandler.isPreparing(this);
    }

    /**
     * 该玩家能不能看见本实体。**纯函数：不写实体字段、不发包、不查实体。**
     * <p>
     * 判定顺序**刻意是"先归属、后数据"**：
     * <ul>
     *   <li><b>有主人</b>（私有分身）：先判"是不是我的" —— 不是 ⇒ 直接不可见。
     *       ⚠️ 这一步**不查剧情数据**：私有性是实体自身的状态，数据缺失/loader 没跑时
     *       绝不能退化成"对所有人可见"（那会把私有分身暴露给全服）。</li>
     *   <li>是我的 ⇒ 还要求我**处在剧情区间内**：
     *       已获得起点进度 **且** 未进入"已完成且要回收"的状态。
     *       ⚠️ 前者守住不变量"任一玩家眼里恰好一个"（进度被撤回而分身还没被删掉时，
     *       玩家只看到锚点，分身随后由对账器删掉）。
     *       ⚠️ 后者是 {@code keep_after_finish=false} 的观感面：通关后分身即将被回收，
     *       此刻起就让玩家看到**公共锚点**（它就在剧情结尾把 NPC 送回去的位置上）⇒ 观感连续。</li>
     *   <li><b>无主人</b>：普通 NPC 恒可见。剧情锚点对正在等待重开的玩家可见。</li>
     * </ul>
     * 判定只依赖实体自身的归属 + 该玩家的进度 ⇒ O(1)，不需要任何实体搜索。
     * <p>
     * ⚠️ 不可在这里写缓存/发通知/查实体：它每追踪周期对范围内每个玩家都被调用。
     */
    protected boolean visibleTo(ServerPlayer player) {
        // 调试视角（2026-10-14，D8/D9）：开着就看得见**所有** NPC —— 包括永不显示的公共锚点与别人的分身。
        // 它只改可见性、不改交互（私有分身的交互闸门仍在 NpcDialogueHandler 里）。
        if (NpcDebugView.isOn(player)) {
            return true;
        }
        NpcStory story = NpcStoryLoader.INSTANCE.get(this.getType());
        if (this.owner != null) {
            if (!player.getUUID().equals(this.owner)) {
                return false;
            }
            // 剧情声明缺失（文件被删/改名/写错）⇒ **一律不可见**（fail-closed）：
            // 这种"孤儿分身"如果继续只对主人可见，玩家就会**同时**看到锚点与它 ⇒ 破坏"恰好一个"的不变量。
            // 它不会被本模组清理（该类型已不在对账范围内）⇒ 留一条 WARN，管理员可用 /kill 收尾。
            if (story == null) {
                if (WARNED_ORPHAN.add(this.getUUID())) {
                    BeLoongCore.LOGGER.warn(
                            "[BeLoong] private npc '{}' has an owner but no npc_story for its type '{}'"
                                    + " — hiding it; remove it manually (/kill) if it lingers",
                            this.getUUID(), this.getType());
                }
                return false;
            }
            // ⚠️ && 的短路是有意的：没开始过的玩家连"是否已完成"都不必查
            // （少一次进度查询，也少一条懒建的空进度记录）。
            return NpcPrologueHandler.isPreparing(this)
                    || (NpcDialogueStage.isEarned(player, story.startAdvancement())
                    && !finishedAndReaped(player, story));
        }
        // 公共锚点同时是该剧情超时后的重开入口。
        return story == null || NpcPrologueHandler.canSeeRetryAnchor(player, this, story);
    }

    /**
     * 「剧情已完成、且该剧情声明通关后**不保留**分身」—— 此时该玩家眼里应当看到的是**公共锚点**。
     * <p>
     * 抽成一个方法是为了让上面两处分支读起来是同一句话。
     * <p>
     * ⚠️ 它**不是**"纯查询"：一次进度查询（{@code isEarned(end)} —— 底层对未追踪的进度会顺手登记一条
     * 空记录，见 {@code NpcDialogueStage} 的说明）+ 一次字段读。调用方靠 {@code &&} 的短路来避免
     * 为"根本没开始过的玩家"付这次查询。
     */
    private static boolean finishedAndReaped(ServerPlayer player, NpcStory story) {
        return !story.keepAfterFinish()
                && NpcDialogueStage.isEarned(player, story.endAdvancement());
    }

    // ===================== 租约（私有分身的生命周期）=====================

    /** 出生时刻（游戏时间）；0 = 无租约。 */
    public long bornAt() {
        return this.bornAt;
    }

    /** 绝对到期时刻；0 = 无租约，{@code Long.MAX_VALUE} = 永久。 */
    public long expireAt() {
        return this.expireAt;
    }

    /**
     * 写入租约。**只在服务端生效**（与 {@link #setOwner} 同构）。
     * <p>
     * {@code expireAt} 由调用方在**生成那一刻**用数据里的时长折算好（{@code NpcStory#expiryAt}），
     * 本类不碰数据 —— 这样"改数据里的时长"不会影响已存在的分身。
     */
    public void setLease(long bornAt, long expireAt) {
        if (this.level().isClientSide()) {
            return;
        }
        this.bornAt = bornAt;
        this.expireAt = expireAt;
    }

    /** 按给定时刻判断租约是否已到期（无租约或永久 ⇒ 永不到期）。 */
    public boolean hasExpired(long now) {
        return this.expireAt > 0L && this.expireAt != Long.MAX_VALUE && now >= this.expireAt;
    }

    /** 通关且 {@code keep_after_finish=true} 的分身：离线到期分支不删它。 */
    public boolean keptAfterFinish() {
        return this.keptAfterFinish;
    }

    /** 打/清"通关保留"标记。**只在服务端生效**（与 {@link #setLease} 同构）。 */
    public void setKeptAfterFinish(boolean kept) {
        if (this.level().isClientSide()) {
            return;
        }
        this.keptAfterFinish = kept;
    }


    /**
     * 状态落盘用的 NBT 键。
     * <p>
     * <b>带模组前缀是刻意的</b>：实体 NBT 是最容易跨模组撞名的地方
     * （本模组另两处先例风格还不统一：{@code TornadoEntity.java:376} 用 {@code "Life"}、
     * {@code DisasterPortalFrameEntity.java:47} 用 {@code "eye_id"}）。
     * 加前缀后零撞名风险，代价只是键名长一点。
     */
    private static final String STATE_NBT_KEY = "BeloongState";

    /**
     * 路线名（{@code beloong:xxx}）。**这是"NPC 身上只有一个路线"的结构性保证** ——
     * 只有一个键，所以不可能同时存在两条（用户裁定）。
     */
    private static final String ROUTE_NBT_KEY = "BeloongRoute";

    /** 当前走到第几个路点。**必须落盘**：否则重启后会倒着走回第 0 个点。 */
    private static final String ROUTE_INDEX_NBT_KEY = "BeloongRouteIndex";

    /**
     * 私有分身的**归属玩家**（UUID）。**没有这个键 = 公共锚点**。
     * <p>
     * 用原版的 {@code putUUID}/{@code hasUUID}/{@code getUUID} 而不是自己拆字符串：
     * UUID 是原版实体 NBT 的既有类型，拆字符串只会多一处解析失败的可能。
     * <p>
     * ⚠️ 只有**非空**才写：公共锚点的存档里不该出现这个键（旧存档读到的就是"空"
     * ⇒ 公共锚点 ⇒ 行为与引入本系统之前一致）。
     */
    private static final String OWNER_NBT_KEY = "BeloongOwner";

    /** 私有分身的出生时刻（所在维度的游戏时间 tick）。 */
    private static final String BORN_AT_NBT_KEY = "BeloongBornAt";

    /**
     * 私有分身的**绝对到期时刻**（所在维度的游戏时间 tick）；{@code Long.MAX_VALUE} = 永久。
     * <p>
     * ⚠️ 存**绝对时刻**而不是"只存出生时刻、时长每次现读数据"：设计 D14 承诺
     * "以后改数据里的时长**不会**追溯影响已经存在的分身" —— 若每次现读，改数据就会改变老分身的寿命。
     */
    private static final String EXPIRE_AT_NBT_KEY = "BeloongExpireAt";

    /** 通关保留标记（见 {@link #keptAfterFinish}）；只在私有分身上写。 */
    private static final String KEPT_AFTER_FINISH_NBT_KEY = "BeloongKeptAfterFinish";

    /**
     * 状态落盘。
     * <p>
     * <b>写名字而不是 ordinal</b>：枚举顺序将来变了也不会把旧存档读错
     * （原版同做法：{@code Armadillo.java:251} 写的是 {@code getState().getSerializedName()}）。
     * <p>
     * 只落盘<b>状态</b>，**不落盘移动目标**（{@code moveTarget}）——
     * "去某点"是**指令**不是**状态**（与攻击目标同类），重登后原地待命即可。
     */
    @Override
    public void addAdditionalSaveData(CompoundTag compound) {
        super.addAdditionalSaveData(compound);
        compound.putString(STATE_NBT_KEY, this.movementState().getSerializedName());
        // 有路线才写这两个键：没路线的 NPC 存档里不该出现它们（旧存档读到的就是"空" ⇒ 无路线 ✓）。
        if (this.routeName != null) {
            compound.putString(ROUTE_NBT_KEY, this.routeName.toString());
            compound.putInt(ROUTE_INDEX_NBT_KEY, this.routeIndex);
            if (routeVisit != null) compound.putUUID("BeloongRouteVisit", routeVisit);
            if (routeShape != null) compound.putUUID("BeloongRouteShape", routeShape);
            compound.putBoolean("BeloongRouteReached", reachedRouteEnd);
        }
        // 同理：只有私有分身才写归属键（公共锚点的存档里不该出现它）。
        if (this.owner != null) {
            compound.putUUID(OWNER_NBT_KEY, this.owner);
            compound.putLong(BORN_AT_NBT_KEY, this.bornAt);
            compound.putLong(EXPIRE_AT_NBT_KEY, this.expireAt);
            compound.putBoolean(KEPT_AFTER_FINISH_NBT_KEY, this.keptAfterFinish);
        }
    }

    /**
     * 状态读盘 —— <b>必须经 {@link #setState} 恢复，不能直接写 {@code entityData}</b>。
     * <p>
     * 因为"进入某个状态"是有**副作用**的（飞行要换导航与移动控制并关重力，见
     * {@link #switchState}）；只写同步数据的话，重登后会得到"状态说在飞、实际却是地面导航
     * 且重力照旧"的分裂实体 —— 正是飞行那一轮 I-3 那类最难查的不一致。
     * <p>
     * <b>名字对不上时回落 {@link NpcState#IDLE}</b>（{@link NpcState#byNameLenient}）：
     * 旧存档、降级、玩家手改存档都会出现对不上的名字，崩掉等于坏档。
     * ⚠️ 这与**指令参数**的处理是**刻意相反**的（那边必须严格报错，
     * 见 {@link NpcState#byNameStrict}）—— 两种场合的正确行为相反，不许合并。
     * <p>
     * <b>向后兼容</b>：旧存档没有这个键 ⇒ {@code getString} 返回空串 ⇒ 回落 {@code IDLE}
     * ⇒ 与"还没有状态系统之前"的行为一致；同时也会把旧存档里可能残留的
     * {@code NoGravity} 清掉（{@link #setState} 对非飞行状态会清）。
     * <p>
     * ⚠️ 读取**只发生在这里** ⇒ 运行期用 {@code /data merge} 改这个键**不会即时生效**，
     * 要重登一次。这与 {@code /data merge} 改 {@code NoGravity} 立刻生效不同，别混淆。
     */
    @Override
    public void readAdditionalSaveData(CompoundTag compound) {
        super.readAdditionalSaveData(compound);
        this.setState(NpcState.byNameLenient(compound.getString(STATE_NBT_KEY)));
        // 宽容解析（对应 NpcState.byNameLenient 的口径）：解析不出来的名字当"没有路线"，绝不因坏档崩掉。
        String route = compound.getString(ROUTE_NBT_KEY);
        this.routeName = route.isEmpty() ? null : ResourceLocation.tryParse(route);
        this.routeIndex = Math.max(0, compound.getInt(ROUTE_INDEX_NBT_KEY));
        // 向后兼容：旧存档没有这个键 ⇒ hasUUID 为 false ⇒ owner 保持 null ⇒ 公共锚点。
        this.owner = compound.hasUUID(OWNER_NBT_KEY) ? compound.getUUID(OWNER_NBT_KEY) : null;
        // 租约同理向后兼容：旧存档没有这几个键 ⇒ getLong 返回 0 ⇒ 无租约（不会被误判成已过期）。
        this.bornAt = compound.getLong(BORN_AT_NBT_KEY);
        this.expireAt = compound.getLong(EXPIRE_AT_NBT_KEY);
        this.keptAfterFinish = compound.getBoolean(KEPT_AFTER_FINISH_NBT_KEY);
        this.routeVisit = compound.hasUUID("BeloongRouteVisit") ? compound.getUUID("BeloongRouteVisit") : null;
        this.routeShape = compound.hasUUID("BeloongRouteShape") ? compound.getUUID("BeloongRouteShape") : null;
        this.reachedRouteEnd = compound.getBoolean("BeloongRouteReached");
        this.resolvedRoute = null;
    }

    /**
     * 清掉"位移类"指令，不碰攻击指令。
     * <p>
     * 不再有冲刺复位：奔跑已取消（用户裁定"不要额外的奔跑状态"），
     * 速度差异改由原版进度/效果经移速属性体现。
     *
     * <h4>为什么停导航时还要清移动输入</h4>
     * <b>这是 2026-09-27 一个实机 bug 的修复，不要改回去。</b>
     * 现象：NPC 飞行中收到 {@code move}、正在寻路时执行 {@code state … idle}，
     * 落地后**站在地上一一直跳**，而且**退出重进就恢复正常**。
     * <p>
     * 根因是实体的**输入字段**没人清 —— {@code FlyingMoveControl} 每 tick 会写竖直输入
     * {@code Mob#yya}（{@code FlyingMoveControl.java:41,46}），而它是**粘性字段**：
     * <ul>
     *   <li>{@code MoveControl} 的 WAIT 分支**只清 {@code zza}，从不清 {@code yya}**
     *       （{@code MoveControl.java:117-118} 的 {@code } else { this.mob.setZza(0.0F); }}）；</li>
     *   <li>每 tick 衰减的只有 {@code xxa} 与 {@code zza}，**{@code yya} 不在其中**
     *       （{@code LivingEntity.java:2806-2807}）；</li>
     *   <li>飞行控制器的 WAIT 分支会清 {@code yya}，但切换模式时会先换掉控制器。
     *       因此退出飞行时要主动清实体上的输入。</li>
     * </ul>
     * ⇒ 不清理的话，实体每 tick 都被加一个向上的输入 ⇒ 离地、被重力拉回、再推上去 ⇒ **一直跳**。
     * 而 {@code yya} 与 {@code speed} 都是**瞬态字段**，所以重登即恢复 —— 极易被误判成
     * "存档坏了"或"某个 goal 有问题"。
     * <p>
     * 顺带把 {@code speed} 也归零有两个理由：地面分支的加速度系数是
     * {@code getFrictionInfluencedSpeed} = {@code getSpeed() × 0.216/f³}
     * （{@code LivingEntity.java:2428-2429}），而 {@code FlyingMoveControl} 把它写过
     * （{@code setSpeed}；{@code Mob.java:557-560} 会连带写 {@code zza}）⇒ 不归零会**放大**上面那个推力；
     * 取消、到达与切换模式都使用同一套清输入的逻辑。切换模式保留目标。
     */
    private void clearMotionCommands() {
        this.finishMove(MoveResult.CANCELLED);
    }

    private void finishMove(MoveResult result) {
        this.moveTarget = null;
        this.moveResult = result;
        this.resetMoveProgress();
        this.stopOwnMotion();
        if (result == MoveResult.ARRIVED) {
            // Keep gravity/vertical momentum for ground movement. A flying NPC should hover at its stopping point.
            this.setDeltaMovement(0.0D, this.isFlying() ? 0.0D : this.getDeltaMovement().y, 0.0D);
        }
    }

    private void stopOwnMotion() {
        // Mob.stopInPlace() follows getNavigation(), which can return a controlled vehicle's navigation.
        this.navigation.stop();
        this.setXxa(0.0F);
        this.setYya(0.0F);
        this.setSpeed(0.0F);
        if (this.moveControl.hasWanted()) {
            // The controller still runs after customServerAiStep, even if navigation just stopped.
            this.moveControl.setWantedPosition(this.getX(), this.getY(), this.getZ(), 0.0D);
        }
    }

    /**
     * 地面和飞行的单点指令与数据路线复用这里的续路。
     * <p>
     * 地面与飞行<b>共用这一套</b>，而且**必须**共用：{@code FlyingPathNavigation} 同样继承
     * {@code PathNavigation}，下面那条距离上限在飞行上会**一模一样**地复现。
     * 唯一的分叉是"是否到位"的口径（空中三维、地面二维），见方法内注释。
     *
     * <h4>问题：原版寻路一次走不到远处</h4>
     * {@code PathNavigation#moveTo(x,y,z,speed)} 只做一次寻路，而那次寻路的
     * <b>探索半径就是 {@code Attributes.FOLLOW_RANGE}</b>：
     * <pre>
     *   PathNavigation.java:151  createPath(..., (float)this.mob.getAttributeValue(Attributes.FOLLOW_RANGE))
     *   PathNavigation.java:169  this.pathFinder.findPath(..., followRange, accuracy, ...)
     *   PathFinder.java:91,99    只展开 distanceTo/walkedDistance &lt; maxRange 的节点
     *   PathFinder.java:116-122  到不了目标时用 getBestNode() 重建**部分路径**，
     *                            并带 reachesTarget = false 返回
     * </pre>
     * 而 {@code Mob.createMobAttributes()} 给的 {@code FOLLOW_RANGE} 默认是 <b>16</b>。
     * ⇒ 目标超过约 16 格时，NPC 只会走到离目标最近的**可达**节点就停下 ——
     * 实机症状正是"走了一半就停"。
     * <p>
     * 之所以**不**直接把 {@code FOLLOW_RANGE} 调大：它在 {@code PathNavigation.java:65}
     * 还决定访问节点预算（{@code floor(FOLLOW_RANGE * 16)}），且在构造时只算一次；
     * 调大等于同时把搜索区域放大到三次方级别，反而更容易撞上预算而寻路失败。
     * 原版 mob 也正是靠 goal 定期重新寻路来解决长距离移动的。
     *
     * <h4>为什么放在这里而不是放在 goal 里</h4>
     * {@code customServerAiStep} 在 {@code Mob.java:800}，位于
     * {@code :792 goalSelector.tick()} 与 {@code :797 navigation.tick()} <b>之后</b>。
     * 于是本方法续的路不会被任何 goal 的拆解抹掉 —— 顺带解决了另一处已知缺陷：
     * {@code MeleeAttackGoal.stop()} 会<b>无条件</b>调 {@code nav.stop()}
     * （{@code MeleeAttackGoal.java:94}）；它现在只造成最多 1 tick 的停顿 ——
     * 因为 {@code nav.stop()} 会让 {@code isDone()} 立刻为真，下一 tick 本方法就把路续回来。
     * <p>
     * （新契约下 {@code stopAttacking()} **不再**停寻路：攻击轴与移动轴是正交的。）
     */
    private void tickMoveCommand() {
        if (this.isPassenger()) {
            // 只暂停自身寻路，保留移动目标，避免操作载具可能持有的导航。
            this.navigation.stop();
            this.resetMoveProgress();
            return;
        }
        if (this.moveTarget == null) {
            return;
        }
        if (this.routeMove && this.isFlying()) {
            NpcRoute route = this.route();
            if (route != null && route.airborne()) {
                this.tickFlightLeg(route);
                return;
            }
        }
        if (this.navigation instanceof NpcGroundPathNavigation ground && !ground.canPlanMovement()) {
            return;
        }

        // 到位判定的口径**按状态分叉**：
        //  · 水平参考点统一对齐到原版寻路最终引导的方块停靠点（Math.floor(x/z) + nodeOffset），
        //    配合下方 moveTo(..., accuracy = 0, 1.0D) 真正走到目标格内，避免整数方块角坐标相对方块中心
        //    与 maxDistanceToWaypoint 产生 1.34~1.58 格几何偏差而卡死。
        //  · 地面单点指令：只看水平。原版地面导航会把 Y 规整到可站立面。
        //  · 地面路线：允许正常脚底落差，但不能把高空路点正下方算作到位。
        //  · 空中：必须三维。FlyingPathNavigation **没有**那套吸附
        //    （它不覆写 createPath(BlockPos)），Y 本身就是目标的一部分 ——
        //    "起飞"这件事就是靠 Y 完成的。
        final Vec3 anchor = this.navigationAnchor(this.moveTarget);
        final double dx = anchor.x - this.getX();
        final double dy = anchor.y - this.getY();
        final double dz = anchor.z - this.getZ();
        final boolean flying = this.isFlying();
        final double horizontalDistSqr = dx * dx + dz * dz;
        final double arrivalDistSqr = flying ? horizontalDistSqr + dy * dy : horizontalDistSqr;
        final double arriveDistance = flying
                ? FLY_ARRIVE_DISTANCE
                : Math.max(MOVE_ARRIVE_DISTANCE, this.getBbWidth() * 0.75D);
        final boolean heightReached = flying || !this.routeMove || Math.abs(dy) <= ROUTE_WAYPOINT_Y_TOLERANCE;

        if (heightReached && (arrivalDistSqr <= arriveDistance * arriveDistance
                || this.passedMoveTarget(anchor, flying, arriveDistance))) {
            this.finishMove(MoveResult.ARRIVED);
            return;
        }

        if (this.moveRepathCooldown > 0) {
            --this.moveRepathCooldown;
        }
        // 让原版跟完整条路径。突然丢路或规划失败必须遵守冷却，已走完并缩短距离的短路径可立即接续。
        if (!this.navigation.isDone()) {
            return;
        }
        Path finishedPath = this.navigation.getPath();
        // 路线的爬升也算进展，即使水平距离暂时没有变小。
        double remainingDistSqr = this.routeMove ? horizontalDistSqr + dy * dy : arrivalDistSqr;
        boolean improved = remainingDistSqr < this.moveBestDistSqr - 1.0E-4D;
        if (this.moveRepathCooldown > 0 && (finishedPath == null || !improved)) {
            return;
        }

        if (improved) {
            this.moveBestDistSqr = remainingDistSqr;
            this.moveNoProgressCount = 0;
            this.routeStalled = false;
        } else {
            ++this.moveNoProgressCount;
            if (!this.routeMove) {
                if (this.moveNoProgressCount > MOVE_MAX_NO_PROGRESS) {
                    BeLoongCore.LOGGER.debug("[BeLoong] npc move target unreachable, giving up at {} for {}",
                            this.blockPosition(), this.moveTarget);
                    this.finishMove(MoveResult.FAILED);
                    return;
                }
            } else if (this.moveNoProgressCount >= MOVE_MAX_NO_PROGRESS) {
                // 路线不因暂卡、绕路或目标区块未加载而销毁：标记停滞并退避到低频重试，条件恢复后继续走。
                this.routeStalled = true;
            }
        }

        this.moveRepathCooldown = this.routeMove && this.routeStalled
                ? ROUTE_STALL_REPATH_INTERVAL : MOVE_REPATH_INTERVAL;
        if (!this.issueNavigationTo(this.moveTarget, flying)) {
            this.navigation.stop();
        }
    }

    /**
     * 已规划净空的航线直接控制下一步速度。FlyingMoveControl 在水平飞行中也会持续
     * 给出向下输入，无法稳定通过灯笼下方的窄口。仍由原版 travel / move 做碰撞和触地。
     * 单点飞行指令与旧式路线保持原有寻路。
     */
    private void tickFlightLeg(NpcRoute route) {
        Vec3 delta = this.moveTarget.subtract(this.position());
        if (delta.lengthSqr() < this.moveBestDistSqr - 1.0E-5D) {
            this.moveBestDistSqr = delta.lengthSqr();
            this.moveNoProgressCount = 0;
            this.routeStalled = false;
        } else if (++this.moveNoProgressCount >= ROUTE_STALL_REPATH_INTERVAL) {
            this.routeStalled = true;
        }
        if (delta.horizontalDistanceSqr() > 0.01D) {
            float yaw = (float) Math.toDegrees(Mth.atan2(-delta.x, delta.z));
            this.setYRot(Mth.approachDegrees(this.getYRot(), yaw, FLY_MAX_TURN));
        }
        // 最后一小段持续向下探地。只有 Goal 在实际触地且位置吻合时才签发回执。
        if (this.routeIndex == route.size() - 1 && delta.horizontalDistanceSqr() <= 0.04D
                && Math.abs(delta.y) <= 0.5D) {
            delta = new Vec3(delta.x, -0.1D, delta.z);
        }
        double speed = this.getAttributeValue(Attributes.FLYING_SPEED);
        Vec3 step = delta.lengthSqr() <= speed * speed ? delta : delta.normalize().scale(speed);
        this.setDeltaMovement(this.isChunkLoadedAt(this.getX() + step.x, this.getZ() + step.z)
                ? step : Vec3.ZERO);
    }

    /**
     * 下发一次原版寻路：
     * <ul>
     *   <li>传 {@code accuracy=0}（而非默认 1）让 {@code PathFinder} 真正走到目标方块内部；</li>
     *   <li>地面目标所在区块未加载时，原版 {@code GroundPathNavigation#createPath} 会直接返回 {@code null}；
     *       或目标超出局部搜索区域（{@value #RELAY_TRIGGER_DISTANCE} 格）且直达规划失败时，
     *       自动沿目标方向在已加载区块内取 14/10/6 格临时中继点，让 NPC 立刻朝目标方向趋近。</li>
     * </ul>
     */
    private boolean issueNavigationTo(Vec3 target, boolean flying) {
        if (flying) {
            return this.navigation.moveTo(target.x, target.y, target.z, 0, 1.0D);
        }
        boolean targetLoaded = this.isChunkLoadedAt(target.x, target.z);
        if (targetLoaded && this.navigation.moveTo(target.x, target.y, target.z, 0, 1.0D)) {
            return true;
        }
        return this.tryFarRelayMove(target, targetLoaded);
    }

    private boolean isChunkLoadedAt(double x, double z) {
        return this.level().getChunkSource().getChunkNow(
                SectionPos.blockToSectionCoord(Mth.floor(x)),
                SectionPos.blockToSectionCoord(Mth.floor(z))) != null;
    }

    private boolean tryFarRelayMove(Vec3 target, boolean targetLoaded) {
        double dx = target.x - this.getX();
        double dy = target.y - this.getY();
        double dz = target.z - this.getZ();
        double horizontal = Math.hypot(dx, dz);
        if (targetLoaded && horizontal <= RELAY_TRIGGER_DISTANCE) {
            return false;
        }
        if (horizontal < 1.0D) {
            return false;
        }
        for (double step : RELAY_STEPS) {
            if (step >= horizontal) {
                continue;
            }
            double ratio = step / horizontal;
            double rx = this.getX() + dx * ratio;
            double ry = this.getY() + dy * ratio;
            double rz = this.getZ() + dz * ratio;
            if (this.isChunkLoadedAt(rx, rz) && this.navigation.moveTo(rx, ry, rz, 0, 1.0D)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 原版 {@code Path#getEntityPosAtNode} 引导实体走向 {@code BlockPos.containing(target)} 的方块停靠点
     * （X/Z 加 {@code ((int)(bbWidth + 1)) / 2.0}）。到位与进展计量必须对齐同一锚点，
     * 否则数据里的方块角坐标会相对实体真实停靠位置恒偏半格以上。
     */
    private Vec3 navigationAnchor(Vec3 target) {
        double offset = (int) (this.getBbWidth() + 1.0F) * 0.5D;
        return new Vec3(Math.floor(target.x) + offset, target.y, Math.floor(target.z) + offset);
    }

    /** 最终目标的地面/飞行半径不变。也接受一个真实位移横穿该范围的情形。 */
    private boolean passedMoveTarget(Vec3 target, boolean flying, double radius) {
        Vec3 from = this.previousMovementPosition();
        if (from == null) {
            return false;
        }
        Vec3 delta = this.position().subtract(from);
        Vec3 offset = target.subtract(from);
        if (!flying) {
            delta = delta.multiply(1.0D, 0.0D, 1.0D);
            offset = offset.multiply(1.0D, 0.0D, 1.0D);
        }
        double lengthSquared = delta.lengthSqr();
        if (lengthSquared == 0.0D) {
            return false;
        }
        double projection = offset.dot(delta) / lengthSquared;
        return projection > 0.0D && projection < 1.0D
                && offset.subtract(delta.scale(projection)).lengthSqr() <= radius * radius;
    }

    /** 供 {@link NpcAttackGoal} 查询是否被下令攻击。 */
    public boolean isAttackCommandActive() {
        return this.attackCommandActive;
    }

    /** 仅有效攻击命令期间允许被选敌。基类检查无敌标记，NPC 的伤害免疫与索敌分开处理。 */
    @Override
    public boolean canBeSeenAsEnemy() {
        LivingEntity target = getTarget();
        return attackCommandActive && target != null && target.isAlive()
                && EntitySelector.NO_CREATIVE_OR_SPECTATOR.test(target) && canBeSeenByAnyone();
    }

    // 注：原来还有一个供 NpcAttackGoal 调用的 clearAttackCommand()，已删除 ——
    // 它与 stopAttacking() 做的是同一件事，而后者才是"攻击轴的反面"这个对外语义的正名。
    // NpcAttackGoal 现在直接调 stopAttacking()。

    // ===================== GeckoLib =====================

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    /** 攻击动画的 GeckoLib 点播键。 */
    private static final String ATTACK_TRIGGER = "swing";

    // 客户端瞬态。一个播放序号只开始、申报一次。
    private int observedEmoteRevision = -1;
    private int emoteStartTick;
    private boolean emoteReported;
    private boolean emoteDone;

    /**
     * 主控制器在表情与基础姿态之间切换。攻击控制器最后求值，覆盖挥击涉及的骨骼。
     */
    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        final RawAnimation idle = RawAnimation.begin().thenLoop(this.idleAnimationName());
        final RawAnimation walk = RawAnimation.begin().thenLoop(this.walkAnimationName());
        final RawAnimation run = RawAnimation.begin().thenLoop(this.runAnimationName());
        final GlideCycle cycle = this.glideCycle();
        final RawAnimation glide = cycle == null ? null : RawAnimation.begin().thenLoop(cycle.glide());
        final RawAnimation flap = cycle == null ? null : RawAnimation.begin().thenLoop(cycle.flap());
        // 非待机状态各建一条。用 EnumMap 而不是"每个状态一个字段"：
        // 将来加状态时**这里一行都不用改**（见 NpcState 的类注释）。
        final EnumMap<NpcState, RawAnimation> posedAnimations = new EnumMap<>(NpcState.class);
        for (NpcState candidate : NpcState.values()) {
            if (candidate != NpcState.IDLE) {
                posedAnimations.put(candidate, RawAnimation.begin().thenLoop(this.stateAnimationName(candidate)));
            }
        }

        AnimationController.AnimationStateHandler<NpcEntity> mainHandler = state -> {
            NpcEntity npc = state.getAnimatable();
            RawAnimation emote = npc.activeEmoteAnimation(state.getController());
            if (emote != null) {
                npc.glideStartTick = -1;
                return state.setAndContinue(emote);
            }

            // 同一帧直接选回基础姿态，表情到期、停止或缺失时都不留空档。
            state.getController().transitionLength(npc.animationTransitionTicks());
            if (cycle != null && npc.isFlying() && npc.level().isClientSide()
                    && npc.getAttributeValue(Attributes.FLYING_SPEED) > npc.getAttributeBaseValue(Attributes.FLYING_SPEED)) {
                if (npc.glideStartTick < 0) npc.glideStartTick = npc.tickCount;
                int phase = (npc.tickCount - npc.glideStartTick) % (cycle.glideTicks() + cycle.flapTicks());
                boolean beating = phase >= cycle.glideTicks();
                if (EmoteAnimationLookup.find(npc, beating ? cycle.flap() : cycle.glide()) != null) {
                    return state.setAndContinue(beating ? flap : glide);
                }
            } else {
                npc.glideStartTick = -1;
            }
            RawAnimation posed = posedAnimations.get(npc.state());
            if (posed != null) {
                return state.setAndContinue(posed);
            }
            if (!state.isMoving()) {
                return state.setAndContinue(idle);
            }
            boolean speedBoosted = npc.getAttributeValue(Attributes.MOVEMENT_SPEED)
                    > npc.getAttributeBaseValue(Attributes.MOVEMENT_SPEED);
            return state.setAndContinue(speedBoosted ? run : walk);
        };
        if (this.level().isClientSide()) {
            controllers.add(this.createMainController(mainHandler));
        } else {
            controllers.add(new AnimationController<>(this, "main", this.animationTransitionTicks(), mainHandler));
        }

        // 最后注册，挥击才能覆盖前面写入的骨骼。收招也以同帧的基础姿态为目标。
        if (this.level().isClientSide() && this.blendsBackAfterAttack()) {
            controllers.add(this.createBlendedAttackController());
        } else {
            controllers.add(new AnimationController<>(this, "attack", this.animationTransitionTicks(),
                            state -> PlayState.STOP)
                    .triggerableAnim(ATTACK_TRIGGER, RawAnimation.begin().thenPlay(this.attackAnimationName())));
        }
    }

    @OnlyIn(Dist.CLIENT)
    private AnimationController<NpcEntity> createMainController(
            AnimationController.AnimationStateHandler<NpcEntity> handler) {
        return new NpcMainAnimationController(this, "main", this.animationTransitionTicks(), handler);
    }

    @OnlyIn(Dist.CLIENT)
    private AnimationController<NpcEntity> createBlendedAttackController() {
        return new NpcAttackAnimationController(this, ATTACK_TRIGGER, this.attackAnimationName());
    }

    @Nullable
    private RawAnimation activeEmoteAnimation(AnimationController<NpcEntity> controller) {
        String name = this.emote();
        int revision = this.emoteRevision();
        boolean replay = revision != this.observedEmoteRevision;
        if (name.isEmpty() || (!replay && this.emoteDone)) {
            return null;
        }

        Animation animation = EmoteAnimationLookup.find(this, name);
        if (animation == null) {
            return null;
        }

        if (replay) {
            this.observedEmoteRevision = revision;
            this.emoteStartTick = this.tickCount;
            this.emoteReported = false;
            this.emoteDone = false;
            controller.forceAnimationReset();
        }

        int mode = this.emotePlaybackMode();
        if (mode == EMOTE_MODE_FROZEN_FIRST_FRAME) {
            // CG 首帧定格模式：零过渡直达第 0 帧，不上报时长、不触发本地到期。
            controller.transitionLength(0);
            return RawAnimation.begin().thenPlayAndHold(name);
        }
        if (mode == EMOTE_MODE_CG_PLAY_AND_HOLD || mode == EMOTE_MODE_CG_BLENDED_HOLD) {
            // CG 托管模式：按模式选择零过渡或 5 tick 平滑融合，不上报时长、不触发本地到期；
            // 循环资产（如 sit）持续循环，单次资产播完后保持末帧直至下一段 cue 或服务端 clearEmote()。
            controller.transitionLength(mode == EMOTE_MODE_CG_BLENDED_HOLD
                    ? this.animationTransitionTicks() : 0);
            return animation.loopType() == Animation.LoopType.LOOP
                    ? RawAnimation.begin().thenLoop(name)
                    : RawAnimation.begin().thenPlayAndHold(name);
        }

        boolean manualAttack = this.blendsBackAfterAttack() && name.equals(this.attackAnimationName());
        controller.transitionLength(manualAttack
                ? NpcAttackAnimationController.ENTRY_TICKS : this.animationTransitionTicks());
        if (animation.loopType() == Animation.LoopType.LOOP) {
            return RawAnimation.begin().thenLoop(name);
        }

        double playbackTicks = animation.length();
        if (manualAttack) {
            // 手动攻击也要播完整条动画，预留入场过渡和渲染时钟起表的一刻。
            playbackTicks += NpcAttackAnimationController.ENTRY_TICKS + 1;
        }
        if (!this.emoteReported) {
            this.reportEmoteDuration(name, revision, (int) Math.ceil(playbackTicks));
            this.emoteReported = true;
        }

        if (this.tickCount - this.emoteStartTick >= playbackTicks) {
            this.emoteDone = true;
            return null;
        }
        // 在服务端清除或本地到期前持续提供姿态，避免 GeckoLib 先停写骨骼。
        return RawAnimation.begin().thenPlayAndHold(name);
    }

    private void reportEmoteDuration(String name, int revision, int ticks) {
        try {
            PacketDistributor.sendToServer(new NpcEmoteDurationPayload(this.getId(), name, revision, ticks));
        } catch (Throwable t) {
            // 渲染路径只申报一次。申报失败时仍可按本地计时回到基础姿态。
            BeLoongCore.LOGGER.warn(
                    "[BeLoong] failed to report the duration of emote '{}' on {}: {}",
                    name, this.getType(), t.toString());
        }
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.cache;
    }
}
