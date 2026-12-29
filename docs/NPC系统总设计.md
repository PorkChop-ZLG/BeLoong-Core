# NPC 系统总设计

> **现行实现 rev 27 · 2026-12-29**　1.4.1fix 的剧情协议更新至 12。落幕关闭后提示一次，断线或切换维度后补发未显示的提示。详见[设计](plans/2026-12-29-hotfix-cleanup-design.md)及[实施与验收](plans/2026-12-29-hotfix-cleanup-plan.md)。

> **已实装 rev 26 · 2026-12-27**　「末」的私人分身可见性与回收共用序章书签，保留旧终点进度。详见[设计](plans/2026-12-27-npc-legacy-visibility-design.md)及[实施与验收](plans/2026-12-27-npc-legacy-visibility-plan.md)。

> **已实装 rev 25 · 2026-12-26**　序章结算保护 60 秒，死亡复活保护 15 秒，跨维度保留剩余时间。详见[设计](plans/2026-12-26-npc-prologue-protection-design.md)及[实施与验收](plans/2026-12-26-npc-prologue-protection-plan.md)。

> **已实装 rev 23 · 2026-12-26**　龙宫三类商店的 74 件普通商品在结算后开放。木板、铁锭与盾牌收购在结算前开放，提前成交计入教学。详见[设计](plans/2026-12-26-npc-shop-legacy-design.md)及[实施与验收](plans/2026-12-26-npc-shop-legacy-plan.md)。

> **已实装 rev 20 · 2026-12-26**　核心 1.1.8 客户端热修复。序章开场改为六屏字幕和本地音效，详见[设计](plans/2026-12-26-npc-opening-audio-design.md)及[实施与验收](plans/2026-12-26-npc-opening-audio-plan.md)。

> **已实装 rev 19 · 2026-12-25**　核心 1.1.8 同版本更新。统一 NPC 对话施法保护，化龙后一次交谈衔接飞行教学。沿用[序章分幕时间表](plans/2026-12-25-npc-prologue-time-design.md)和 rev 17 个人分身回收规则。

> **已实装 rev 15 · 2026-12-25**　[序章体验打磨](plans/2026-12-25-npc-prologue-polish-design.md) · [实施](plans/2026-12-25-npc-prologue-polish-plan.md) · [验收](plans/2026-12-25-npc-prologue-polish-acceptance.md)。作者已走通 1.1.5。1.1.6 作者新档反馈见 rev 16。

> **历史 rev 12 · 2026-12-24，作者已验收**　[序章与通用教学设计](plans/2026-12-24-npc-prologue-tutorial-design.md) · [技术实施计划](plans/2026-12-24-npc-prologue-tutorial-plan.md) · [验收清单](plans/2026-12-24-npc-prologue-tutorial-acceptance.md)。覆盖新档苏醒至演武场留驻。

> **现行状态**：序章、超时重开与自动注视以文末修订为准。开播前的输入规则见 rev 2，对话、剧情结算、CG 并发和移动见 rev 3，路线失败和地面路点高度见 rev 4。统一剧本见 rev 5，重载、交谈和恢复见 rev 6。序章演出与交谈行为见 rev 8。末的立绘接入见 rev 9，现行 1024 出图规格见 rev 10。[剧情时间与对话协议 6](plans/2026-12-23-npc-story-time-design.md)见 rev 11。

> 状态：**现行实现**（基于 `5cf140e`「撤销 RandomLookAroundGoal —— 回到默认不转动」。
> 含通用 NPC 基类、地黄龙 NPC、服务端权威的简易 NPC 对话系统、NPC 调试命令）
> 覆盖范围：`NpcEntity` 通用基类、`DihuangLoongEntity` 与它的资产/渲染、`dialogue` 包与
> `NpcDialogueScreen`、`/beloong npc` 调试命令、`[npc_dialogue]` 配置
> 本文取代此前所有分散的 NPC 相关设计/计划文档（见文末「历史文档与处置状态」）
>
> **三条总目的**（§1.1）：
> ① NPC 尽量**用原版生物的机制**——移动刻度、身朝、持久性全部交回原版，只有原版确实没有的才自研；
> ② 默认**站桩**——不自主游走、不自主转身；走路与攻击只作为**能力**，由外部驱动；
> ③ 对话数据**服务端权威**——放在 `data/` 树，由服务端加载与判定，随数据包可覆写。
>
> **实机验收**：2026-09-25 全部通过。含移速（略慢于走路玩家）、walk/run 动画、站桩不自主转身、
> 玩家靠近时"先扭头、后转身"、地黄龙无陷地/悬空偏移。
>
> **本文以源码为准**：与任何历史文档冲突时，一律以本文件 + 当前源码为准。
> 每条结论都可回溯到类注释或原版源码行号——本项目的约定是"结论要带证据"。

---

## 一、设计目标

NPC 系统是「化龍」整合包的**演出与交互载体**：整合包需要一个能摆在场景里、会被玩家撞见、
能说话、能在脚本/命令驱动下走位与出手的角色，而不是又一类会自己乱跑的战斗怪物。

### 1.1 三条总目的

本文其余部分全部由下面三条总目的推导而来。任何与之冲突的既有设计都应视为需要修正。

**目的 1 —— 尽量用原版生物的机制。**

"又写了一套 AI" 是这个系统最容易犯的错。原版的 `GoalSelector`、`BodyRotationControl`、
`PathNavigation`、`LookControl` 已经处理好了转向平滑、卡位检测、动画速度等大量细节；
自研的替代品只会更差。因此**每一项机制都先问"原版有没有"**，只有三类东西原版确实没有，
才允许自研（§1.3）。

这条目的的直接产物是 §3.4 的"身朝"一节：
「玩家靠近时面朝玩家」以及玩家最直观感受到的"先扭头、后转身"**不是我们写的**，
而是 `LookAtPlayerGoal` + 原版 `BodyRotationControl` 的默认结果 —— 前提是**不插手**。

**目的 2 —— 默认站桩。**

整合包里的 NPC 是布景与剧情的载体，不是野生动物。默认状态下它应当：
不游走、不索敌、不自主转身，只站在原地做待机动画。走路（`walkTo`）与攻击（`attack`）
是**能力**，默认**没有任何调用方**。

反面教训：本系统一度注册了原版被动生物的标准项 `RandomLookAroundGoal`。它表面上"只动头、
不产生位移"，但站桩时原版 `BodyRotationControl` 会把**身体拖向头**（§3.4）——
净效果是 NPC 自主间歇性转身，与目的 2 直接冲突。实机验证后由用户裁定移除。

**目的 3 —— 对话数据服务端权威。**

对话内容必须能被数据包覆写（整合包作者改剧情不该改代码），而"该让玩家看到哪一条"
（将来按原版进度判据筛选）只能由服务端决定。因此数据放在 `data/` 树、由服务端加载、
在服务端受理右键、按需把**那一条**下发给该玩家。客户端不持有全表。

> **首版是纯客户端的**（数据在 `assets/`、判定在客户端、零网络包），当时的取舍前提是
> "v1 的对话没有任何副作用"。引入"按进度筛选内容"的需求后这个前提被推翻，
> 于是整体反转。详见 §5 与决策记录。

### 1.2 职责边界

| 事项 | 归属 |
|---|---|
| NPC 实体的 AI、语义、动画状态机 | **本模组**（`NpcEntity`） |
| NPC 的资产、模型、贴图、渲染 | **本模组**（子类 + `client/`） |
| 对话数据的**加载、判定、下发** | **本模组**（服务端） |
| 对话界面的**渲染与输入** | **本模组**（`NpcDialogueScreen`） |
| 对话**文案** | 整合包 / 数据包（`lang` 与 `npc_dialogue/*.json`） |
| 剧情分支、任务状态机、好感度 | **不由本模组负责**（见 §10.3） |
| NPC 的"什么时候走到哪、什么时候说什么" | 外部（命令、将来的脚本/对话条件） |

### 1.3 明确不做的三件事，以及必须自研的三件事

**不自研**（原版已有，且在 §3 中逐条给出原版出处）：

- 移动刻度与卡位检测 → `PathNavigation` / `Mob#setSpeed`；
- 头身转向的分离与收敛 → `LookControl` + `BodyRotationControl`；
- 持久性（不消失）→ `Mob#requiresCustomPersistence()` 官方钩子；
- 目标选择与 Flag 仲裁 → `GoalSelector`；
- 漂浮/避水 → `FloatGoal`。

**必须自研的三件事**（原版确实没有）：

1. **绝对无敌** —— 原版 `Entity#isInvulnerableTo` 在无敌判断里**显式放行创造模式玩家**
   （`Entity.java:2681-2686` 的 `&& !source.isCreativePlayer()`），即"创造玩家能打无敌实体"
   是**有意设计**；而本 NPC 要的是连创造也打不动。
2. **命令式 API** —— 原版没有"默认关闭、由外部下令才启动"的移动/攻击接口。
   `MeleeAttackGoal` 直注册的话，任何来源给实体设了 `target` 就会开打。
3. **GeckoLib 离散动画** —— 原版 `AnimationState` 是程序化摆动的，无法播基岩版模型动画。

---

## 二、系统构成

### 2.1 三块

| 块 | 内容 | 端 |
|---|---|---|
| **通用 NPC 基类** | `NpcEntity`（抽象）：AI、语义、动画、外部 API | 双端 |
| **具体 NPC** | `DihuangLoongEntity` + 资产 + 渲染器 | 双端 |
| **对话系统** | `dialogue/` 包（服务端）+ `NpcDialogueScreen`（客户端） | 服务端权威 |
| **调试命令** | `/beloong npc walk\|attack\|stop` | 服务端 |

### 2.2 双端职责表

| 环节 | 服务端 | 客户端 |
|---|---|---|
| 对话数据加载 | ✅ `AddReloadListenerEvent` | ❌ 不加载 |
| 右键受理与触发判定 | ✅ `NpcDialogueHandler` | ❌ 只发原版交互包 |
| 对话内容获取 | ✅ 查表 | ❌ 等包 |
| 界面渲染 / 输入 | ❌ | ✅ `NpcDialogueScreen` |
| 动画状态机 | 驱动属性/移动 | ✅ GeckoLib 渲染期求值 |
| 身朝（`yBodyRot`） | 算，但**不下发** | 自己用同一套原版逻辑算（§3.4） |
| 外部 API（`walkTo`/`attack`） | ✅ 只在服务端生效 | ❌ 直接 return |

### 2.3 包结构

```
com.zonlong.beloong
├── entity
│   ├── NpcEntity.java            通用 NPC 基类（抽象）
│   ├── DihuangLoongEntity.java   地黄龙
│   └── ai/NpcAttackGoal.java     命令式攻击 goal
├── dialogue
│   ├── NpcDialogueEntry.java     数据定义 + Codec
│   ├── NpcDialogueLoader.java    服务端加载器（SimpleJsonResourceReloadListener）
│   ├── NpcDialogueHandler.java   服务端右键受理
│   └── NpcDialogueOpenPayload.java  服务端 → 玩家 的下发包
├── client
│   ├── DihuangLoongRenderer.java
│   ├── model/DihuangLoongModel.java
│   ├── NpcDialogueScreen.java    对话界面（状态机）
│   └── NpcDialogueOptionButton.java
├── command/NpcCommand.java
└── registry/{ModEntities, ModAttributes}
```

---

## 三、通用 NPC 基类 `NpcEntity`

`src/main/java/com/zonlong/beloong/entity/NpcEntity.java`，373 行，
`public abstract class NpcEntity extends PathfinderMob implements GeoEntity`。

### 3.1 定位

整个类只回答一个问题：**"一个整合包用的站桩 NPC 应该具备哪些定义性特征、哪些可覆写的默认值？"**
子类只回答"**我是什么**"：实体类型绑定、碰撞箱、渲染器与模型、属性起点。

选 `PathfinderMob`（而非 `Mob`）是因为要白拿原版寻路——`walkTo` 直接委托 `getNavigation()`，
不需要自研移动。

### 3.2 定义性语义

三条，全部写成**覆写方法**而不是构造函数里的 `setXxx`：

| 语义 | 实现 | 原版依据 / 先例 |
|---|---|---|
| **无敌** | `isInvulnerableTo(source)` 只放行 `BYPASSES_INVULNERABILITY` | `LivingEntity#hurt` 的第一道闸门（`LivingEntity.java:1084`） |
| **不可推动** | `isPushable()` 恒 `false` | `Warden:555`、`Bat:85`、`Parrot:392` |
| **永不消失** | `requiresCustomPersistence()` 恒 `true` | `Mob.java:736`，先例 `AbstractFish:45`、`Axolotl:423`、`Raider:248`、`EnderMan:434` |

**为什么必须是覆写方法**：`/summon` 与刷怪蛋的流程是"先 `create()`（构造函数在此运行）
再 `load(标签)`"，而 `load()` 会把 `Invulnerable`（`Entity.java:1759`）、
`PersistenceRequired`（`Mob.java:437`）从标签读回，**标签里没有对应键时就覆盖成 false**。
首版地黄龙因此出现过"召唤出来能被打"的 bug。

构造函数里仍然 `setInvulnerable(true)` + `setPersistenceRequired()`，
但那只是让**字段本身**与保存出的 NBT 一致；语义由覆写保证。

**放行 `BYPASSES_INVULNERABILITY` 是刻意的**：该标签只含 `minecraft:out_of_world` 与
`minecraft:generic_kill`，即 `/kill` 与虚空仍然能移除它——留一条管理后路，
否则一个摆错位置的 NPC 将永久占据区块。

### 3.3 基础 AI：三个 goal，全是原版

```java
registerGoals() {
    addGoal(0, new FloatGoal(this));                                  // 原版
    addGoal(3, new NpcAttackGoal(this, 1.0D, true));                  // 唯一自研，且被命令把关
    addGoal(5, new LookAtPlayerGoal(this, Player.class, 8.0F, 1.0F)); // 原版
}
```

**优先级 3 < 5 不是随意排的**：`GoalSelector` 用 `lockedFlags` 仲裁——低优先级 goal
只要与正在运行的高优先级 goal 有 `Flag` 交集就**无法启动**。
`NpcAttackGoal`（`MeleeAttackGoal` 子类）构造器里
`setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK))`，而 `LookAtPlayerGoal` 占 `LOOK`。
若攻击 goal 优先级更低，"玩家在跟随距离内"时它会被 look goal **永久挡死** ⇒
永远打不到人，且不报任何错。

**`probability` 给 1.0**：原版默认 0.02 会让 NPC 平均 2.5 秒才看玩家一眼。
`lookTime` 40~80 tick 一轮、到期立刻重启 ⇒ 实际表现为持续跟随。

**刻意没有的两个 goal**：

- **没有 `RandomLookAroundGoal`**（原版被动生物的标准项，加过又移除 —— 见 §1.1 目的 2）；
- **没有"把身体转向玩家"的自研 goal** —— 原版 `BodyRotationControl` 已经免费提供了，
  再加一个反而会破坏它（见 §3.4 与决策记录中的两处教训）。

> **将来若要"站着四处张望"，先想清楚要不要连身体一起转。**
> 只转头而不动身体做不到，除非覆写 `createBodyControl()`（与目的 1 相悖）。

### 3.4 身朝：头带身体（本系统最容易踩的地方）

**现状：本类完全不碰身朝，一行相关代码都没有。** 「玩家靠近时面朝玩家」与
"先扭头、后转身"全部由原版机制产生。

完整链条：

1. **头** —— `LookAtPlayerGoal` → `LookControl`，以 `getHeadRotSpeed()`（`Mob` 默认 10°/tick）
   把头（`yHeadRot`）转向玩家。**站桩时头不受"不得偏离身体"的夹取**：
   `LookControl#clampHeadRotationToBody` 只在**有寻路时**生效，所以头能先转过去、
   领先身体最多 `getMaxHeadYRot()`（默认 75°）。
2. **身体** —— `Mob#tickHeadTurn`（`Mob.java:377-381`，覆写但**不调 super**）→
   `BodyRotationControl#clientTick()`：
   - 站桩：头相对"上次稳定位置"转过 >15° 就把身体夹到**离头不超过 75°** ⇒
     身体稳定地滞后头，这就是"头先转"；
   - 头停下约 11 tick 后，`rotateHeadTowardsFront` 的允许量**递减到 0**，
     身体被**逐步收到与头完全对齐** ⇒ "身体随后跟上"，最终整体面向玩家；
   - 移动：`yBodyRot = yRot`，贴行进方向。
3. **同步** —— `yBodyRot` **不参与网络同步**（只同步 `yRot`/`yHeadRot`），
   客户端的身朝是它自己用同一套 `BodyRotationControl` 算出来的。

> ⚠️ **绝对不要覆写 `tickHeadTurn`。** 本类干过，代价很大：
> 无论改成"身体以 0.3 插值追 `yRot`"还是"追 `yHeadRot`"，都会把上面那套 75° 滞后关系
> 一起废掉 —— 头与身体的相对角变得很小或恒为 0，而**头部 Molang（`query.head_yaw`）
> 吃的正是这个相对角**，于是症状是"不扭脖子、头身一体转"。
>
> 曾经还犯过第二个错：在基类注册里同时保留 `LookAtPlayerGoal` 和一个自研的转向 goal，
> 两者都以 10°/tick 把**头**转向同一个目标 ⇒ 相对角恒 ≈ 0 ⇒ 同样"没有头部动画"。
> 教训：**同一个自由度上不要放两个等速的驱动者。**

**如果将来确实需要定制身朝**，正统扩展点是覆写 `Mob#createBodyControl()`
返回 `BodyRotationControl` 的子类（原版自己在用：`Phantom:63`、`Armadillo:392`、
`Camel:635`、`Shulker:146`），而不是 `tickHeadTurn`。

### 3.5 移动速度：为什么是 0.3

`MOVEMENT_SPEED = 0.3` 是**原版刻度的值**，与原版生物可直接比较
（僵尸 0.23、铁傀儡 0.25、村民 0.5）。

它与玩家的关系**不是线性的**：

```
生物位移 ∝ (导航档位 × 属性)²        // Mob#setSpeed 会把速度值同时写进 zza（Mob.java:557-560）
玩家位移 ∝  属性 × 输入幅度(1.0)     // Player 不是 Mob 的子类，zza 来自键盘
⇒ 位移比 = (档位 × 属性)² / 0.1      // 0.1 = 玩家默认移速属性（Player.java:231）
⇒ 档位 1.0、属性 0.3 时 = 0.3² / 0.1 = 0.9   // 约为走路玩家的九成，略慢
```

**想要与玩家同速就把属性改成 `√0.1 ≈ 0.3162`；想更慢就继续减小。**
比值恒等于 `属性² / 0.1`，只需改这一个数。

原版自己也承认这个平方：`PathNavigation#doStuckDetection:312` 估算预期位移时
显式平方了速度。

`walkTo` 的档位固定给原版惯例的 `1.0`（= 该生物的基础速度）。原版 goal 也是这么用的：
`MeleeAttackGoal` 给 1.0、`FollowParentGoal`/`TemptGoal` 给 1.25、`PanicGoal` 给 2.0。

> **不需要"移速补偿""自定义加速度"之类的自研机制。** 首版曾把移速设成 0.1 并试图用
> `1/√attr` 之类的系数补偿，结果是走得像蜗牛；改回原版刻度后一切正常。

### 3.6 动画：基础姿态、表情与挥击

| 顺序 | 控制器 | 播放规则 |
|---|---|---|
| ① | `main` | 优先选择当前表情。表情结束、停止或缺失时，同一帧选回基础动作。飞行状态播 `fly`，地面状态按下表选动画。 |
| ② | `attack` | 按原版挥手事件播放挥击。末与白龙共用带收招过渡的控制器，单次挥击动画为 0.8 秒，播完后混回当前基础姿态。 |

需要坐姿的载具乘客以 `sit` 为基础动画。下车后恢复原来的地面或飞行模式。乘坐关系由原版同步，`sit` 由乘坐关系决定。
飞行沿用原版导航和升降逻辑，空中水平输入产生的加速度放大 4.2 倍。

GeckoLib 按注册顺序写入骨骼，因此 `attack` 写入的通道覆盖 `main`。普通表情与基础动作共用 `main`，同名重播也会重新起播。

表情名和播放序号会同步给客户端。客户端按播放序号申报一次时长，服务端校验序号后按 `emoteSetAt + 时长` 安排清除。重新追踪实体时，同一轮申报使用同一个到期时刻。过场期间仍按过场控制的规则延期清除。循环表情（例如 `sit`、`dance`）持续播放，直到收到停止或更换指令。

**`main` 的 IDLE 三选一**：

| 条件 | 动画 |
|---|---|
| `!state.isMoving()` | `idle` |
| `getAttributeValue(MOVEMENT_SPEED) > getAttributeBaseValue(MOVEMENT_SPEED)` | `run` |
| 其余 | `walk` |

**挥砍瞬发**：覆写 `LivingEntity#swing(InteractionHand)` —— 原版唯一的挥砍事件
（`MeleeAttackGoal.java:153` 服务端调、`ClientPacketListener#handleAnimate` 客户端调，
包由 `LivingEntity.java:1868-1875` 广播）⇒ **零新增同步字段**。服务端顺带清表情，
客户端预检资产里有没有这条动画，再 `tryTriggerAnimation`。

**表情与状态不是正交的**：`state` / `move` / `attack` / `reset` **都会清掉表情**
（用户 2026-09-29 裁定，理由：表情整层盖住状态动画，分不清指令是否生效）。
完整设计见 `docs/plans/2026-09-29-npc-emote-system-design.md`。

**「跑」不是一种状态，而是「有额外移速加成」的表现**（用户裁定）。
判据是**属性值 > 基础值**：

- 迅捷效果就是往这个属性挂修饰符（`MobEffect#addAttributeModifiers:166-174`）；
- 属性值会同步给客户端（`ClientboundUpdateAttributesPacket`）；
- ⇒ **效果一生效自动切 run、一结束自动回 walk**，不需要状态机、也不需要网络包。

口径是"**任何**额外移速加成"（迅捷 / 信标 / 食物 / 其它模组的 modifier 都算），不只迅捷。
本模组**不自己实现任何加速来源**。

**移动判据用 GeckoLib 的 `isMoving()`**（`AnimationState#isMoving`：横向速度 ≥ 0.015/tick
且 `walkAnimation.speed() != 0`，`GeoEntityRenderer.java:266-268`）。它要求实体**真的在位移**
——所以"原地转身/扭头"不算移动，仍播 idle。

`RawAnimation` **刻意在 `registerControllers` 里构建而不在构造函数里**：动画名来自**可覆写**
方法（`idleAnimationName()` 等），构造函数里调虚方法会踩"子类字段尚未初始化"的经典坑。
而 `registerControllers` 由 `AnimatableManager` **惰性**调用，那时子类早已构造完。

### 3.7 外部驱动 API

```java
// 四条指令轴（各由指令面暴露，见 §六）—— 名字即语义，反面成对
public final void setState(NpcState next)          // 状态：IDLE / FLYING（**落盘**）
public void moveTo(Vec3 pos)                       // 移动：走到目标点（档位 1.0）
public void stopMoving()                           // 移动的反面
public void attack(@Nullable LivingEntity target)  // 攻击：下令攻击；null = 取消
public void stopAttacking()                        // 攻击的反面
public void setEmote(String animationName)         // 表情：播一条动画（**不落盘**）
public void clearEmote()                           // 表情的反面
public void resetToDefault()                       // 全清：状态→IDLE + 无移动 + 无攻击 + 无表情

// 查询
public NpcState state()      public boolean isFlying()      public boolean isAttackCommandActive()
public String emote()
```

**服务端权威**：`setState()` / `setEmote()` 在 `level().isClientSide()` 时直接 return；
而 `state()` 与 `emote()` **双端可读** —— 客户端动画谓词要用它们。

**清表情是刻意的例外**（2026-09-29 用户裁定）：`state` / `move` / `attack` / `reset` **都会清掉表情**；
且 `setState()` 里那句在**幂等判断之前** ⇒ **重复下发同一状态也会清**。
`stopMoving()`（`stop` 指令）**不清** —— 它只是 `move` 的反面。

**攻击指令的失效兜底**在 `customServerAiStep()`：

目标死亡、或目标变成创造/旁观玩家时 `MeleeAttackGoal.canUse()` 返回 false，
但若该 goal **从未启动过**，它的 `stop()` 就不会被调用 ⇒ `attackCommandActive` 与
`getTarget()` 会一直挂着（实体永久保留一个已死的目标，攻击 goal 还会每 20 tick 白轮询一次）。
`customServerAiStep` 用与 `canUse()` 一致的排除条件（`EntitySelector.NO_CREATIVE_OR_SPECTATOR`）
把这种残留清掉。

> `NpcAttackGoal` 的 `stop()` 里也会调 `clearAttackCommand()`。
> 两处并存不是冗余：`stop()` 只在"启动过"时被调用，`customServerAiStep` 兜的是"从未启动"。


#### 3.7.1 路线层（NPC 自动寻路，2026-09-30 新增）

在"移动指令层"（`moveTo` / `stopMoving`）之上再加一层**任务状态**，让 NPC 能沿一条数据驱动的路线一直走：

- **数据**：`data/beloong/beloong/npc_route/<名>.json`（`dimension` + `waypoints [[x,y,z]…]` + 可选 `arrival_radius`）。
  ⚠️ **相邻路点距离必须 ≤ 寻路探索半径**（`Attributes.FOLLOW_RANGE`，默认 16）—— 超了不会报错，
  只在复杂地形上反复寻路失败（`docs/plans/2026-09-30-npc-route-system-design.md` §2.1）。
- **状态**：NBT 两键 `BeloongRoute` + `BeloongRouteIndex` ⇒ **"只有一个路线"由"只有一个键"结构性保证**。
- **驱动**：`NpcRouteGoal`（**只占 `Goal.Flag.MOVE`**、优先级 4）只把"当前路点"交给 `moveTarget`；
  寻路仍由既有 `tickMoveCommand()` 每 20 tick 续 —— **寻路一行未新写**。
  攻击让位（与占 `MOVE` 的攻击 goal 天然互斥）、维度挂起、抵达停止**全部由原版 `lockedFlags` 仲裁免费给出**。
- **指派**：ChatBox 最后一颗选项的 `click` 调 `/beloong route <名>`（以玩家身份）⇒ 目标由
  "该玩家最近对话过的 NPC"映射决定；手工/验收用 `/beloong npc <targets> route <名>`。
- **契约**：`stop` 与 `reset` **取消**路线（不是暂停）；`attack` **不清**路线；路线上 `move` 指令无效（刻意）。
- **可选终点表情**：路线 JSON 可带 `end_emote`（如 `"sit"`），走到终点后播放；省略即不播。播放刻意推迟到**移动层真的停下之后**（两层抵达半径不同，宽的那个先触发）。
- ⚠️ **两条做不到的事**（详见设计文档 C12）：服务端**无法感知 CG** ⇒ 无法"让位给 CG"，只能靠内容顺序；
  CG 相机轨迹触发即烘死 ⇒ **"边走边演"不成立**。


#### 3.7.2 对话界面与文案约定（2026-10-01）

- **玩家可点击的回复/选项默认金色 `§e`**（用户约定）：这是"此处可点"的视觉提示。
  包括我们自己的回复选项与 ChatBox 的选项；**离开/Leave** 这类界面性按钮**不**上金色。
- ⚠️ **只能用 `§`，不能用 `&`**：ChatBox 源码里**没有** `&`→`§` 的转换（它自己的语言文件用的就是
  `§1彩§2色…`），而我们 NPC 对话的回复是原版 `Component` 渲染 —— 两处都不认 `&`
  ⇒ 写成 `&e` 只会**字面显示 "&e"**。
- **ChatBox 主题版式**（`data/beloong/chatbox/theme/minimal.json`）：

- ⚠️ **坐标/尺寸都是"屏幕高度的百分比"，不是像素或 GUI 单位**：`dialogBox.height: 34` 表示屏幕高的 34%，
  `option.y` / `option.height` 同理。（我第一版按 GUI 单位推算过，是错的。）
- `dialogBox` 是 `alignY: "bottom"`（贴屏幕底）⇒ `height` 同时决定**上沿位置**（上沿 = 距底 height%）。
  底层纹理 `default_dialog_box.png` 原始 **1890×315（≈6:1）**，用 100×40 这种比例本就在纵向拉伸。
- `option` 的 `alignY` 决定锚点方向：`"top"` ⇒ 从**屏幕上方**往下数 `y`%；`"bottom"` ⇒ 从**屏幕下方**往上数
  （多选项由该处**向上叠**，`ChatOption.java:110-113`）。**`y` 与 `dialogBox.height` 之间没有必然关系** ——
  这组数值是用户 `72165e1` 看着画面亲自调定的（2026-10-01），**不要再从注释或文档反推它们**；
  哪一天觉得不好看了，改数据即可（`/reload` 后重开对话生效）。
### 3.8 可覆写的默认值

| 方法 | 默认 | 说明 |
|---|---|---|
| `idleAnimationName()` | `"idle"` | 子类资产里叫别的名字就覆写 |
| `walkAnimationName()` | `"walk"` | |
| `runAnimationName()` | `"run"` | 只在有额外移速加成时移动才播 |
| `flyAnimationName()` | `"fly"` | `FLYING` 状态播它 |
| `attackAnimationName()` | `"attack"` | 每次挥砍播一遍；**资产里没有就不播**（客户端预检） |
| `stateAnimationName(NpcState)` | 见 §3.6 | 上述各项的汇总口；一般不必覆写 |
| `animationTransitionTicks()` | `5` | 0 = 硬切 |
| `facePlayerDistance()` | `8.0F` | `LookAtPlayerGoal` 的跟随距离；`protected` |
| `createNpcAttributes()` | 见 §3.9 | `static`，子类用它作起点追加/覆盖 |

> `facePlayerDistance()` 曾经是 `public`（因为当时有一个在 `entity.ai` 包的自研 goal 要读它）。
> 那个 goal 已删除，现在只有本类自己用，因此收回 `protected` —— **对外接口越小越好**。

### 3.9 属性表

```java
PathfinderMob.createMobAttributes()
    .add(MAX_HEALTH,           1000.0D)   // 演出用，不该被随手打死
    .add(KNOCKBACK_RESISTANCE,    1.0D)   // 与 isPushable()=false 配套
    .add(ATTACK_DAMAGE,         100.0D)
    .add(MOVEMENT_SPEED,          0.3D)   // §3.5
```

**`ATTACK_DAMAGE` 必须显式 `add`**：`createMobAttributes()` 只含
MAX_HEALTH / KNOCKBACK_RESISTANCE / MOVEMENT_SPEED / ARMOR / ARMOR_TOUGHNESS，
没有攻击力（原版要 `Monster.createMonsterAttributes()` 才加）。
伤害由 `Mob#doHurtTarget` 读 `ATTACK_DAMAGE` 得出。

**全部可覆写**：子类在自己的 `createAttributes()` 里以 `createNpcAttributes()` 为起点
改任意一项即可。

---

### 3.10 实体标签 `beloong:npcs`（新增 NPC 必须手动登记）

> **注册新的 NPC 实体后，必须把 NPC 实体手动添加到 `beloong:npcs` 标签中，不提供代码自动生成。**

- 标签文件：`data/beloong/tags/entity_type/npcs.json`（`"replace": false`，允许别人继续往里加）。
  当前成员：`beloong:dihuang_loong`、`beloong:mo`、`beloong:white_dragon`。
- **为什么不自动生成**：本模组不引入任何 datagen 流程（现有数据文件全是手写并纳入版本管理的），
  自动生成会带进一套构建期依赖与"生成物是否要提交"的问题；而 NPC 实体屈指可数、变更极少，
- **这个标签被谁用**：
  - `data/c/tags/entity_type/capturing_not_supported.json`
  - `data/c/tags/entity_type/teleporting_not_supported.json`
  —— 两份都只写 `{"replace": false, "values": ["#beloong:npcs"]}`，即把全部 NPC 声明为
  "**不可被抓取**（不能被装进生物罐之类）"与"**不可被传送**"，供其它模组查询（见下）。
- ⚠️ **`replace` 必须是 `false`**：`TagLoader.java:53-54` 里 `if (tagfile.replace())` 会把
  **所有来源**（NeoForge 自己 + 其它模组 + 数据包）已贡献的条目**整个丢弃**。写 `true` 会静默
  清掉别人的条目，属于"看起来没错、实际破坏兼容"的写法。
- ⚠️ **这两个 `c:` 标签是"对外声明"，不是我们自己的行为开关**：原版与 NeoForge 代码里
  **没有任何一处读它们**（实证：全库只在标签生成器、语言文件、弃用警告表里出现），
  真正据此行动的是**别的模组**（抓取类/传送类模组应当查询它们，见 NeoForge
  `net/neoforged/neoforge/common/Tags.java:293-305` 的 javadoc）。所以：**加不加它们，
  本模组的 `/tp`、`/beloong route` 行为都不会变**；它防的是"别的模组把 NPC 抓走/传走"。

## 四、地黄龙 NPC

`DihuangLoongEntity` 目前**不到 50 行**：一个构造函数 + 一个 `createAttributes()`（直接转发基类）。
这就是 §3.1 想要的形态——"子类只回答我是什么"。

### 4.1 资产

| 文件 | 大小 | 内容 |
|---|---|---|
| `assets/beloong/geo/dihuang_loong.geo.json` | 196 KB | 145 骨骼、340 立方体；两个根骨骼 `Magic` / `Dragon`；`identifier` 为 `geometry.unknown` |
| `assets/beloong/animations/dihuang_loong.animation.json` | 58 KB | 7 个动画（`idle`/`fly`/`walk`/`run`/`sit`/`dance`/`attack`） |
| `assets/beloong/textures/entity/dihuang_loong.png` | 153 KB | **512×512**（📌 2026-09-29 更正：本文曾写 256×256） |

**`idle`（32 骨骼 / 4.75s）与 `walk`（63 骨骼 / 1.375s）骨骼覆盖 0 缺失。**
`run`（77 骨骼 / 1s）引用了 3 根本模型没有的骨骼（`Drip1-3`）——GeckoLib 对缺失骨骼是
**优雅忽略**，只是观感略有缺失、不会崩。

### 4.2 渲染与头部跟随

`DihuangLoongRenderer extends GeoEntityRenderer`，**最小实现**：不缩放、不偏移。

`DihuangLoongModel` 做三件事：

1. 声明三条资源路径（geo / animation / texture）；
2. 提取模型自身的 `renderLayers` 与 root 骨骼；
3. 在 `applyMolangQueries` 里注册两个全局 Molang 变量供动画资产使用。

| Molang 变量 | 值 | 说明 |
|---|---|---|
| `query.head_yaw` | `wrapDegrees(rotLerp(yHeadRot) - rotLerp(yBodyRot)) * (-1)` | **相对角**（头 − 身），不是绝对角 |
| `query.head_pitch` | `lerp(xRot)` | 俯仰，绝对角 |

**为什么是相对角**：模型里头的骨骼挂在身体骨骼之下，父骨骼已经把身体朝向带进去了，
子骨骼只需要再转"头相对身体的差"。

**`HEAD_YAW_SIGN = -1.0F`**：Molang 的旋转正方向与 yaw 的增减方向相反，
不加这个符号会得到**左右反了**的头（上下正常，因为 pitch 的符号恰好一致）。
这是实机发现的 bug，修复方式就是这一个常量。

**为什么用 `applyMolangQueries` 而不是在渲染器里手动改骨骼**：这样动画资产自己决定
哪根骨骼吃哪个变量，本模组不需要知道模型内部的骨骼命名与层级。

> 关于 §3.4：`query.head_yaw` 吃的是 `yHeadRot - yBodyRot`，
> **这就是"绝不能覆写 `tickHeadTurn`"的最终原因**——那个相对角是头部动画的唯一输入。

### 4.3 注册点

| 位置 | 内容 |
|---|---|
| `registry/ModEntities` | `beloong:dihuang_loong`，`MobCategory.MISC`，`sized(1.5F, 2.5F)`，`clientTrackingRange(10)`，`fireImmune()` |
| `registry/ModAttributes` | `EntityAttributeCreationEvent` → `DihuangLoongEntity.createAttributes().build()` |
| `BeLoongCoreClient` | 注册 `DihuangLoongRenderer` |

**`MobCategory.MISC`**（= `("misc", -1, true, true, 128)`）而非 `CREATURE`/`MONSTER`：
**不占刷怪上限**且持久。它是布景，不该和玩家的刷怪塔抢名额。

**碰撞箱 1.5×2.5 取的是"身体主体段"**：模型约 9 格长（含长尾），
而 Minecraft 的碰撞箱是轴对齐方块，不可能贴合整条龙。

**刻意不做刷怪蛋、不注册自然生成** —— 只用 `/summon` 或结构放置。
一个能自己刷出来的演出 NPC 会污染整合包的野外体验。

---

## 五、简易 NPC 对话系统

### 5.1 定位与三条简化前提

**"简易"是刻意的**。本系统只服务一个场景：整合包作者想让某个实体说几句话。
它**不是**对话引擎。

三条简化前提：

1. **一个实体类型一段对话** —— 同类型实体共享同一段，不做 per-entity 状态；
2. **一维页列表** —— 线性播放完即弹选项，**不做对话树**（没有分支、没有条件、没有回跳）；
3. **数据随模组 jar / 数据包分发** —— 不做游戏内编辑器。

换来的是：数据格式只有 4 个字段、加载器 127 行、没有客户端缓存、没有登录同步。

> **需要剧情分支时应换用第三方对话框模组**（如 MCA Conversations），
> 本系统为其让路的机制见 §5.7 与 §10.3。

### 5.2 数据格式

`data/beloong/beloong/npc_dialogue/<任意名>.json`：

> ⚠️ 下面是一份**格式示意**：曾作为示例数据的 `iron_golem.json` 已于 2026-10-01 按用户要求删除
> （连同它的 3 个语言键）。格式说明与 `trigger` 的语义仍然有效；当前实际的对话数据是
> `data/beloong/beloong/npc_dialogue/mo.json`。

```json
{
  "entity": "minecraft:iron_golem",
  "trigger": "empty_hand",
  "name": "beloong.dialogue.iron_golem.name",
  "pages": [
    { "text": "beloong.dialogue.iron_golem.p1", "sound": "beloong:dialogue.iron_golem.1" },
    { "text": "beloong.dialogue.iron_golem.p2" }
  ]
}
```

| 字段 | 必需 | 缺省 | 说明 |
|---|---|---|---|
| `entity` | ✅ | — | 绑定的实体类型；未知 ID → **该文件整体丢弃并报错** |
| `trigger` | ❌ | `empty_hand` | `empty_hand` \| `any`；未知取值 → 报错（不静默回退） |
| `name` | ❌ | 用实体自身显示名 | 说话人名字的**翻译键** |
| `pages[].text` | ✅ | — | 页文本的**翻译键**；值内可用 `\n` 分行、`§` 颜色代码 |
| `pages[].sound` | ❌ | 无 | 预留的声音事件 ID。**当前只解析不播放**，schema 先定型 |
| `replies[]` | ❌ | 空 | 播放完毕后出现在「离开」**上方**的回复选项；见 §5.8 |
| `replies[].text` | ✅ | — | 标签的**翻译键** |
| `replies[].chatbox` | ✅ | — | 目标 ChatBox 对话文件的 ResourceLocation，如 `beloong:mo` |
| `replies[].group` | ✅ | — | 该文件里的组名，如 `start` |
| `replies[].index` | ❌ | `0` | 页序号（0 基）。**不可为 null** —— ChatBox 那侧会把它编码成字符串 `"null"` 让客户端抛异常 |
| `replies[].start_advancement` | ❌ | 无 | **开始进度**的 id（如 `beloong:npc/root`）：玩家已完成它，这条回复才有资格显示 |
| `replies[].end_advancement` | ❌ | 无 | **结束进度**的 id（如 `beloong:npc/1_1`）：玩家一旦完成它，这条回复**永久不再显示**（结束优先于开始） |
| `replies[].stop_emote` | ❌ | `false` | 点这条回复时**停掉该 NPC 当前的表情动画**（`NpcEntity#clearEmote`）。缺省 `false` = **不清** —— 大多数回复不该打断 NPC 的姿态，例如路线终点用 `end_emote` 播出来的坐姿 |

**文本存翻译键而不是字面文本**：多语言由原版 `lang` 机制负责，数据文件里不该出现中文。

**页数即数组长度**，不设 `count` 字段——避免两处不同步。

**`trigger` 缺省 `empty_hand` 的理由**：这样"手持铁锭右键铁傀儡 = 给铁傀儡回血"
这类原版交互不会被本功能吃掉。需要"手持任何物品都能对话"时逐实体显式写 `"any"`，
代价是该实体的那类原版物品交互会被抢走——这是**逐实体**的显式选择。

**有意不提供"潜行豁免"之类的隐式规则**（用户裁定）：规则越少越不容易踩坑。

### 5.3 加载（服务端）

`NpcDialogueLoader extends SimpleJsonResourceReloadListener`，
在 `BeLoongCore#addServerReloadListeners` 经 `AddReloadListenerEvent` 注册
—— **启动与 `/reload` 都会重新加载**。

**目录字符串 `"beloong/npc_dialogue"` 是 PackType 相对的**，不是绝对路径：

- 服务端资源管理器以 `PackType.SERVER_DATA` 构造（`MinecraftServer.java:1511`）→ 读 `data/`；
- 客户端以 `CLIENT_RESOURCES` 构造（`Minecraft.java:491`）→ 读 `assets/`；
- 路径解析再按 pack type 加目录前缀（`FallbackResourceManager` → `PackResources.listResources(packType, …)`）。

⇒ **同一个字符串，注册在服务端监听器上读 `data/`，注册在客户端监听器上读 `assets/`。**
首版注册在客户端、数据放 `assets/`，迁到服务端后字符串**一行没改**。

**失败隔离**：单个文件解析失败只丢弃该文件并打 ERROR，绝不中断其余文件的加载。
反面教材见 MCA Conversations 的 `DATAPACK.md`：对未知枚举值抛异常的严格解析会把
整个数据包重载（乃至世界创建）一起搞崩。

**用 `ifError`/`ifSuccess` 而不是 `resultOrPartial`**：DFU 的 `Codec.list` 会保留
"部分解码成功"的元素并返回 partial 结果，而 `resultOrPartial` 会把这种残件当成功收下——
后果是一页坏数据被静默丢掉、这条对话却仍然注册（玩家看到被截断的对话，日志还谎称解析成功）。
`ifSuccess`/`ifError` 只看 `result()`，Error 即使是 partial 也走 `ifError` ⇒ 整文件拒绝。

**重复绑定**（同一实体类型被多个文件绑定）：按 `ResourceLocation` 排序后
**后处理者胜**，并打 WARNING。**排序是刻意的**——让结果不依赖文件系统的枚举顺序。

**唯一的运行时观测点**是加载完成后那行 INFO：

```
[BeLoong] reloaded npc dialogues: N file(s) scanned, M dialogue(s) loaded
```

**同时打印扫描数与装载数**是有原因的：数据放错树（放 `assets/` 或目录名写错）时的症状是
"右键毫无反应、且不报任何错"，而**扫描数恒为 0** 会立刻指向它。

**字段刻意不加 `volatile`**：`SimplePreparableReloadListener#reload` 的形态是
`supplyAsync(prepare, backgroundExecutor).thenAcceptAsync(apply, gameExecutor)`
—— 只有 `prepare`（扫目录 + Gson 解析）在后台线程，而它**不碰**这个字段；
服务端侧的 gameExecutor 就是 `MinecraftServer` 自己（`MinecraftServer.java:1512-1519`
把 `(this.executor, this)` 传给 `ReloadableServerResources.loadResources`，
而 `MinecraftServer` 继承 `BlockableEventLoop`，其 `execute` 把任务放进**服务端主线程**队列）。
⇒ `apply`（写）与 `get()`（右键事件里读）**同在服务端主线程**。

> 首版代码审查曾判"不需要 volatile"，理由是"两者都在客户端主线程"。
> 搬迁到服务端后**线程换了、但"两者同处一条主线程"这个性质没变**，所以结论依然成立——
> 但理由必须按上面的事实重新表述，不能说成"客户端主线程"。

### 5.4 触发与下发

`NpcDialogueHandler`（**纯服务端**，注册到游戏总线，**不得**放进 `client/` 包、
**不得**标注 `@OnlyIn(Dist.CLIENT)`——专用服务器必须加载它）：

```
PlayerInteractEvent.EntityInteract
  → player.level().isClientSide() ? return      // 该事件两侧都会派发，只受理服务端那一次
  → Config.NpcDialogue.enabled ? 继续 : return   // ← 必须排在读配置之前（见下）
  → event.getHand() != MAIN_HAND ? return
  → NpcDialogueLoader.INSTANCE.get(target.getType()) == null ? return
  → trigger == EMPTY_HAND && 主手非空 ? return
  → PacketDistributor.sendToPlayer(serverPlayer, NpcDialogueOpenPayload)
```

**`isClientSide()` 检查必须排在读配置之前**：`enabled` 现在是**服务端配置**，
在物理客户端上读它等于依赖配置同步的时机（未加载时 `get()` 会抛
`IllegalStateException`），而客户端反正也不会用这个值做任何事。

**为什么在服务端受理**（首版在客户端，本次反转）：对话的决策点必须在服务端——
数据本身是服务端的（`data/` 树），将来"按原版进度判据筛选该看到的内容"也只能在服务端做。
客户端只负责把收到的这一条渲染出来。

**为什么只认主手**：原版一次右键通常只派发主手事件（副手仅在主手 PASS 时才轮到），
限定主手可保证"一次右键最多打开一次对话"。

**刻意不取消事件**：空手右键本无任何原版行为，取消没有收益，却会抢掉将来第三方模组的交互。

**刻意不手写距离校验**：原版服务端在交互包处理里已做交互距离校验，再加一层是重复的。

**`NpcDialogueOpenPayload`（服务端 → 单个玩家）的载荷是"客户端渲染所需的最小事实"**：

| 字段 | 说明 |
|---|---|
| `nameKey` | 说话人名字的翻译键（`Optional`） |
| `fallbackNameKey` | 兜底名的翻译键（服务端取实体类型名，如 `entity.minecraft.iron_golem`） |
| `pages` | 逐页文本 |
| `entityId` | 目标实体的**网络 id**（客户端用于取命名牌自定义名；实体未加载时允许找不到） |

**为什么不直接下发 `NpcDialogueEntry` 本体**：`StreamCodec` 解码失败**无法优雅降级**
——NeoForge 在解码阶段抛异常会**中止连接**，而不是丢掉一个包。而条目里的 `EntityType`
在客户端只能做注册表反查，是整条链路上**唯一可失败的一步**。于是：

- 不放 `EntityType`，兜底名改用 `EntityType#getDescriptionId()`（普通字符串）；
- 需要实体本体的场合（命名牌自定义名）由 `entityId` 在客户端按网络 id 找，找不到就退到兜底名；
- `trigger` 不上线——触发判定只在服务端做，客户端渲染用不到。

⇒ **线格式全函数、永不抛。**

同一原则也体现在页的 `sound` 字段上：**刻意不用 `ResourceLocation#STREAM_CODEC`**
（它是 `STRING_UTF8.map(ResourceLocation::parse, …)`，而 `parse` 对畸形输入会**抛**），
改用基于 `tryParse` 的 codec（返回 `null` 而不抛）。

> 实践中畸形值不可能出现（唯一的生产者是我们自己的服务端，而它读的是非抛的 JSON codec），
> 这里纯属防御——但正因为"线载荷永不抛"是整个载荷形状的设计依据，
> 这条不变量必须是**真的**，不能只是听起来对。

**客户端处理器默认在主线程执行**（与 `TreasureSyncPayload` 同款），
故直接 `setScreen` 即可，不需要 `context.enqueueWork`。
在 `handleClient` 里引用客户端类 `NpcDialogueScreen` 是安全的：专用服务器上本方法
**永不被调用**，类加载是惰性的。

### 5.5 界面

`NpcDialogueScreen`（460 行）+ `NpcDialogueOptionButton`（147 行）。

**三段状态机**：

| 状态 | 行为 | 出口 |
|---|---|---|
| `TYPING` | 打字机逐字显示当前页（每 tick `charsPerTick` 字） | 打完 → `WAIT_CLICK` |
| `WAIT_CLICK` | 显示"继续"箭头，等玩家点击 | 点击 → 下一页；已是最后一页 → `SHOWING_OPTIONS` |
| `SHOWING_OPTIONS` | 显示选项按钮 | 当前只有一个"离开" → 关闭界面 |

**布局常量**（屏幕相对坐标，便于适配不同 GUI 缩放）：

| 常量 | 值 | 用途 |
|---|---|---|
| `NAME_Y` | 0.790 | 说话人名字基线 |
| `RULE_Y` | 0.822 | 名字下方分隔线 |
| `RULE_HALF_WIDTH` | 0.165 | 分隔线半宽 |
| `TEXT_TOP` | 0.860 | 正文起始（**自下而上**排版） |
| `ARROW_Y` | 0.964 | "继续"箭头 |
| `OPTION_LEFT` / `OPTION_WIDTH` | 0.661 / 0.22 | 选项按钮左右 |
| `OPTION_BOTTOM` | 0.787 | 选项按钮底边 |
| `OPTION_HEIGHT` / `OPTION_GAP` | 20 / 8（像素） | |
| `TEXT_MAX_WIDTH` | 0.80 | 正文换行宽度 |
| `LINE_GAP` | 2（像素） | 行距 |
| `GRADIENT_START` / `GRADIENT_BOTTOM` | 0.62 / `0xE6000000` | 底部渐变遮罩（向上透明） |

**`renderBackground` 必须留空**（覆写为空实现）：原版会调用 `renderBlurredBackground`
——本界面是"叠在游戏画面上的字幕条"，糊掉整个画面就毁了观感。
**`isPauseScreen()` 返回 false**：对话不暂停游戏。

**文本处理**：

- 逐页文本是翻译键，渲染前 `Component.translatable(...).getString()`；
- 打字机按**字符数**截断，但 `§` 颜色代码是两字符且不应被截半个 —— 这是为什么
  截断逻辑要识别 `SECTION_SIGN`；
- 名字渲染走三级回退：`nameKey` → 名字命名牌 → `fallbackNameKey`。

**颜色常量**：`WHITE = 0xFFFFFFFF`、`GOLD = 0xFFE8B84B`、`GOLD_BRIGHT = 0xFFFFD873`
（选项按钮悬停时在两档金色间插值）。

**"离开"选项的文案键是硬编码的** `beloong.dialogue.option.leave`——它是界面的固定元素，
不是数据内容（数据里没有"选项"这一层，见 §5.1）。

### 5.6 配置

| 键 | 规格 | 默认 | 说明 |
|---|---|---|---|
| `[npc_dialogue] enabled` | **SERVER** | `true` | 服务端据此决定是否受理右键 |
| `[npc_dialogue] charsPerTick` | CLIENT | `1`（范围 1–20） | 打字机速度，1 ≈ 每秒 20 字 |
| `[npc_dialogue] nameScale` | CLIENT | `1.5`（范围 1.0–2.0） | 说话人名字字号倍数 |

**分宿两处的依据是"判定发生在哪一端"**：触发判定在服务端 ⇒ `enabled` 是服务端配置；
纯渲染参数只影响本地观感 ⇒ 客户端配置。

`nameScale` 默认 1.5 对齐参考图，代价是位图字体非整数缩放会让部分笔画 1px、部分 2px；
填 1.0 最清晰。

### 5.7 失败模式

| 症状 | 首要检查项 |
|---|---|
| 右键毫无反应、日志无报错 | 启动日志的 `N file(s) scanned` 是否为 0 → 数据放错树（`assets/`）或目录名拼错 |
| 该实体原有交互被抢走 | 该文件的 `trigger` 是不是 `any`；改回 `empty_hand` |
| 对话只有前几页 | 日志里的 `Failed to parse npc dialogue file '...'` —— 整文件被拒（§5.3） |
| 改了 JSON 没生效 | 是否 `/reload` 过；`data/` 树只由 `AddReloadListenerEvent` 重载 |
| 界面糊掉背景 | 有人动过 `renderBackground`（§5.5） |
| 名字是 `entity.minecraft.xxx` | `lang` 里缺该 `name` 键，落到了兜底名 |
| 服务端启动时 `IllegalStateException` | `enabled` 读得太早（§5.4 的顺序要求） |

**与第三方对话框模组的接缝**：把 `enabled` 设为 `false` 即整体让位（它挡在受理的第一步）。
`trigger: empty_hand` 缺省已经保住了绝大多数原版物品交互。**不需要**
`ModList.isLoaded` 守卫——本模组不依赖任何对话模组。

---

### 5.8 回复选项 → ChatBox（2026-09-29 增补）

NPC 对话播放完毕后，界面除了「离开」还会在它**上方**列出数据里的 `replies`。
玩家点某一条时：客户端关闭自己的界面（**与点「离开」完全等价**），并回发一个 C2S 包
（`NpcDialogueReplyPayload`，只带 **实体网络 id + 回复下标**）；服务端按这两个数查回自己那张对话表，
**用 ChatBox 自己的表预检**，再调 ChatBox 的公开入口 `ChatBoxCommandUtil.serverSkipDialogues` 开始那段对话。

三个要点：

- **目标留在服务端** —— 客户端不知道这条回复会跳到哪段对话，因此改过的客户端无法让服务端播放任意内容；
  线载荷也因此只有一个字符串列表（标签键），满足 `NpcDialogueOpenPayload` 那条"全函数、永不抛"的不变量。
- **ChatBox 的调用绕过命令层** —— 权限（`ChatBoxCommand.java:37`）与 `maxTriggerCount`（`:201-203`）
  只在命令路径上，`serverSkipDialogues` 里没有 ⇒ **不需要 op**、无需队伍、单人可用；它自己发包。
- **预检是必须的** —— ChatBox 对未知 RL/组/页号是**零校验零日志**的；不预检就是"点了没反应且查不出原因"。
  预检还顺带堵住它回执路径上无判空的取组取页（`SimplePayload.java:164`）。

冲突面收敛在**一个类**里：`compat/chatbox/ChatBoxBridge` 是全项目唯一 import ChatBox 的类
（与 `compat/` 既有惯例一致）。完整设计与决策见
`docs/plans/2026-09-29-npc-dialogue-chatbox-bridge-design.md`。

与本话题相关的四份数据文件：

| 文件 | 大小 | 内容 |
|---|---|---|
| `data/beloong/beloong/npc_dialogue/mo.json` | 388 B | 末的对话 + 一条回复（指向 ChatBox 的 `beloong:mo` / `start`） |
| `data/beloong/chatbox/dialogues/mo.json` | 458 B | ChatBox 侧：`start` 组两页（龙宫 → 觐见龙王） |
| `data/beloong/chatbox/theme/minimal.json` | 701 B | 自写的最小主题（无立绘） |

**表情（2026-10-01 增补）**：每条回复可声明可选的 `stop_emote`（布尔，缺省 `false`）。
点为 `true` 时，玩家**点击**这条回复会停掉被对话 NPC 当前的表情动画 —— 用在"NPC 正坐着/摆着姿势，
玩家一开口就该收起来"这类场合。**缺省不清是刻意的**：大多数回复不该打断 NPC 的姿态（路线终点的
`end_emote` 播出来的坐姿就是典型）。两处实现细节：① 只在受理点击时、且 ChatBox **预检通过之后**执行
（预检失败等于这条回复没生效，只停表情会留下"半生效"的状态）；② 只在被对话的实体确实是
`NpcEntity` 时才有东西可停（对话表按实体类型挂，可以是任意实体类型）。

**阶段闸门（2026-09-30 增补）**：每条回复还可声明 `start_advancement` / `end_advancement`
（都是**原版进度**的 id），据此决定这条回复是否显示：

> 可见 ⇔ (start 省略 或 已完成 start) 且 (end 省略 或 未完成 end)

三种状态由此自然表达：**都省略** ⇒ 未开始（恒显示 —— 老数据不受影响）；**只有 start** ⇒ 进行中（可选可点）；
**两者都有** ⇒ 已完成（选项消失）。"**结束优先于开始**"是这条式子的自然结果，不需要额外分支。

- 判定**只在服务端**做（生成载荷时、受理点击时各一次）⇒ 客户端既不持有进度 id，也无法自行决定可见性；
  载荷里只放"服务端判定为可见的项 + 它们在 `replies[]` 里的**原始下标**"（用可见下标会在状态变化后点错回复）。
- 数据里写错的进度 id 一律判**不可见**（fail-closed，否则 `end` 写错会提前显示本该隐藏的选项），
  并留一条英文 WARN（每个 id 只报一次）。
- **本模组只读不写进度**：结束进度由 ChatBox 在那段对话**最后一页文字播完**时发放
  （`renderEvents` 的 `trigger:"end"`）。阶段约定"首尾相接"（某段的 end 就是下一段的 start）。
- 完整设计与决策见 `docs/plans/2026-09-29-npc-advancement-stage-system-design.md`。

## 六、NPC 指令

两套入口共用动作、参数、补全和执行逻辑。两者都使用 OP 2 级权限。

| 入口 | 目标 |
|---|---|
| `/beloong npc <targets>` | 选择器匹配的本模组 NPC，支持批量操作。 |
| `/beloong mynpc <实体类型>` | 执行玩家在当前维度拥有的该类型分身。 |

把下表的动作接在任一入口之后。

| 动作 | 用途 |
|---|---|
| `state idle` / `state fly` | 切换地面或飞行状态。旧存档里的 `flying` 仍读作飞行，保存时写入 `fly`。 |
| `move <pos>` / `stop` | 下令移动，或停止移动并清除路线。 |
| `attack <victim>` / `attack stop` | 下令攻击指定生物，或停止攻击。 |
| `play <动画名>` / `play stop` | 播放或停止表情。动画名由客户端资源决定，缺失时继续播放基础姿态。 |
| `route [路线 ID]` | 查询当前路线，或设置指定路线。 |
| `tp <pos> [yaw] [pitch]` | 在目标当前维度瞬移。省略的朝向沿用目标原值。 |
| `effect <效果 ID> [秒数] [等级偏移] [隐藏粒子]` | 施加效果。等级偏移从 0 起，返回值为实际施加成功的 NPC 数量。 |
| `reset` | 恢复待机，清除移动、攻击和表情。 |

`/beloong npcdebug` 切换执行玩家自己的调试视角，可查看公共锚点。它使用同一权限门槛。

`state`、`move`、`attack` 和 `reset` 会清除表情。`stop` 只停止移动并清除路线。

**刻意没有的子命令**（用户裁定）：

- `run` —— 奔跑状态已取消，速度差异改由移速属性的加成体现（§3.6）；
- `turn` —— 效果不好：站桩转向依赖"头带身体"的原版链（§3.4），玩家在场时还会被
  `LookAtPlayerGoal` 让位；而"旋转"本身可以直接从行为上看出来，不需要指令演示。

> 删 `turn` 之后，与之配套的自研转向能力（`maxTurnPerTick()`、`NpcTurnGoal`、
> 相关字段与语言键）**已整类删除**，不是只摘掉命令。
> 当前的"转向玩家"功能**不依赖**它们中的任何一个（§3.4）。

---

## 七、配置参考

### `[npc_dialogue]`（见 §5.6）

```toml
# beloong-server.toml
[npc_dialogue]
    # 启用简易 NPC 对话界面
    enabled = true

# beloong-client.toml
[npc_dialogue]
    # 打字机速度（字/tick），默认 1 ≈ 每秒 20 字
    charsPerTick = 1      # 1 ~ 20
    # 说话人名字的字号倍数。1.0 = 与正文同号（最清晰）
    nameScale = 1.5       # 1.0 ~ 2.0
```

分组标题的语言键两处复用同一个 `beloong.configuration.npc_dialogue`，
故模组菜单里客户端与服务端看到的分组名一致。

### 不受配置控制的部分

- **NPC 的语义**（无敌/不可推动/不消失）—— 结构性决策，子类要例外就覆写方法；
- **属性表**（血量/攻击力/移速）—— 要改就覆写 `createAttributes()`，不走配置；
- **对话数据** —— 由数据包覆写，不走配置。

这是刻意的：**配置项每多一个，就多一种"半开启"状态**（如天灾维度曾因
`enabled` 只覆盖一层而产生的第三种状态）。本系统至今没有为 NPC 加过任何配置开关。

---

## 八、资源清单

### Java（NPC 相关）

行数为本文修订时的实测值（含注释）；注释改动会让它浮动几行，**看趋势即可，不必对齐**。

| 文件 | 行数 | 职责 |
|---|---|---|
| `entity/NpcEntity.java` | 1324 | 通用基类（**本系统的主体**：状态/移动/攻击/表情与两个动画控制器） |
| `entity/NpcState.java` | 139 | 状态枚举（IDLE / FLYING，落盘） |
| `entity/MoEntity.java` | 202 | 末（构造 + 属性 + 资产覆写） |
| `entity/DihuangLoongEntity.java` | 90 | 地黄龙（构造 + 属性） |
| `entity/ai/NpcAttackGoal.java` | 59 | 命令式攻击 goal |
| `dialogue/NpcDialogueEntry.java` | 164 | 数据定义 + Codec |
| `dialogue/NpcDialogueLoader.java` | 127 | 服务端加载器 |
| `dialogue/NpcDialogueHandler.java` | 77 | 服务端右键受理 |
| `dialogue/NpcDialogueOpenPayload.java` | 85 | 下发包 |
| `client/NpcDialogueScreen.java` | 460 | 对话界面 |
| `client/NpcDialogueOptionButton.java` | 147 | 选项按钮 |
| `client/DihuangLoongRenderer.java` | 27 | 渲染器 |
| `client/model/DihuangLoongModel.java` | 118 | 模型 + Molang |
| `client/MoRenderer.java` | 70 | 末的渲染器（`MODEL_SCALE = 0.80`） |
| `client/model/MoModel.java` | 185 | 末的模型（含合并 extra 动画文件的 fallback） |
| `client/model/EmoteAnimationLookup.java` | 126 | 表情预检（查不到就静默不播，失败留英文 WARN） |
| `command/NpcCommand.java` | 308 | 调试命令（八条子命令） |

> **比例值得注意**：基类 373 行、对话系统 655 行，而具体的 NPC 只有 49 行。
> 前两者是一次性成本，后者才是每个新 NPC 的边际成本。

### 资源包

| 文件 | 大小 |
|---|---|
| `assets/beloong/geo/dihuang_loong.geo.json` | 196 KB |
| `assets/beloong/animations/dihuang_loong.animation.json` | 58 KB |
| `assets/beloong/textures/entity/dihuang_loong.png` | 153 KB（512×512） |
| `assets/beloong/geo/mo.geo.json` | 454 KB（271 骨骼 / 858 立方体，**1 根根骨骼** `Root_Molang`） |
| `assets/beloong/animations/mo.animation.json` | 756 KB（`idle`/`fly`/`walk`/`run`/`attack`） |
| `assets/beloong/animations/mo.extra.animation.json` | 2.2 MB（`sit`/`dance`/`descend`；`descend` 占 86%） |
| `assets/beloong/textures/entity/mo.png` | 55 KB（512×512） |

### 数据包

| 文件 | 大小 | 内容 |
|---|---|---|

> **这是本系统当前唯一的数据文件**——它是格式的活样例，也是唯一的端到端验收对象。
> 地黄龙**尚未**接入对话（§10.2）。

### 多语言键

`zh_cn.json` / `en_us.json` 各 226 键，键集合完全一致。NPC 相关：

| 键 | 用途 |
|---|---|
| `entity.beloong.dihuang_loong` | 实体名 |
| `beloong.command.npc.{walk,attack,stop,no_targets,not_living}` | 调试命令反馈 |
| `beloong.configuration.npc_dialogue(.tooltip)` | 配置分组 |
| `beloong.configuration.npcDialogue{Enabled,CharsPerTick,NameScale}(.tooltip)` | 三个配置项 |
| `beloong.dialogue.option.leave` | 界面固定选项 |

**对话文案全部在 `assets/…/lang`，数据文件里只存翻译键**（§5.2）。

---

## 九、设计决策记录

以下为 NPC 分支全部决策的合并记录。**编号在原文档中各自独立，此处重排以主题为序**，
需要追溯过程时以文末「历史文档与处置状态」为入口。

**架构与定位**

1. **通用基类 + 子类只描述"是什么"** — AI、语义、动画状态机、外部 API 全在 `NpcEntity`；
   子类给实体类型绑定、碰撞箱、渲染器、属性起点。地黄龙因此只有 50 行。
   动机：第二个 NPC 到来时不该复制粘贴 AI。
2. **默认站桩，能力即 API** — 不自主游走、不索敌。`walkTo`/`attack` 是**纯 API、默认无调用方**，
   调试命令的存在只为让它们可被当场验证。
3. **对话数据从 `assets/` 迁到 `data/`，服务端权威** — 首版纯客户端是"v1 无副作用"
   这一取舍前提的产物；引入"按进度筛选内容"后前提消失。判定点必须在服务端，
   因为数据是服务端的、判据也只能在服务端求值。

**语义**

4. **无敌用覆写 `isInvulnerableTo`，不用 `setInvulnerable`** — 两条独立原因：
   ① `/summon` 的 `load()` 会把字段从 NBT 覆盖回 false；
   ② 原版无敌**显式放行创造玩家**（`Entity.java:2681-2686`），而我们要连创造也打不动。
5. **放行 `BYPASSES_INVULNERABILITY`** — 只含 `/kill` 与虚空。留一条管理后路，
   否则摆错位置的 NPC 会永久占据区块。
6. **不可推动用 `isPushable()` 覆写** —— 站桩 NPC 不该被玩家推着走。
7. **永不消失用 `requiresCustomPersistence()` 官方钩子**，而不是覆写 `isPersistenceRequired()`
   —— 后者是"当前是否持久化"的状态位，前者才是"我的存续不该由刷怪规则决定"的语义钩子。
8. **不覆写 `isNoAi()`** — `LivingEntity#travel()` 的**整个方法体**被
   `isControlledByLocalInstance()` 包住（`LivingEntity.java:2219-2220`），而它 =
   `isEffectiveAi()` = `!isNoAi()` ⇒ 覆写它会**连重力与位移积分一起关掉**，
   实体其实是被"钉"在召唤点的。首版地黄龙正是这样，且当时的诊断错误地归结为"没有 AI"。
9. **语义写成覆写方法，构造函数里的 `set` 只保证 NBT 一致** — 两者的用途不同，
   并存不是冗余。

**AI 与身朝**

10. **基础 AI 全部用原版 goal** — 三个 goal 里两个是原版的，唯一自研的那个还被命令标志位把关。
11. **攻击 goal 优先级 3 < look goal 5** — `GoalSelector` 的 `lockedFlags` 仲裁会让
    优先级更低的 LOOK 占用者**永久无法启动**；这个错误**不报错**，只表现为"永远打不到人"。
12. **攻击 goal 用命令标志位把关，不直注册原版 `MeleeAttackGoal`** — 否则任何来源
    （别的模组的索敌、将来的 goal）给实体设了 `target` 就会开打，"攻击只作 API"就不成立。
13. **没有"把身体转向玩家"的自研 goal** — 原版 `BodyRotationControl` 会追着头走，
    这一步是白拿的。
14. **绝不覆写 `tickHeadTurn`** — 会废掉"身体滞后头 75°"的关系，而这个相对角是
    头部 Molang 的**唯一输入** ⇒ 症状是"不扭脖子、头身一体转"。
    本类曾改过，已完整回退（`0945a16`）。
15. **同一个自由度上不要放两个等速驱动者** — 曾同时保留 `LookAtPlayerGoal` 与自研转向 goal，
    两者都以 10°/tick 驱动**头**转向同一目标 ⇒ 相对角恒 ≈ 0 ⇒ 同样没有头部动画。
16. **移除 `RandomLookAroundGoal`** — 它只动头，但站桩时原版会把身体拖向头 ⇒
    净效果是**自主间歇性转身**，与"默认不转动"冲突。实机验证后由用户裁定移除（`5cf140e`）。
17. **look goal `probability` 给 1.0** — 原版默认 0.02 会让 NPC 平均 2.5 秒才看玩家一眼，
    观感上不成立。
18. **将来要定制身朝就覆写 `createBodyControl()`** — 这是原版留给子类的扩展点
    （`Phantom`/`Armadillo`/`Camel`/`Shulker` 都在用），不是 `tickHeadTurn`。
19. **删除 `turn` 调试指令及配套的自研转向能力** — 效果不好（站桩转向由原版链提供，
    玩家在场时还会被 look goal 让位），而旋转可以直接从行为上看出来。
    **当前的转向功能不依赖其中任何一个。**

**移动与速度**

20. **移速用原版刻度的 0.3** — 与原版生物可直接比较（僵尸 0.23 / 铁傀儡 0.25 / 村民 0.5）。
    首版设 0.1 并试图补偿，结果是走得像蜗牛。
21. **位移比 = `(档位 × 属性)² / 0.1`** — 平方来自 `Mob#setSpeed` 同时写 `zza`
    （`Mob.java:557-560`），而玩家不是 `Mob` 的子类。⇒ 0.3 是走路玩家的九成，
    `√0.1 ≈ 0.3162` 才是同速。原版 `PathNavigation#doStuckDetection:312` 也显式平方了速度。
22. **`walkTo` 档位固定 1.0** — 与 `MeleeAttackGoal` 一致；档位是原版的速度语义。
23. **不做任何自研的移动补偿机制** — 属性值本身就是唯一的旋钮。

**动画**

24. **三档 idle / walk / run，由 `AnimationController` 谓词切换** ——
    GeckoLib 的标准用法，不加状态机。
25. **"跑"不是状态，判据是"属性值 > 基础值"** — 迅捷/信标等 modifier 会自动让属性值上升，
    且属性值本来就同步给客户端 ⇒ 效果一生效自动切 run、一结束自动回 walk，
    **不需要状态机、也不需要网络包**。
26. **移动判据用 GeckoLib `isMoving()`** — 它要求实体**真的在位移**，
    所以"原地转身/扭头"仍播 idle。
27. **`RawAnimation` 在 `registerControllers` 里构建而非构造函数** — 动画名来自可覆写方法，
    构造函数里调虚方法会踩"子类字段尚未初始化"的经典坑；而 `registerControllers`
    由 `AnimatableManager` 惰性调用。
28. **动画名做成可覆写方法**，过渡时长默认 5 tick（0 = 硬切）。

**头部 Molang**

29. **`query.head_yaw` 是相对角（头 − 身）**，不是绝对角 —— 头的骨骼挂在身体骨骼之下，
    父骨骼已经把身体朝向带进去了。
30. **`HEAD_YAW_SIGN = -1`** — Molang 的旋转正方向与 yaw 增减方向相反。
    这是实机发现的"头左右反了"bug 的全部修复内容。
31. **用 `applyMolangQueries` 注册全局 Molang 变量**，而不是在渲染器里手动改骨骼 ——
    让动画资产自己决定哪根骨骼吃哪个变量，本模组不需要知道模型内部命名与层级。
32. **`.geo.json` 的 `identifier` 为 `geometry.unknown`** — 不影响 GeckoLib 使用
    （资源路径由模型类显式给出），故不修改第三方导出的模型文件。

**对话系统**

33. **数据在 `data/beloong/beloong/npc_dialogue/`，服务端加载** — 可被数据包覆写，
    且随 jar 分发。
34. **同一个目录字符串在服务端读 `data/`、客户端读 `assets/`** — 因为它是 PackType 相对的，
    解析时按资源管理器的 pack type 加前缀。首版迁到服务端时**这个字符串一行没改**。
35. **一个实体类型一段对话 + 一维页列表，不做对话树** — "仅供整合包使用"这一前提换来的简化；
    需要分支时应换用第三方对话框模组。
36. **`trigger` 缺省 `empty_hand`，只提供 `empty_hand` / `any`** — 缺省值保住原版物品交互；
    有意不做潜行豁免之类的隐式规则。
37. **每页只存翻译键，文本留在 `lang`** — 多语言交回原版机制，数据文件里不出现自然语言。
38. **服务端受理右键，客户端不持有全表** ⇒ 无客户端缓存、无登录全量同步。
39. **只认主手 + 不取消事件 + 不手写距离校验** — 主手保证一次右键最多开一次；
    不取消是为了不抢第三方交互；距离校验原版已做。
40. **下发载荷是"渲染所需最小事实"，不放 `EntityType`** — `StreamCodec` 解码失败会
    **中止连接**（无法优雅降级），而 `EntityType` 反查是链路上唯一可失败的一步。
    ⇒ 线格式全函数、永不抛。
41. **`sound` 字段先定型不播放** — schema 先立住，将来接配音只需加一行播放调用。
42. **单文件解析失败只丢该文件** — 严格解析抛异常会把整个世界创建搞崩（MCA 的教训）。
43. **用 `ifError`/`ifSuccess` 而非 `resultOrPartial`** — 后者会把 DFU 的 partial 结果
    当成功收下，导致"一页坏数据被静默丢掉、对话却仍然注册"。
44. **重复绑定按 `ResourceLocation` 排序后处理者胜 + WARNING** — 排序让结果不依赖
    文件系统枚举顺序。
45. **`entries` 不加 `volatile`** — `apply` 与 `get()` 同在服务端主线程
    （只有 `prepare` 在后台线程，而它不碰这个字段）。**理由要按服务端主线程表述**，
    不能说成"客户端主线程"（首版审查的措辞在搬迁后已不准确）。
46. **加载后同时打印扫描数与装载数** — 这是本功能唯一的运行时观测点；
    "放错树"的症状是右键毫无反应且不报错，而扫描数恒为 0 会立刻指向它。
47. **`enabled` 在 SERVER_SPEC，`charsPerTick` / `nameScale` 在 CLIENT_SPEC** —
    依据是"判定发生在哪一端"。
48. **界面不糊背景、不暂停游戏** — 它是叠在游戏画面上的字幕条，不是独立菜单。
49. **名字默认 1.5 倍，可调到 1.0** — 1.5 对齐参考图，代价是位图字体非整数缩放的笔画粗细不均；
    这一点写进了配置项的 tooltip，让整合包作者自己选。
50. **"离开"选项的文案键硬编码** — 它是界面的固定元素，数据里没有"选项"这一层。

**工程与验证**

51. **调试命令是验收工具，不是玩法内容** — 删除成本是"删本类 + 一行注册"，这是刻意的。
52. **结论必须带证据（类注释或原版行号）** — 本系统多处 bug 的根因与最初诊断不同
    （`isNoAi` 与重力、"没有 walk 动画"与 `isMoving()` 阈值、`turn` 指令与 `yBodyRot` 不同步），
    因此"看起来对"不算通过。
53. **实机验收是唯一终审** — 移速快慢、动画是否有、头身是否分离、有无陷地，
    这四类问题静态检查都看不出来。
54. **旧设计文档一律保留、不删除** — 它们是决策过程的记录；本文件以源码为准，
    冲突时以本文件为准（用户明确要求保留）。

---

### 2026-09-27 / 2026-09-29 的后续决策（本文写作之后）

| 主题 | 决策要点 | 依据 |
|---|---|---|
| **状态系统**（09-27） | 状态收敛为**单一互斥枚举**并**落盘**；指令面统一为"目标在前、动作在后" | `docs/plans/2026-09-27-npc-state-system-{design,plan}.md` |
| **表情系统**（09-29） | 新增「表情轴」：`DATA_EMOTE` + `emote` 控制器（后注册覆盖）；`sit`/`dance` 迁出状态轴改由 `play` 播；末用 `getAnimationResourceFallbacks` 合并 extra 动画文件 | `docs/plans/2026-09-29-npc-emote-system-design.md` |
| **表情语义修订** | **`state`/`move`/`attack`/`reset` 都会清表情**（推翻初版"完全正交"）；表情**不落盘** | 同上 §3.1 / §四 D3、D5 |
| **一次性表情"播完即清"**（10-14） | 修掉"走远再回来就重播登场动画"：非循环表情的长度由**客户端申报**给服务端，服务端到期把 `DATA_EMOTE` 清回 `""`（到期用 `emoteSetAt + 长度`，**不是** `now`）；`LOOP` 姿态不申报、永不被清 | `docs/plans/2026-10-13-npc-emote-oneshot-expiry-{design,plan}.md` |
| **攻击动画** | 每**挥砍**播一遍，挂在**原版 `swing` 事件**上（零新增同步）；攻击控制器**最后注册** ⇒ 攻击优先，并顺带清表情 | 同上 §3.8 / D7 |
| **资产体量** | Mo 的两个动画文件按**分档容差**抽稀：4.38 MiB → 2.86 MiB（`descend` 整条不动） | 提交 `a28e865` |

## 十、已知问题与后续可选项

### 10.1 已结案的风险

| 编号 | 风险 | 结论 |
|---|---|---|
| R9 | 地黄龙模型可能陷地/悬空 | **实测无偏移**，`DihuangLoongRenderer#preRender` 保持最小实现。若将来换模型或碰撞箱需重新确认 |
| — | "站桩身体永远对不正"（我此前的错误判断） | **不成立**。`rotateHeadTowardsFront` 的允许量会递减到 0，身体最终与头完全对齐（§3.4） |
| — | 无 AI 会不会关掉重力 | 会（`LivingEntity#travel` 整体被闸门包住）⇒ 已改为不覆写 `isNoAi()`（决策 8） |
| — | 站桩时头能不能领先身体 | 能。`clampHeadRotationToBody` 只在**有寻路**时生效（§3.4） |

### 10.2 推迟的待办

| 项 | 内容 | 状态 |
|---|---|---|
| T11 | 把对话触发从 `PlayerInteractEvent` 迁到 `Mob#mobInteract(Player, InteractionHand)` | **刻意推迟**。`mobInteract` 是原版官方钩子（`protected`，12+ 个原版覆写者），迁过去就不需要事件总线，但它要求每个 NPC 子类显式覆写，而事件方案对**任意**实体类型开箱生效（当前样例绑的是原版铁傀儡，我们不可能去覆写它）。**等有了本模组自己的第二个绑定对话的 NPC 再决定。** |
| T12 | 把地黄龙接入对话（加一个 `dihuang_loong.json`） | 刻意推迟——地黄龙还在调 AI 与动画，剧情文案未定。 |
| — | `run` 动画缺 3 根骨骼（`Drip1-3`） | **不修**。GeckoLib 优雅忽略，观感缺失轻微；改模型资产的风险大于收益。 |
| — | `pages[].sound` 只解析不播放 | 有意为之（决策 41）。 |
| — | 第二个 NPC 子类 | 通用基类的价值要靠第二个子类才能验证；目前只有地黄龙一个，它是"基类能否只剩 50 行"的证据，但还不能证明"复制成本低"。 |
| — | 一次性表情的两个**已接受残留**（10-14） | ① 生命周期内**没人渲染过**的那条一次性表情会残留 ⇒ 下次有人靠近时重播一次、随后自愈（CG 场景不成立：CG 期间相机锁在末身上且锁输入）；② 已接受风险的入口比"改装客户端"更宽 —— **资源包**即可改 `animation_length` 从而影响到期时刻，且 `PENDING` 是后到者胜。**两条都不影响存档数据，不修**。 |

### 10.3 明确不做的事

- **剧情分支 / 任务状态机 / 好感度 / 条件解锁** —— 不是本系统的定位（§5.1）。
  需要这些时应换用第三方对话框模组；本系统的让路机制是 `enabled = false`（§5.7）。
- **游戏内对话编辑器** —— 数据文件是唯一的编辑入口。
- **为 NPC 加配置开关** —— 见 §七「不受配置控制的部分」。
- **自研任何加速来源** —— 奔跑由外部效果经移速属性体现（决策 25）。

### 10.4 未建立测试集的老问题

本模组**没有 `test` source set**（`src/test` 不存在），因此本系统全部验收依赖：

1. `.\gradlew.bat build --console=plain` 必须 BUILD SUCCESSFUL；
2. 静态探针（如"源码中不应再出现 `turnTo|setFacing|NpcTurnGoal|maxTurnPerTick` 等符号"）；
3. **实机运行验收**（唯一能发现移速/动画/转向类问题的环节）。

这是项目级的现状而非本系统的选择；引入测试集是独立的、更大的工程决定。

---

## 十一、历史文档与处置状态

> **本文件是 NPC 系统的唯一权威文档。** 下列文档**全部保留在仓库中**，
> 作为决策过程与失败记录的历史存档；与本文冲突时**以本文与当前源码为准**。

### 已被本文整合的文档（保留，不再维护）

| 文件 | 内容 | 处置状态 |
|---|---|---|
| `docs/plans/2026-09-20-npc-dialogue-design.md` | 对话系统首版设计（客户端版） | **设计已整体反转为服务端权威**（决策 3）。保留其"界面三段状态机""简化三条前提"部分 |
| `docs/plans/2026-09-20-npc-dialogue-plan.md` | 上述设计的实施计划 | **已执行完毕**（✅），过程记录 |
| `docs/plans/2026-09-25-npc-dialogue-data-driven-design.md` | 对话数据从 `assets/` 迁到 `data/` 的设计 | **已实现**（`d7849e7`）。本文 §5 的正文来源 |
| `docs/plans/2026-09-25-npc-dialogue-data-driven-plan.md` | 上述设计的实施计划 | **已执行完毕** |
| `docs/plans/2026-09-21-dihuang-loong-npc-design.md` | 地黄龙首版设计（无 AI 雕像 + 无敌不可推动） | **部分被取代**：`isNoAi()` 方案已推翻（决策 8），R9 已结案（§10.1）。保留其资产调研与风险清单 |
| `docs/plans/2026-09-25-dihuang-loong-ai-design.md` | 地黄龙 AI 设计（D16–D31） | **§四/§五已被取代**（自研转向能力已删除，决策 19）；其余各项已并入本文 §3、§4 |
| `docs/plans/2026-09-25-dihuang-loong-ai-plan.md` | 上述设计的实施计划 | **作废**（转向能力已删除） |
| `docs/plans/2026-09-25-npc-base-class-design.md` | 通用基类设计（D32–D47） | **已实现**。其中"移速补偿"与"冲刺状态"两项已修订（决策 20、25） |
| `docs/plans/2026-09-25-npc-base-class-plan.md` | 上述设计的实施计划 | **已执行**（`dc0d763`），已被后续工作取代 |
| `docs/plans/2026-09-25-npc-vanilla-ai-design.md` | "尽量用原版机制"的裁定文档（D48–D57 + R-impl-2） | **已实现 + 实机通过**。本文 §3 的正文来源 |
| `docs/plans/2026-09-25-npc-vanilla-ai-plan.md` | 上述设计的实施计划（T1–T12） | **T1–T9 已完成并验证；T10–T12 见 §10.2** |
| `docs/plans/2026-09-27-npc-state-system-design.md` | 状态系统设计（互斥枚举 + 落盘 + 指令面重构） | **部分被取代**：`SITTING`/`DANCING` 两态与 `isMovementMode()` 已随表情系统删除。落盘判据、四种还原入口、指令面思想仍有效 |
| `docs/plans/2026-09-27-npc-state-system-plan.md` | 上述设计的实施计划 | 已执行（`3c85d6c`）；本文 §3.6/§3.7 的正文来源之一 |
| `docs/plans/2026-09-29-npc-emote-system-design.md` | **表情系统 + 攻击动画层**设计（含 `hold_on_last_frame` 等实机结论） | **已实现**（`a679791` … `a82dc3a`）；本文 §3.6/§3.7/§六 的正文来源之一 |
| `docs/plans/2026-09-29-npc-emote-system-plan.md` | 上述设计的实施计划（T1–T13 + 三个探针脚本） | **已执行完毕**，含"实施记录"与三处偏离 |

### 相关但不在整合范围的文档

| 文件 | 关系 |
|---|---|
| `docs/天灾维度总设计.md` | **格式范本**。本文的章节结构、决策记录写法、"以源码为准"的声明方式均照此办理 |
| `docs/龙宫维度总设计.md`、`docs/龙宫天空渲染总设计.md`、`docs/自制龙之生存技能总设计.md` | 同类"总设计"文档，可作交叉参考 |

### 阅读顺序建议

- **要改 NPC 行为** → §3（基类）→ §3.4（身朝，最容易踩）→ §九 决策 10–23；
- **要加对话内容** → §5.2（格式）→ §5.3（加载与日志）→ §5.7（失败模式）；
- **要接第二个 NPC** → §3.8（可覆写的默认值）→ §4.3（注册点清单）→ §10.2；
- **要复现验收** → §10.4（三步验证流程）。

---

## 十二、多人兼容：私有分身（2026-10-01）

> 设计：`docs/plans/2026-10-01-multiplayer-npc-design.md`（D1–D21，已批准）
> 计划与执行记录：`docs/plans/2026-10-01-multiplayer-npc-plan.md`

**问题**：本模组的 NPC **可以移动** ⇒ 单人时"剧情让 NPC 走开"没问题，多人时却把**共享实体**的位置
当成了某个玩家的剧情状态 ⇒ 其他玩家的剧情推不动。
**根因不是"NPC 会动"**，而是"剧情需要的那部分状态是**每人一份**，承载它的实体却只有一份" ——
对话按**实体类型**查表、回复可见性按**玩家**判（`NpcDialogueStage`），而位置/路线/表情挂在**实体**上。

### 12.1 分类规则：按"这个实体承载谁的状态"

> 以下两节保留初版设计。当前锚点可见条件及序章通关判据见[修订 rev 26](plans/2026-12-27-npc-legacy-visibility-design.md)。

| 类别 | 定义 | 可见性 |
|---|---|---|
| **公共锚点**（`owner == null`）| 承载**零玩家状态**，永不因某个玩家的剧情而移动 | 对"尚未获得剧情起点进度"的玩家可见 |
| **私有分身**（`owner != null`）| 承载**恰好一个玩家**的全部剧情状态 | 只有主人可见、可交互；且主人须已进入剧情区间 |

**不变量**：任一玩家眼里，同一类型的 NPC 永远**恰好只有一个**（未开始 ⇒ 锚点；已开始 ⇒ 自己的分身）。

### 12.2 两个实现地基（都用原版机制）

- **可见性 = 覆写 `Entity#broadcastToPlayer(ServerPlayer)` 的纯函数**（`NpcEntity#visibleTo`）。
  `ChunkMap.TrackedEntity.updatePlayer`（`ChunkMap.java:1327-1343`）每个追踪周期逐玩家调用它：
  返回 false ⇒ 对该玩家 `removePairing` 且永不 `addPairing` ⇒ 该玩家客户端上**实体根本不存在**
  （无渲染、无碰撞箱、无法右键），且**零自定义网络包、零客户端改动**。
  ⚠️ 它每周期对范围内每个玩家都调 ⇒ **不得写实体字段、不得发包**（有守卫钉住）。
  ⚠️ 不要误用 `isInvisibleTo`：那只是渲染层。
- **事实来源 = 玩家自己的原版进度** ⇒ 不新增任何每玩家持久状态。

### 12.3 数据驱动：`npc_story`

`data/beloong/beloong/npc_story/<实体类型路径>.json`（**按实体类型命名**，与 `npc_dialogue` 同构）：

```jsonc
{ "start_advancement": "beloong:npc/root", "end_advancement": "beloong:npc/2_1",
  "spawn": "anchor", "cg": "mo_entrance",
  "lifetime_ticks": 72000, "clear_on_logout": false,
  "lease":     { "ticks": 72000, "keep_after_finish": true,
                 "warn_text": "§e你的这段剧情还剩 %s 秒，超时会从龙宫入口重新开始" },
  "dimension": { "host": "beloong:loong_palace", "enforce": true } }
```

- **存在声明式 + 演出事件式**：分身"该不该在"由进度区间声明，一个对账器让世界与声明一致（幂等、自愈）；
  登场 CG 由"起点进度**被获得**"这一事件驱动 —— **已经播过的标记就是那个进度本身**，不必新增状态。
- 生成时机 = **起点进度获得的那一刻**（`root` 由位置触发自动发放）。必须在**第一次对话之前**：
  路线指派靠 `LastDialogueNpc`（玩家最近对话过的实体）解析目标。
- 生成位置 = **锚点的位置与朝向** ⇒ 玩家视角"那只 mo 一直在原地"，切换无感。
  找不到锚点 ⇒ 身前 4 格 + WARN（⚠️ 不能放脚下：`CgContext.of` 遇方向退化会返回 null ⇒ CG 中止）。
- `cg` 解析失败只 WARN，**不影响分身生成**（生成与演出解耦）。

### 12.4 租约与清理

| 轴 | 字段 | 默认 | 说明 |
|---|---|---|---|
| 时间 | `lifetime_ticks` | 72000（1 小时）| `-1` = 永久；⚠️ 不用 0 表示永久 |
| 会话 | `clear_on_logout` | false | **退出即清**（名字就是这个意思；真正的兜底是时长）|
| 空间 | `required_dimension` + `dimension_grace_ticks` | 省略=不限 / 1200 | 离开维度超过宽限才清 ⚠️ 没有它，在龙宫死一次就会被判成弃坑 |
| 终态 | `keep_after_finish` | **false** | 通关（获得 `end_advancement`）后是否保留分身。**默认 false = 通关即回收**，此时公共锚点重新对该玩家可见（观感连续：锚点就在剧情把 NPC 送回去的位置）。⚠️ 短剧情要"结尾它坐在那里"的观感（D6）必须**显式写 true** —— 模组自带的 `mo.json` 就是如此 |

- **撤销 = 沿 `end_advancement` 的父链走回 `start_advancement`**，逐 criterion 撤
  （照原版 `AdvancementCommands.java:448-458`；`PlayerAdvancements` 只提供按 criterion 的 revoke）。
  实测链严格线性：`root ← (无)`、`1_1 ← root`、`2_0 ← 1_1`、`2_1 ← 2_0`，无兄弟。
- **是否撤回由"是否已完成"决定**（D16）：进行中 ⇒ 清理 **且** 撤回；已完成 ⇒ 只清理。
  否则通关玩家会被一小时到点打回起点。
- **清理与撤回必须原子**（D15）：只做一半 = 软锁（有进度没分身）或"同时看到两个"。
- **`已获起点但无分身` ⇒ 统一按"剧情重新开始"（D21）**：撤回整条链，玩家回入口重获起点。
  ⚠️ 不可改为"就地补生成"：中期阶段补一只站入口的分身 ⇒ 两条回复都不显示 ⇒ 卡死。
- 到期前由 `Config.NpcStory.expiryWarningTicks`（默认 30 秒）给玩家 actionbar 提示。

### 12.5 相关文件

| 位置 | 内容 |
|---|---|
| `npcstory/NpcStory` / `NpcStoryLoader` | 声明 + 加载（未知名拒绝、未知实体类型拒绝、`lifetime_ticks < -1` 拒绝）|
| `npcstory/NpcStoryHandler` | 事件路径（生成 + CG）+ 声明路径（对账）+ 清理/撤回 |
| `entity/NpcEntity` | `BeloongOwner` / `BeloongBornAt` / `BeloongExpireAt` / `BeloongOutsideSince` + `broadcastToPlayer` / `visibleTo` |
| `data/beloong/beloong/npc_story/mo.json` | 末的剧情声明 |
| `command/MynpcCommand` | 解析 `/beloong mynpc <类型>` 的归属目标；动作由 `NpcCommand` 共用。|
| `Config.NpcStory` | 总开关 / 巡检间隔 / 到期提示提前量 |
| 语言键 | `beloong.configuration.npcStory*`、`beloong.npc.story.expiring` |

⚠️ 旧的 `cg/MoEntranceTrigger`（"在玩家 ±48 格内就近搜一只末当演员"）**已删除**：
演员改为按需构造，那两类问题（找不到就不播、可能挑到别人的分身）随之消失。

### 12.6 让内容作者驱动"自己那只"：`/beloong mynpc`

ChatBox 的选项 `click` 是以**玩家**身份执行命令的，而地图作者能用的选择器都表达不出"属于我的那只"：

| 手段 | 为什么不行 |
|---|---|
| `@n[type=beloong:mo]` | 原版"**最近**实体"（`EntitySelectorParser.SELECTOR_NEAREST_ENTITY`）⇒ 可能选中**别人的**分身，也可能选中那只**对玩家不可见的公共锚点**（玩家刚获得起点进度时分身就生成在锚点原地，两者同坐标）|
| `@s` | 会被 NPC 选择器的类型过滤 过滤掉（`@s` 是玩家）|
| `/beloong route <名>` | 靠 `LastDialogueNpc`（最近对话过的 NPC）⇒ 在"跟 A 说话却要动 B"时必然指错 |

⇒ 玩家作用域的入口是 **`/beloong mynpc <实体类型> <动作>`**，动作见第六节。
解析规则是 `type == X ∧ BeloongOwner == 执行者 UUID` —— O(实体数)、**不依赖对话历史**、
**结构上不可能选中公共锚点**（锚点没有归属）。一只都没有时**明确报错**，绝不退化成"最近的那只"。

⚠️ 它必须与 `npc` / `route` **平级**（`beloong` 的直接子字面量）：`npc` 之后第一个节点是实体参数，
把字面量放在同一位置会构成同名歧义（见 `RouteCommand` 的类注释）。
⚠️ 该族的解析只查**执行者当前维度**；跨维度 `tp` 刻意不做（需要时另设计，不要顺手加 `teleportTo` 分支）。

### 12.7 离线结算与"报错不静默"（2026-10-01）

**离线结算**：对账器的巡检**不再以"玩家在线"为前提** —— 它遍历 `owner → 分身` 表里的每个 owner，
在线者走完整判定表，**离线者只判租约到期** ⇒ 删分身（日志 reason = `timeout_offline`），**不撤进度**。
进度留给该玩家**下次登录**：那时"已开始 ∧ 无分身"会走 12.4 的 D21 分支撤回整条链，而"已通关者永不重置"
（12.4 的 C1 修复）保证通关玩家的进度不被误撤 ⇒ **整个过程不需要任何每玩家持久状态**。
这一步的意义：龙宫这类**常加载维度**里，弃坑玩家的分身在主人离线时**照样 tick** —— 离线结算把它们收掉，
上限从"无界"变成"在线玩家数 + 最近一个租约内下线过的人数"。

⚠️ 两个前提：① 剧情必须写 `dimension.host`（否则 0 人在线时巡检无维度可扫，离线结算对该剧情不生效）；
② `lease.ticks` 必须是**有限值**（`-1` 永久 ⇒ 没有到期时刻 ⇒ 离线结算永远不会发生）。
⚠️ `keep_after_finish: true` 的剧情**整条跳过离线结算**（离线判不出"是否已通关"，而 true 的意义正是
"通关后永久保留" ⇒ 宁可不清理也不误删）；这类剧情的中途分身仍在**登录时**被清。

**报错不静默**：凡是服务端查得到的，一律**加载期硬校验、错就拒绝整文件**，并点名到"哪个分组里的哪个键"：

| 检查 | 失败后果 |
|---|---|
| 未知字段（**递归到每一层**） | 拒绝；命中旧版平铺写法时 ERROR 还会附**迁移提示**（`lifetime_ticks` ⇒ `lease.ticks`）|
| `ticks < -1` · `warn_before_ticks < 0` · `grace_ticks < 0` · `warn_text` 空串 · `warn_key` 非法 id | 拒绝 |
| 逻辑矛盾：`enforce: true` 无 `host`；永久租约却显式要到期提醒 | 拒绝 |
| `dimension.host` 指向不存在的维度 | 拒绝（加载期按 `LEVEL_STEM` 查；registry 由 `AddReloadListenerEvent` 提供）|
| `start_advancement` / `end_advancement` 不存在 | **加载后第一轮巡检**报 ERROR（进度与我们在同一次重载里加载、且重载是并行的 ⇒ 加载期不保证查得到）|
| `cg` 名不存在 | 加载期报 ERROR，但**剧情照常加载**（D9/D12：坏 CG 数据不毁剧情）|

**唯一物理上无法硬报错的一类**：`warn_text`/`warn_key` 指向的**语言键是否存在** —— `lang` 是**客户端**资源，
服务端拿不到。写错时玩家屏幕上会直接出现原始键名（这是刻意保留的暴露方式）。想绝对不出错就写 `warn_text`。

**提醒的两级数据驱动**：两条提醒的**提前量**（`warn_before_ticks`）与**文案**都在各自的分组里；
文案优先级 = `warn_text`（字面，`%s` 填剩余秒数）⇒ `warn_key`（翻译键）⇒ 模组内置默认键（中性措辞，不含地名）。

⚠️ **键是客户端解析的** ⇒ 数据包用的 `warn_key` 必须存在于**客户端**的语言文件里，否则玩家屏幕上会出现原始键名。
本模组与整合包的做法：`beloong.npc.story.mo.expiring` / `beloong.npc.story.mo.outside_dimension` 两个键写在（⚠️ 2026-10-14：该语言键与对应规则已删除，此处为历史描述）
**模组**的 `assets/beloong/lang/{zh_cn,en_us}.json`（随 jar 分发 ⇒ 任何装了模组的客户端都能渲染）；
整合包若要改措辞，在自己的 `kubejs/assets/beloong/lang/` 下写**同名键**覆盖即可（语言按 key 合并）。
两份 `npc_story/mo.json` 都把**可写字段显式写出**（不依赖缺省），差别只在有意为之的那一项：
模组自带的那份 `lease.keep_after_finish: true`（保住 D6），整合包那份为 `false`（曾参与离线结算（该机制已于 2026-10-14 删除））。

### 12.9 开场流程（2026-10-14）

**目标**：把"开场"从**环境副作用**（走进坐标盒就获得 `root`）改造成**受控流程**，
并把"登场 CG 是否放过"交给一个明确的进度（不再依赖不可控的动画重播）。

**进度拓扑**（父链必须真连 —— 撤回是沿 `parent()` 上溯逐级执行的）
```
root ─ 1_0 ★「末的登场」 ─ 1_1 ─ 2_0 ─ 2_1 ─ 3_0 ─ 3_1 ─ 4_1 ─ 5_1
```
`root` 的触发已由 `minecraft:location` 改为 **`minecraft:impossible`**（只能由代码授予）；
`1_0` 由 **CG 播放完成时**授予（`CgAnimation#completionAdvancement` + `CgCompletionHandler`）。

**流程**
```
进入游戏 →（等 npc_story.prologueDelaySeconds 秒）→ **玩家本就在龙宫**（不在则序章不介入）
  → 不在入场落点附近 ⇒ 送回**同维度内**的入场落点（下一轮继续）
  → 同一 tick 确保锚点处分身存在 → 授予 root → 播登场 CG（闸门：尚未获得 1_0）
  → CG 播完 ⇒ 授予 1_0 → 玩家右键分身（窗口 [1_0,1_1)）→ 第一段对话 → chatbox ⇒ 授予 1_1 → 后续不变
```

| 用途 | 判据 |
|---|---|
| 序章触发（授予 `root`）| **玩家位于剧情声明的维度**（`host`）∧ `tickCount ≥ 配置秒数` ∧ 尚未获得 `1_0` ∧ **分身已建成**（顺序不能反）|
| 播 CG | 尚未获得 `1_0` |
| 第一段对话可见 | `[1_0, 1_1)` |
| 私有分身可见 | 已获得 `root`（且未进入通关回收态）|
| **锚点可见** | **任何人都不显示**；开启调试视角的玩家例外 |
| 剧情重置 | 撤到 `root`（全撤，含 `1_0`）⇒ 回龙宫即**重新开场 + 重播登场 CG**（这是设计）|

**⚠️ 两条铁律**
1. **先确保分身，再授予 `root`**（同一 tick）—— 否则"已开始却没有分身"会被对账器的 D21 分支反复撤回
   ⇒ 授予/撤回抖动 + 日志刷屏。
2. **CG 的完成授予"开始过就一定拿到"**（用户裁定）：正常播完按时长授予；预检未过/发包失败**当场**授予；
   播放途中掉线由 `CgCompletionHandler` 立刻补授；服务器关停丢掉的待授予项由序章在下次登录按
   "有 `root` 却没有 `1_0`"补授 ⇒ **流程永远不会卡在"第一段对话打不开"**。

**★ 位置规则（2026-10-14 两次实机改判后的最终形态）**
- **绝不跨维度拉人**：玩家不在剧情声明的维度 ⇒ 什么都不做（本处理器**不出现** `getLevel(...)` 查找、
  不用 `Spawn` 型落点、目标维度恒为 `player.serverLevel()`）⇒ 结构上不可能把别的维度的玩家拉回来；
- **但同维度内必须送回起点**：剧情从头开始时，若玩家不在入场落点附近（XZ ≤ 4 格）就先送回去 ——
  否则新分身生成在锚点、CG 机位围着锚点算，而人在半路 ⇒ 出现"在别处看过场""CG 结束够不到分身"✗；
  ⚠️ 落点**不是锚点本身**（CG 有预检"观察者水平压在目标头顶 ⇒ 放弃"，传到锚点上会让 CG 不播）。

**★ 剧情可跳过**：玩家离开龙宫 ⇒ 序章什么都不做；
**租约到期**才清理（删分身 + 撤进度）。⚠️ 本节写于"离开=跳过"时期，**已被 §12.10 取代**：
离开龙宫**不再有任何即时清理**（详见 §12.10）。
`1_0` 的补授（关服打断 CG 的兜底）**也要求玩家在该维度里**。

**性能**：序章挂在 `ServerTickEvent.Post` 上，但**每 20 tick（1 秒）才真正扫一次**，
且判据**先便宜后贵**（状态 ⇒ 维度 ⇒ 进度）⇒ "不在剧情维度"的玩家只付一次比较；
每玩家每 tick 的期望成本≈0（远低于对账器（S1 之后已不再全量扫描；只有 ensureDouble 找不到锚点时会回退一次）

**调试指令** `/beloong npcdebug`：切换执行者自己的**调试视角** —— 看得见**所有** NPC
（含永不显示的公共锚点、以及别人的分身），但**不能交互**别人的分身（交互闸门不变）；
开关保存在玩家的 `getPersistentData()` 中，指令需要 OP 2 级权限。
它的主要用途是**让整合包作者校对锚点位置**与分身系统是否正常。

### 12.8 NPC 不可被移动（2026-10-13）

✅ **实机验证：2026-10-13 全部通过**（四条入口逐条验证；含两条**反向验证** —— 指令仍能移动 NPC、
钓竿失效的同时右键对话照常 ⇒ 证明没有误伤 `canChangeDimensions` 与 `isPickable`/准星选取）。

**设计目的**：NPC **绝对不能被玩家移动** —— 只能站桩，或按设定好的路线走。
限定条件：**生存模式、无作弊**；创造模式与指令**允许**移动它（剧情/管理需要）。
做法全部是**纯模组侧覆写/事件**，**零 Mixin**（用户明确要求不改原版代码）。

| 入口 | 实现 | 依据 |
|---|---|---|
| 原版/第三方**右键交互** | `NpcDialogueHandler` 对 `NpcEntity` 目标 `setCanceled(true)`（**早于**客户端早退、**两侧**都取消）| `Player.java:1720`/`:1765` 检查取消 |
| **牵引** | `NpcEntity#canBeLeashed()` 恒 false | 上绳唯一闸门 `Entity#interact`（`Entity.java:2026`）→ `canHaveALeashAttachedToIt()` = `canBeLeashed() && !isLeashed()`（`Leashable.java:33-35`）|
| **传送门** | `NpcEntity#canUsePortal(boolean)` 恒 false | `handlePortal`（`Entity.java:2274`）|
| **投射物**（含钓竿）| `NpcEntity#canBeHitByProjectile()` 恒 false | `Projectile#canHitEntity` 第一句（`Projectile.java:257-258`）|

⚠️⚠️ **两个"千万别碰"**（后续维护者最容易顺手"修"错的地方，守卫 ⑱ 已钉住）：

1. **不要改用 `isPickable()` 去挡投射物** ✗ —— 它同时是**客户端准星选取**的依据
   （`Entity.java:1663-1667`）⇒ 改成 false 之后玩家**根本点不到 NPC**，右键对话直接废掉。
   要用 `canBeHitByProjectile()`（它只影响投射物能否命中）。
2. **不要用 `canChangeDimensions()` 去挡传送门** ✗ —— 它在 `handlePortal` 的 `:2281`，
   位于**目标解析之后** ⇒ 覆写它会把**创造模式、`/execute in … run tp` 之类指令、以及模组的强制传送
   一起挡掉**，而需求明确要求"指令仍可移动 NPC"。只需覆写 `canUsePortal()`。

**已经被既有防护覆盖的**（无需改动）：走进去撞/被 mob 推（`isPushable()=false`）· 近战击退
（`KNOCKBACK_RESISTANCE=1.0`）· 爆炸位移含风弹（`EXPLOSION_KNOCKBACK_RESISTANCE=1.0`）·
箭与三叉戟的击退（击退写在 `if (entity.hurt(...))` 之内 + 我们无敌）· **船与矿车的原版碰撞筛选**
（两者都用 `EntitySelector.pushableBy`，它会排除不可推动的 NPC）·
徘徊/被食物引诱/受惊逃跑（目标表里没有这些 goal）。

**明确未处理**（排查过、评估后暂不做，留档）：

| 项 | 现状 / 若要做需要的钩子 |
|---|---|
| **药水效果** | `addEffect` 与 `forceAddEffect` 都走 NeoForge 的 `MobEffectEvent.Applicable`（`CommonHooks.java:1548-1550`，带 source）⇒ 用它 `setResult(DENY)` + 给自家指令开一个**单 tick 许可**（全局唯一加效果处在 `NpcCommand#effect`）。⚠️ 硬约束：原版 `/effect give` 与"玩家扔喷溅药水"在该事件里**无法区分** ⇒ 只能二选一。✅ 残留风险低：本轮挡掉投射物后，原版唯一的漂浮来源（潜影贝子弹）与风弹的风充能**一并被挡** |
| **活塞/粘性活塞** | `PistonMovingBlockEntity#moveCollidedEntities`（`:152-195`）**不看任何实体标志** ⇒ 原版**没有**官方钩子，要挡只能自己发明（"被活塞位移后复位"），代价需单独设计 |
| **流水/岩浆流** | `Entity#isPushedByFluid()` 默认 `true`（`:2848-2850`）⇒ 覆写即可挡（注意同一条判定可能也管气泡柱，待确认）|
| **`FloatGoal` 的水中自我游动** | 与本类的"站桩"目标冲突；去掉该 goal 会让落水沉底（观感变化）|
| **挖掉脚下导致的掉落** | 纯世界机制，是否算"被玩家移动"待定 |

## 附：本文与旧文档的编号对照

旧文档的决策编号（D1–D57、对话系统 D1–D33、风险 R0–R18）**不在本文中续用**。
本文 §九 是重新按主题编排的 54 条。需要追溯某条决策的原始讨论时，
按上表进入对应旧文档；**若两者冲突，以本文与源码为准。**

### 12.10 对账机制重写（2026-10-14）

**起因**（实机 + 日志实证）：未完成流程离开龙宫后，进度 **15 秒内被撤回且无任何提示**，
而私有分身**没被销毁**（区块卸载时只是被存档）⇒ **进度与实体分家**；回到龙宫后玩家被送回原点、
CG 却播在旧分身上。日志里 `has the start advancement but no double` ×6，而 `reason: outside_dimension` ×0（⚠️ 2026-10-14：该语言键与对应规则已删除，此处为历史描述）
—— 说明是 **D21**（"扫不到分身 ⇒ 重置"）撤的，而"离开维度"那条分支**从未执行**。

**新对账器的判定表**（只留两条清理）

| 判定 | 处置 |
|---|---|
| 重复分身（同一 owner 多只）| 保留最新（并列取离玩家最近），其余删除 · **不撤** |
| 孤儿（有分身 ∧ 玩家未开始）| 删除分身 · **不撤** |
| 通关（`finished`）| `keep_after_finish=false` ⇒ 删除 · **不撤**（玩家此后看到的是**空场**：锚点对有剧情声明的实体恒不可见）|
| **租约到期** | 删除分身 **+ 撤回整条链** ← 会撤进度的路径之一（另一处是 clear_on_logout） |
| 主人离线 | **一律不动**（纯乙）：撤进度需要在线玩家，删分身不需要；趁离线删就会留下"只有删除、没有撤回"的卡死态 |

**中心不变量**：**「撤回进度」与「删除分身」永远成对**。实现上是结构性的：`revokeStory` 全仓只有
**1 个调用点**，就在 `removeDouble` 内部（守卫 15.6-③ 把调用点位置钉死）。
⚠️ 失败路径也守：`revokeStory` 返回 false（父链走不到起点）时**不删分身**、记 ERROR、直接返回（审查 C1）。

**删除的两条路径**（以及随之作废的机制）
- ~~离开剧情维度超过宽限 ⇒ 重置 + 销毁~~（连同提醒、`NpcEntity.outsideSince` 及其 NBT 键）
- ~~扫不到分身 ⇒ 重置 + 销毁~~（D21，连同 `searchTrustworthy` / `MISSES_BEFORE_RESET` / miss 计数）
- ~~离线结算~~（`settleOffline` / `skipOfflineSettlement`）

**语义变化**：**离开龙宫 = 暂停**（不再是"跳过"）：进度与分身都保留，回来接着走；
"从头开场"此后只由**租约到期**或**手动撤进度**触发。

**租约的时间基准**（已查证）：`MinecraftServer.tickChildren` 遍历所有维度逐个 tick、**没有"空维度不 tick"的闸门**；
`ServerLevel.tickTime()` 只看构造期标志、**不看玩家**；龙宫维度类型是 `natural: true`
⇒ **玩家离开后龙宫时间照走 ⇒ 租约照常计时**（只是"检查"要等分身被加载时才做得到）。

**★ 租约续约（D10/D11）**：玩家获得"里程碑进度"时把租约重置为完整一段。
- 里程碑 = **剧情链上 `start` 与 `end` 之间**的进度（两端点不算；`1_0` 计入）
- 时长取自该剧情自己的 `lease.ticks`（`story.expiryAt(now)`）——**不硬编码**
- 开关 `lease.renewal` **缺省开**，模组 `mo.json` **显式写**；可选 `renew_advancements` 覆盖推导
- 效果：**积极推进 ⇒ 不被误清；离开/发呆 ⇒ 不续约 ⇒ 租约自然到期 ⇒ 删 + 撤** ⇒
  "跳过剧情的会被清掉"不再需要任何激进逻辑

**性能（S1 · S2 · A1）**
- **S1 实体注册表**（`npcstory/LoadedNpcIndex`）：对账器的实体来源从"该维度**全部**已加载实体"
  （含掉落物/弹射物/怪物）换成"个位数 NPC"。正确性**不依赖** leave 事件（读取时过滤 `isRemoved()`，
  卸载路径打的就是这个标记）；⚠️ join 处理器**零世界交互**（该事件的 javadoc 警告会导致区块加载死锁）；
  `ensureDouble` 找锚点时若索引里没有则**回退一次全量扫描**（宁可慢一次也不漏锚点）
- **S2 进度状态缓存**：放在 `NpcDialogueStage.stateOf`（`isEarned` 与 `visible` 的共同收口，
  而 `isEarned` 会被 NPC 可见性在"每个追踪周期 × 范围内每个玩家"调用）；TTL 20 tick；
  我们自己授予/撤回后**必须显式失效**（序章 / CG / 撤回 三处）
- **A1**：被 S1 吞掉（一次遍历覆盖所有剧情，不再每条各扫一遍）

**已知取舍**
1. 分身被外部删掉（`/kill`、世界数据损坏）⇒ 无自动恢复 ⇒ 玩家停在"有 `root`、无分身"状态，需人工处理
   （⚠️ **正确的人工做法是撤整条链**；只撤 `root` 会留下"有 `1_0` 无 `root`"，而序章现在把这种情况
   也当作"需要从头开场"⇒ 会自愈，但撤整条链更干净）
2. 玩家永不再上线时，其过期分身会一直留着（**只对主人可见** ⇒ 不影响他人；管理员可 `/kill`）

## 十六、2026-12-04 修订（rev 1）｜开场、超时重开与自动注视

状态：已实施，待实机验收。此节取代前文的「入口附近跳过传送」「超时后自动开场」及「剧情锚点始终隐藏」等旧口径。 [设计文档](plans/2026-12-04-npc-story-prologue-retry-design.md) · [实施计划](plans/2026-12-04-npc-story-prologue-retry-plan.md)

- 首次开场与锚点重开共用传送流程。首次按客户端就绪等待 3 秒，锚点右键直接开始准备。每轮先锁玩家输入并传送到入口。客户端确认落位且看到分身后启动 CG，由 FDLib 实际接管时解除准备锁。
- 未通关时分身超时，撤回进度并删除分身。重开资格按玩家和剧情类型持久化，锚点对有资格的玩家可见。离线时巡检到期的分身先删，主人上线后再撤回并写入资格。
- 私有分身的自动注视只选择主人，无主 NPC 使用原版最近玩家规则。演出期间只暂停参与 NPC 的自动注视，并清理该目标遗留的注视请求。演出结束后恢复自动注视。

## 十七、2026-12-04 修订（rev 2）｜移除开播前的输入锁

首次开场仍从客户端就绪起等 3 秒，重开仍由右键锚点触发。两条路径都向入口传送一次并朝北。到达后可正常移动和转视角，直到 FDLib 接管。客户端只确认演出分身已经加载。序章使用入口落点计算机位方向，客户端通过公开接口确认 CG 已开始。 [开场设计及修订](plans/2026-12-04-npc-story-prologue-retry-design.md)

## 十八、2026-12-05 修订（rev 3）｜审查二次修复与高速寻路

已实施，待游戏内验收。此节更新前文的对话包、离线超时、CG 演员占用和移动结果规则。 [配套设计](plans/2026-12-04-npc-review-fixes-rev2-design.md) · [实施计划](plans/2026-12-04-npc-review-fixes-rev2-plan.md)

- 对话回复绑定玩家、维度、实体和打开时的可见选项。一次提交关闭本次会话，后续路线的最近对话对象来自受理成功的选项。新版对话包需要客户端与服务端使用相同版本。
- 离线结算按玩家、剧情和当前轮次核对演员。已确认通关的分身按声明保留，缺少可靠轮次的旧待撤回记录保留进度并记录诊断。跨维度得到起点后，在宿主维度处理明确登记的创建请求。内置末的序章在加载期要求已注册的 CG，超时仍由锚点右键重开。
- 同一演员只参加一场独立 CG。一次性表情只接受实际追踪者中有资格的一份时长上报。CG 结束时，缺少到期计划的本场动作会被清理。
- 路线只取消自己下发的移动，失败最多每 20 tick 重试一次，受阻后保留路点。飞行终点按三维距离判定，地面保留水平到位规则。导航按实际位移补判已越过的原版节点，保持原有速度和数据路线半径。

## 十九、2026-12-05 修订（rev 4）｜路线达到重试上限后停止

本节更新 rev 3 的路线受阻和地面路点判定。失败续路至少间隔 20 tick，当前路点连续 5 次无进展后终止路线，记录一次 `WARN`，并保持终点动作未触发。日志包含 NPC UUID、路线 ID、从 1 开始的路点序号及坐标。累计期间取得进展会清零计数，终止后可以手动重新指派路线。

地面路线的路点沿用 2 格高度容差，爬升会计入进展。地面单点 `move` 继续按原有水平距离判定。 [设计修订](plans/2026-12-04-npc-review-fixes-rev2-design.md) · [实机验收](plans/2026-12-04-npc-review-fixes-rev2-plan.md)

## 二十、2026-12-16 修订（rev 5）｜剧本、交谈入口和引导

用户决定将正式分支对话收回化龙核心，以免每段带路都要从对话跳到 ChatBox 再写命令。此节取代旧章节中对已迁移角色的「只用右键」「由起止进度决定选项」「ChatBox 执行路线」三项说明。保留未迁移角色的旧格式。已编译部署，未游戏验收。

- 剧情与交谈使用同一个服务端数据目录 `data/<namespace>/beloong/npc_script/`。剧本由整合包提供。开场、演员分身、超时重开继续沿用 `npc_story`。玩家的每条线单独保存幕名和本轮记录。公开进度只作兼容、历史条件和旧档来源。管理员撤销序章根进度仍属于显式重开。
- 角色匹配先看实体种类和标签，再看归属、距离、视线和话题。靠近键与右键各自配置。交谈由服务端按段下发。界面回传段落编号和可见选项序号，不能指定动作、目标或命令。协议更新后多人两端需同时更新。
- 新序章的两次必经到场要求末的路线结束且玩家在区域内。首段石碑只等本幕使用，末的到达仅触发传音。超时的旧轮次不能回写新书签。原神参考图用于调整选项左端、图标、遮罩及文字布局。
- [剧情设计](plans/2026-12-16-npc-story-stages-design.md) · [剧情实施记录](plans/2026-12-16-npc-story-stages-plan.md) · [交谈设计](plans/2026-12-16-npc-dialogue-interaction-design.md) · [交谈实施记录](plans/2026-12-16-npc-dialogue-interaction-plan.md) · [数据与手动验收](NPC剧本使用与验收.md)

## 二十一、2026-12-16 修订（rev 6）｜序章与对话实测修复

按作者实测反馈与[审查记录](reviews/2026-12-16-npc-v3-code-review.md)修订。取代 rev 5 关于旧进度推断、石碑判定和传音结束的说明。暂缓立绘。新档从本轮 CG 提交开始，正常退出重进沿用持久化幕和轮次。

- 剧本、角色及路线共同校验，以同一份数据供服务端查询。原版进度依赖在加载时核验。按入口与段落跳转检查静态可达性，动态条件仍需作者验收。
- 由本轮分身和当前幕持有路线，实际到达终点才写入回执。目标坐标变化后重新核对，受阻可重试，已到达就等待玩家。到期分身停止推进及续期，沿用既有超时结算。
- 激活石碑需要本幕使用指定底座或上半块，排除潜行编辑，并由 Waystones 确认该玩家已激活。提前获得公开进度不替代这些要求。
- 协议 4 的交谈请求区分按键和右键。对话期间收回候选，关窗后重新同步。只绑定已选择话题的幕，未选择支线的变化不会中断当前段落。
- 传音使用单独的 ChatBox 引导主题，左键确认。已交谈、目标完成或阶段失效会撤掉过时提示。玩家确认前离线，返回仍有效的阶段后可再看到。详见[实机验收](NPC剧本使用与验收.md)。

## 二十二、2026-12-16 修订（rev 7）｜末的 ChatBox 剧情演出设计

作者确定 NPC 对话与 ChatBox 平行存在。后续以[末的末影龙主题设计](plans/2026-12-16-npc-chatbox-mo-design.md)替代 rev 6 末条的 HUD 传音设计。三处传音均改为可选择的正式演出，禁止主动退出，允许未读快进，有效中断从本段开头重播。主题按角色独立，首期只做末。[实施与验收计划](plans/2026-12-16-npc-chatbox-mo-plan.md)的首版落地见 rev 8。

## 二十三、2026-12-16 修订（rev 8）｜末的序章演出首版

- 协议 5 由客户端和服务端同时更新。面对面交谈、商店与路线沿用 V3。开场、石碑教学与一次关心改用 `beloong:gal/mo` 主题的 ChatBox 屏幕。原 HUD 提示、左键确认和专用引导主题退出使用。
- 演出使用 ChatBox 加载的主题和剧本。独立的玩家会话记录令牌、页序和可用结局，服务端按当前页核验操作，在有效结束页读完后结算。翻页不广播给队友。过幕、资源重载或轮次失效时撤销，断线不写完成标记。再次进入仍有效的演出时从开头播放。沿用原有幕内完成标记，已确认的旧引导不会强制重播。
- 石碑教学以末已到达、玩家距碑座不超过 9 格为条件。教学结束后等 600 游戏刻，未激活且玩家在 12 格内时关心一次。只有本幕实际使用才能过幕。范围和等待时间留给实机调整。
- [演出设计](plans/2026-12-16-npc-chatbox-mo-design.md) · [实施与验收计划](plans/2026-12-16-npc-chatbox-mo-plan.md) · [剧本使用与验收](NPC剧本使用与验收.md)

## 二十四、2026-12-17 修订（rev 9）｜末的序章立绘

- 作者决定保留 Minecraft 方块造型，在 Blender 中适度精修并输出整张透明立绘。取代 rev 6 暂缓立绘和 rev 8 仅有界面的状态。
- 核心提供 `beloong:gal/mo` 主题及 12 张人物图。三段剧本在有角色的页面选用原生 `portrait`，旁白留空。沿用现有协议、分支和进度。右键收起文字仍显示角色，个人剧情进出场同步控制静态立绘透明度。
- [图层和逐页对应表](plans/2026-12-16-npc-chatbox-mo-design.md) · [实施与验收](plans/2026-12-16-npc-chatbox-mo-plan.md)
- 2026-12-17 定稿 V2.1。末初遇时保持高冷庄严，沿用 V2 的表情、五指手套、龙爪与冷色布光，在 Blender 单独调暖肤色。12 张同名透明 PNG 替换初版，协议、主题和剧情键均不变。制作版本见[交接文档](plans/2026-12-16-npc-v3-handoff.md)。

## 二十五、2026-12-21 修订（rev 10）｜序章立绘规格

作者对比六档画质后确定，沿用 rev 9 的 V2.1 造型和 12 个资源名，以 Blender EEVEE 64 次采样直接输出 1024 × 1024 透明 PNG，取代原 1536 交付。仅内置这一档，不分发高清资源包。按需另行出高清图。具体依据与制作入口见[演出设计 §11](plans/2026-12-16-npc-chatbox-mo-design.md)。本次不改纹理缓存、剧情和交谈协议。

## 二十六、2026-12-23 修订（rev 11）｜剧情时间

作者确认序章还在编写。现有幕清单记录当前进度，最终场景为末与玩家道别，玩家通过化龙核心的龙宫传送门抵达主世界。当前和后续序章内容全程满月午夜，告别后在龙宫内继续保持，成功离开才解除。已通关玩家再次返回时显示真实时间。

按玩家、维度和剧情书签确定视觉时间。当前幕缺省回到剧情默认值，支持 GalGame 台词页和 CG 节点临时切换，以及管理员 `/beloong storytime`。统一客户端渲染时间，保留龙宫天空现有渐变，优先通过 Minecraft 的读取路径兼容 Iris。服务器时钟与玩法判定不变。

主分支已实现。NPC 对话协议升级至 6，联机时两端一起更新。完成书签上的 `timeHold` 记录留驻维度。既有通关书签不补写，预览不存档。

2026-12-23，作者确认整合包单人序章实机验收通过。开发环境已验证时间读数与节点切换，整合包日志确认开场、时间预览与复位、Unbound 光影加载、剧情完成和龙宫往返。多人隔离与独立服务端留作专项回归。详见[配置示例与设计约定](plans/2026-12-23-npc-story-time-design.md)及[实施与验收记录](plans/2026-12-23-npc-story-time-plan.md)第 5 节。

## 修订 rev 12 · 2026-12-24

作者裁定以黑屏旁白点击进入序章，保留分身租约、重开、对账与客户端午夜。取代 rev 2 的操作猜测、rev 8 的旧开场分支与化龙后告别、rev 11 的协议号。当前协议 7，服务端与客户端同步更新。旧版本验收不覆盖本次改动。

实例以 30 幕覆盖游戏实装剧本 N00–N13。核心提供直接交谈、自然翻页、连续主题、公共演员个人演出、目标教学、空中途经点与真实落地。教学由服务器按访问令牌派发，客户端解析当前按键及控件。新增教程定义和实例写法见[剧本使用与验收](NPC剧本使用与验收.md)。`arena_hold` 保持午夜及分身原有寿命，暂不授予完成进度。FTB 内容暂缓。

## 修订 rev 13 · 2026-12-24 · 演武场与清晨

作者选定先实现 N14–N17，取代 rev 12 的演武场留驻、全程午夜及无世界标记约束。上一轮 N00–N13 已由作者从新档走通，本轮保留原进度。新终点为 `morning_hold`，故事尚未完结，不能自动授予完成或跳过进度。客户端与服务端需同时升级，教学快照扩展为协议 8。

1. `beloong:prologue` 共 46 幕。沿用个人进度、两座石碑、对账和分身租约。技能与战斗继续使用教学前台和真实 DS 数据。全部核心 NPC 空闲时不参与索敌，接到有效攻击命令后恢复。教学怪以本人已有进度为通过标准，临时实体只决定显示、约束和失败重试。
2. 从化龙开始分幕覆盖视觉时间。白龙保留公共投影，睡眠使用真实幼龙与本人专属末，按 FDLib 自动结束。休息沿用 DS 规则，未新增跳过键、音乐或改服时逻辑。首次装配云龙剑只要放进第二主动槽并关闭面板，无需预先施法。
3. 私人 ChatBox 允许首屏只列选项。服务端核对当前访问、页序与有效选择后，下一页可用 `page_actions` 触发一次性道具。新立绘为 `morning_gentle`，不替代开场的 `gentle`。本期保留旧世界无迁移、和平模式可能无法推进的边界。
4. 升级必查 DS 的 `TabButton.tabButtonType`、`AbilityButton.ability/slot/isDragging`、原生技能栏及 `TreasureRestData`，ChatBox 选项 JUMP、FDLib 自动结束和时间交接。模板变动需复核 R7、R8、召唤点、财宝层与镜头。

## 修订 rev 14 · 2026-12-25 · 序章离宫

1. 核心 1.1.5 的对话协议为 9，双端一起更新。保留前 45 幕，第 46 幕 `morning_hold` 开始检查以太龙真实阶段，全线 56 幕。材料不足或超时的放假对白在本幕内播放一次，之后采用真实时间。青年及以上随时可以结束成长教学。
2. 末的面对面交谈由 F 触发。额外 30 级与空龙魂分别在教学进入和交付第二句执行独立的一次性动作。凝神聚气读取原生等级、进度与面板关闭回执。R9 走南门。铁傀儡开战后计 2400 刻，末接手时隔离本轮伤害与击杀归属，实际落地后才能重试或交付。
3. 以太龙魂收纳成功后转入惊变、号角和撤离。三行字幕由服务端核实当前访问，主世界落幕四行由客户端关闭。正常撤离和提前虚空救援只在到达主世界后结算本人当前轮次。两路均回收分身，仅正常撤离把个人强制重生点设为主世界默认方块和角度。FTB 只观察进度，不负责授予结局或发龙魂。
4. 升级复查 DS 的阶段 ID、种族页诅咒控件、凝神聚气原生升级按钮与龙魂组件，另查末的飞行停距、近战目标、击杀归属、跨维加载顺序和模板默认出生点。详见本轮验收记录。

## 修订 rev 15 · 2026-12-25 · 序章体验与 NPC 资源

1. 序章保持 56 幕。除共眠镜头外，分幕设置日期、目标日刻和双倍流速。每人按有效刻持续推进，到达上限停住。提前切幕承接当前位置。共眠沿用镜头时间点，放假和离宫按原规则交回真实时间。
2. 两次飞行均分展翼、离地。末在本人首次起飞后才出发去演武场。买齐材料和卖完盾牌均提示 Esc 退店。自动醒来不再提示潜行。成长只检查本人青年进度。龙背包切到技能等标签再退回世界时检查原菜单身份，仍为同一菜单才按原生流程关闭。
3. 战后与凝神聚气教学结束后由玩家主动找末，支持从玩家回复开始的面对面交谈。末到场后等待确认再召唤，拒绝可重谈。首战及重试均经过 60 刻原版粒子，成功生成后才起算挑战时限。
4. 黑场、CG 与剧情 GalGame 期间丢弃进度提示，保留进度、聊天与无关通知。普通面对面交谈不屏蔽。撤离跨维用当前访问令牌衔接落幕。末最后一句为「快跳！」。四页独白，尾页完结提示完整出现后左键退出。
5. 1.1.6 的对话注册协议为 10。服务端、客户端应同时更新。NPC 索引延后核验入世身份，回顾换行仅按需更新，公共演员观察者仅在本次遍历共享，进度查询有容量上限，空闲时减少教学查找和时间同步对象创建。详见[资源审查](reviews/2026-12-25-npc-resource-review.md)及[交谈故障复核](reviews/2026-12-25-npc-prologue-interaction-review.md)。

## 修订 rev 16 · 2026-12-25 · 序章分幕时间与回收核查

### 作者已裁定的时间设计，待实施

作者反馈化龙日出、战后入夜及共眠入场与剧情错位。按[分幕时间设计](plans/2026-12-25-npc-prologue-time-design.md)将 56 幕划为 31 组。进组校准，组内按 4 倍自然流动，到达上限后停住。共眠单独走镜头时间。此项替代 rev 15 第 1 条中的双倍与跨组继承规则。1.1.6 仍按旧逻辑运行。

### 个人分身回收核查，未变更实现

更正 rev 14 第 3 条中「两路均回收分身」的表述。两路完成时都应回收本人的剧情分身，1.1.6 只保证成功结算时标记完成，实际删除另有时机。

- [正式剧情声明](D:/BeLoong/.minecraft/versions/BeLoong/kubejs/data/beloong/beloong/npc_story/mo.json)仅为末建立个人分身，设定 `keep_after_finish=false`。模板中的末是无主锚点，龙王、白龙也是无主实体。这三个模板实体需要常驻，按对象身份与个人分身区分。
- [离宫结算](../src/main/java/com/zonlong/beloong/npcstory/PrologueExit.java#L81)记录本轮完成并清理会话，没有当场删除末。[定期检查](../src/main/java/com/zonlong/beloong/npcstory/NpcStoryHandler.java#L415)每 100 游戏刻检查已加载的 NPC。通过主人、类型、维度和当前轮次核验后，完成且配置不保留时删除个人实体，不撤进度。区块未加载时检查不到该实体。若之后再次加载并满足条件，在线或离线分支均可清理。完成记录本身不等于实体存活。
- 只读比对整合包龙宫地图模板与「141最终测试」存档。三个无主实体的 UUID 均与模板相同。另有一个带主人的末留在演武场约 (-4.4, 65, 203)，实体 UUID 与本轮记录的 actor 一致，完成标记已置位。另一个正常通关隔离档也有残留。虚空跳关隔离档记录了 finished 删除，未找到该分身。现有证据能确认普通通关后实体仍在存档，无法单凭存档确定区块卸载的先后顺序，也未证明回访后仍会保留。
- 后续建议在两种结局成功后优先回收本人本轮已加载的分身，并在对应实体再次加载时处理未清理记录。不得删除无主锚点、公共演员或其他玩家的分身。此项为核查建议，尚未纳入时间改动。

## 修订 rev 17 · 2026-12-25 · 分幕计时与离宫回收

作者裁定采用 rev 16 的分幕时间表，替换该节末尾关于两路结算都立即回收的建议。按作者要求直接实施，本轮只做编译、打包和部署，不运行自动化测试。

- 核心 1.1.7 与整合包剧本配套。对话网络协议升至 11，客户端与服务端需要一致。分组规则、共眠关键帧和验收读数见[时间设计 rev 2](plans/2026-12-25-npc-prologue-time-design.md)。
- [正常撤离](../src/main/java/com/zonlong/beloong/npcstory/PrologueExit.java)抵达主世界、核实本次书签和轮次并写入完成记录后，在离开的龙宫中按本轮演员 UUID 查找，直接删除已加载的个人分身。日志原因是 `prologue_exit`。传送失败不提前清理。
- 虚空跳关同样写入完成记录，结算分支不删分身。区块仍活跃时，原有巡检可能很快回收，日志原因是 `finished`。若先卸载了区块，旧存档或两种结局留下的已完成分身在再次加载时由[加载兜底](../src/main/java/com/zonlong/beloong/npcstory/NpcStoryHandler.java)处理，日志原因是 `finished_on_load`。保留原有登录、退出和定期检查。
- 加载回调仅登记弱引用，服务端刻末确认实体已登记，并核对主人、类型、维度、当前轮次演员及完成状态。遵守 `keep_after_finish`，不强载区块，不撤进度，不动无主锚点、公共演员或其他玩家未完成的分身。

## 修订 rev 18 · 2026-12-25 · 首次吐息教学

作者实测发现，吐息生效时立即打开 GalGame 会让龙之生存错过松键事件。按作者裁定，调整[演武场设计 N14](plans/2026-12-24-npc-prologue-arena-design.md)的首次吐息教学，保留龙之生存本身的行为。

- `breath_cast` 仍要求服务端观察到本轮微风之息真正生效。随后显示「松开 %s 停止吐息」，按键读取现有施法键绑定。已停喷时直接隐藏提示，无需再喷一次。
- 服务端连续观察到 20 个未施法的玩家刻后才允许进入 `breath_scene`。等待期间再施法会重新计时。客户端打开 `breath_tease` 前若发现本机刚刚又开始施法，也会等停喷再延后 20 刻。正常流程只等待一次，切幕和对白调度另有少量时间。其他教学与自由施法不受影响。
- 1.1.7 的延后部署因命令不可用而中止，正式实例当时仍为 1.1.6。2026-12-25 16:09 已直接部署 1.1.8、分幕剧本和吐息教学数据，三份文件的 SHA-256 均与待部署文件一致。按作者要求只编译打包并核对部署文件，未进行自动化测试或游戏验收。

## 修订 rev 19 · 2026-12-25 · 施法期间的 NPC 对话与化龙池交谈

作者走通 rev 18 后，在击杀猪时遇到同样的持续吐息现象。作者裁定统一保护 NPC 对话入口，保留龙之生存原有施法行为。取代 rev 18 中只保护 `breath_tease` 的限制。

- [自动剧情](../src/main/java/com/zonlong/beloong/client/ScenePlayer.java)在本机开屏前检查当前施法，涵盖击杀猪后的 `sword_intro` 和实战重试。施法时保留原会话，提示松开吐息键或停止施法。连续停施 20 个客户端游戏刻后播放，重施重新计时。未遇到施法的对白直接播放，首次教学的服务端停喷等待仍有效。离开世界或会话失效时清除等待。
- 主动按 F 或右键命中 NPC 交谈时，施法中只提示，不排队。发出请求后才开始施法的客户端回传关闭，释放会话。保留普通实体原生交互，不模拟松键，不向龙之生存发送停施指令。
- `newborn` 保留原日出、20 刻延迟和五句对话。玩家按提示靠近末，按一次 F 进入面对面对话，最后一页同时提交 `meet_after_transform` 并接入 `flight_intro`。中途关闭后可从当前阶段重谈。旧的自动 GalGame 已撤出。
- rev 18 实机存档「新的世界141」已确认正常通关即时回收。此次 rev 19 保持 1.1.8，正式实例 JAR 与构建产物一致。只打包和核对部署，未运行自动化测试，待作者手动验收。

## 修订 rev 20 · 2026-12-26 · 序章开场黑屏与音效

作者已走通 rev 19。本次按玩家反馈调整 rev 12 引入的 N00 旁白表现，取代单次呼喊、后续文案同屏和 10.5 秒提示。三声「母亲——！」逐屏放大，三段旁白逐屏切换，15.5 秒提示继续。按作者裁定删去第三声呼喊后的龙吟，仅在末句留下微弱冰龙悲鸣。背景音乐留待龙宫选曲时处理。

音效使用客户端资源及 VOICE 音量。核心 1.1.8 同版本部署完成，作者于 2026-12-26 实机验收开场表现并定稿。八次心跳音量较首次部署翻倍，轰鸣定为 25%，末句冰龙悲鸣定为 50%。详见[最终时间表与音量](plans/2026-12-26-npc-opening-audio-design.md)。

作者要求新旧版本双向联机不因本次修复被拒绝，允许表现不同。新旧 JAR 仅有客户端开场类差异，服务端、进度、网络通道和注册表均未修改。构建和离线检查通过，未做新旧双向联机实测。

## 修订 rev 21 · 2026-12-26 · 旧档商店权限与教学材料

旧档已领取的进度不会重跑后加的奖励函数。作者同意登录补偿，要求序章结束后锁住教学材料，取代 12 月 24 日教学设计中的「无登录补发」与两件材料「常开」。服务端登录时仅给已完成或跳过新手教程且缺少永久标记的玩家补标记，不重颁进度。新通关仍由原奖励函数即时解锁。

橡木木板和铁锭用永久标记的反向条件，序章中可补买，结算后可见带锁。盾牌收购仍由独立的临时权限控制。未新增轮询、网络包或存档版本字段。正式整合包已部署，独立服未修改，实机与双向联机未测。

## 修订 rev 22 · 2026-12-26 · 龙宫收购与兑换

作者要求收购和兑换沿用龙宫商店的序章门槛。取代 rev 21 中普通商品只限制购买分类的范围。给龙宫收购 30 件、龙宫兑换 8 件新增相同的商品权限，保留教学盾牌单独开放。分类仍可浏览，未取得永久标记时普通商品带锁。仅更新整合包商店数据，沿用 rev 21 的核心和登录补偿。

## 修订 rev 23 · 2026-12-26 · 提前交易

作者决定三件教学商品在整个序章期间开放，取代 rev 21、22 中盾牌仅在出售幕开放的规定，以及原教程设计 §4.5 的采购、出售记账起点。仅放开商店会遗漏提前成交，个人库存耗尽时玩家无法再卖一次。因此服务端按本人交易成功事件存入原教学记录，保留真实合成、排斥、与末交谈及白龙区域条件。取消临时盾牌权限。旧档登录补偿不变，未新增轮询或网络包。

## 修订 rev 24 · 2026-12-26 · 母亲的庇护

作者选定方案 B，补充 N22 主世界落幕和序章跳过结算。玩家在黑屏期间无法操作，单纯减伤仍会引来怪物。结算成功后服务端阻止怪物选中本人并取消常规伤害，持续 1200 游戏刻，主动攻击提前解除。沿用原有出生点、任务与结局，加入两条动作栏提示。未改变世界时间、出生区域或其他玩家的规则。

## 修订 rev 25 · 2026-12-26 · 复活及跨维度保护

作者验收 rev 24 后决定共用保护机制，取代离开主世界清除保护的旧规则及复活时发放的两种药水效果。为支持跨维度 `/back`，两种保护都按主世界游戏时间计算剩余时长。通过传送或重新登录不能延长。死亡复活重新获得 300 刻，KubeJS 保留原红色聊天提示。

## 修订 rev 26 · 2026-12-27 · 旧存档中「末」的私人分身可见性

作者确认保留旧进度，统一开场、分身追踪和回收的通关判断。取代 §12.1–12.2 中按起点切换锚点与分身、仅依赖原版进度的描述。公共剧情锚点只在符合超时重开条件时向普通玩家显示。本人分身在开场准备期可见，之后须有起点进度。若声明要求通关后回收，匹配序章时只认对应剧本的 `stage=done`，未绑定序章的独立剧情仍认终点进度。

旧档可能已取得 `beloong:npc/5_1`，仅调整认证时机仍会在开场提交后隐藏分身。保留旧终点、轮次和租约，不通过撤销进度或重建演员修复。调试视角、交谈限制和 rev 17 结局回收流程不变。

## 修订 rev 27 · 2026-12-29 · 1.4.1fix 热修复清理

作者解除旧版交叉联机要求。取代 rev 20 的双向联机要求、rev 24–25 的旧客户端提示规则和原剧情协议 11。警报确认只推进对应警报，落幕关闭只触发本人本次撤离的保护提示。取消第 18 秒强制提示和迟读重发，使用核心语言文件。保留存档兼容、服务器保护时限及主动攻击解除规则。核心 1.1.10 双端需配套更新。自动化检查与[隔离双端实测](plans/2026-12-29-hotfix-cleanup-plan.md)通过，未部署。
