# 传奇怪物装备修复实施与验收计划

2026-12-28 · 现行 rev 3 · **已实施，实测结果与未覆盖项见第六节及 rev 3**。对应[装备兼容修复设计](2026-12-28-legendary-monsters-equipment-design.md)。本计划按同一组编号追踪旧故障、代码位置、正反例和回归。前五节保留验收规格，逐项结论以文末实测表为准。

## 一、冻结三个对照版本

| 组别 | 核心来源 | 用途 |
|---|---|---|
| R，发行环境 | 化龙 1.4.1 客户端与服务端现装 `beloong-1.1.9.jar`，本次只读核对 SHA-256 均为 `603705C53BE0CDDA5E1E42D44B45CB69D05EBE86B6EE54BFB0C85C97B3585B62` | 对照引用会话复现旧问题，记录玩家实际环境 |
| A，修改前主分支 | 核心 `master` 当前 `9235c35`，实施前重新构建并留存 SHA-256。若 HEAD 前进，以实施前最新主分支为准，登记差异 | 和 B 比较，区分主分支已有修复和本批变化 |
| B，候选 | 在同一主分支加入本批修复后重新构建，记录 HEAD、工作区差异及 SHA-256 | 验证每项改动。仅在隔离环境替换 A 的核心 |

三组同名 JAR 不可互代。现存 `build/libs` 中的历史产物不能充当本次新构建。R 与 A 原有差异单列，**以 A、B 之间只有本次预期差异为通过条件**。文案单独比较 B + 原资源与 B + 新资源，不混入机制归因。

- 在 `D:\Minecraft\BeLoong-Core` 复核 `git status -sb`、`git rev-parse --short HEAD`、`git diff` 和 `git diff --cached`。保留已有工作，不切临时分支、不强制同步。整合包 `D:\BeLoong\.minecraft\versions\BeLoong` 本次为 `dev / a613d526`，服务端参考 `D:\Minecraft\BeLoong-Server` 为 `86b615a`，实施时分别复核。服务端原目录只读。
- Java 21、MC 1.21.1。开发 NeoForge 21.1.236，整合包 `BeLoong.json:109–110` 和独立服 `win_args.txt:15` 均为 21.1.268。记录传奇怪物 2.2.4 的三份哈希并与设计第一节对照，记录冰焰龙 1.9.0、龙之生存 2.0.78、配置与脚本清单。若版本变动，先重新核对目标和复现值。
- 把原 `build/reports/atmospheric-boots-20261228/` 与 `build/reports/lm-gear-20261228/` 日志副本和本轮输出分开。给 `build/lm-equipment/` 下每次运行分配新目录。保存 R、A 的核心与清单，禁止后续重建覆盖它们。不要执行会清掉这些对照的 `clean`。

实施时的起始命令，均在核心根目录执行。每条构建命令先查退出码，非零时不得继续复用旧产物。

```powershell
git status -sb
git rev-parse --short HEAD
java -version
$pack = 'D:\BeLoong\.minecraft\versions\BeLoong'
$server = 'D:\Minecraft\BeLoong-Server'
$cache = "$env:USERPROFILE\.gradle\caches\modules-2\files-2.1\curse.maven\legendary-monsters-944035\9301784"
$lm = (Get-ChildItem -LiteralPath $cache -Recurse -Filter '*.jar').FullName
Get-FileHash -LiteralPath $lm -Algorithm SHA256
Get-ChildItem "$pack\mods","$server\mods" -File | Where-Object Name -Match 'legendary_monsters|^beloong-' | Get-FileHash
javap -p -c -l -classpath $lm net.miauczel.legendary_monsters.event.ForgeEvents
.\gradlew.bat build --rerun-tasks --no-build-cache
Get-FileHash -LiteralPath build\libs\beloong-1.1.9.jar
```

## 二、先重建可重复测试，再改生产代码

- 参考[仓内隔离测试控制器](../../src/test/python/check_dragon_soul_sync.py)和[测试编译设置](../../src/test/dragon_soul/probe.gradle)，新建 `src/test/python/check_lm_equipment.py`、`src/test/lm_equipment/probe.gradle`、`src/test/lm_equipment/Probe.java`。如沿用同一隔离 JVM 的计数方案，配套 `src/test/lm_equipment/Agent.java` 和 `Hook.java`。不改已有龙魂测试。测试类路径由 Gradle 远程 Maven 依赖解析。探针只在测试进程运行，不改第三方 JAR、不替换游戏结算方法。
- 控制器接受 `--groups R A B` 的子集和 `--cases G1 G2 G3 G4 G5 G6 G7 T1 T2 X` 的子集，省略 cases 时全跑。`G6` 包含 a、b、c。语言检查从隔离客户端副本读取，R、A 使用原资源，B 在步骤 9 后使用候选资源。`T2` 机器检查反伤和语言数据，画面另验。每组从 `build/lm-equipment/<组>/core.jar` 读取已核对的核心，在 `<组>/<时间戳>/server` 内生成独立实例。旧组按“应能复现”记录，新组按“不得复现”判定。缺用例、提前退出、缺结束标志、异常、空样本或未进入目标分支均算失败。
- 复制正式服务端的 `mods`、`libraries`、`config`、`kubejs`、`ldlib2`、`template` 及启动所需文件到隔离目录。使用新超平坦世界、相同种子 45512、难度 hard、回环地址和动态端口。保持 `removeErroringEntities=false`。不复制玩家存档，测试不连接正式服。核对当前 193 个模组与逐项哈希。A、B 除核心外一致，对照变体单独建目录。原实例的模组仅用于复刻发行运行环境，不作为开发依赖。
- 每轮写 `manifest.json`、`results.jsonl`、`console.log`、`logs/debug.log` 及变换后相关类的副本。至少记录用例、组别、种子、逻辑端、玩家、游戏刻、实际使用物、来源与目标、事件取消、最终格挡量、生命与护盾、效果、冷却和异常。双人用不同 UUID、不同栈、同一服务器。主流程调用真实 `use`、`Player.attack`、`hurt` 和游戏 tick，不把直接调用监听器的结果当作实战。
- 在 R、A 先重跑全部旧故障和正常组。核对设计表中的定性结果及抽样规模。随机次数不要求与旧日志逐个相等。保存每个失败断言和正常路径的基准。若主分支已解决某项，保留该项回归并记录原因，不叠加重复修复。

以下 `compileEquipmentProbe`、`check_lm_equipment.py` 和后文专用测试类已实现。复用龙魂测试的 Agent 和 Hook，先编译装备探针，再运行控制器。R、A、B 的 `core.jar` 应各自从对应已核验的文件复制并复核哈希。

```powershell
.\gradlew.bat -I src/test/lm_equipment/probe.gradle compileEquipmentProbe --rerun-tasks --no-build-cache
python -B src/test/python/check_lm_equipment.py --groups R A
```

## 三、分项实施顺序

以下路径前缀相对核心根目录。`L` 为 `src/main/java/com/zonlong/beloong/mixin/legendarymonsters/`，`M` 为 `src/main/java/com/zonlong/beloong/mixin/minecraft/`，`C` 为 `src/main/java/com/zonlong/beloong/compat/legendarymonsters/`，`J` 为 `src/test/java/com/zonlong/beloong/compat/legendarymonsters/`。每一步同步维护 `src/main/resources/beloong.mixins.json`。同一文件在后继步骤增量修改。

每组先用第二节探针在 A 取反例，必要的纯逻辑测试先失败，完成最小修复后重新构建并更新 **B**，再跑该组与关联组。下表末列是 `python -B src/test/python/check_lm_equipment.py --groups A B --cases` 后面的参数。任何一组失败，先定位并重测，再进入下一组。

| 顺序 | 拟新增或修改文件 | 实施操作 | 验证参数 |
|---|---|---|---|
| 1 | `L/AtmosphericBootsItemMixin.java` | G1 只修 `getEnchantmentLevel(ItemStack,Holder)I`。确认附魔能力与事件派发不变 | `G1` |
| 2 | `L/LightningAxeDamageMixin.java` | G5 只换 `LegendaryMonsters.onLivingHurt` 的历史来源读取，保留同方法防具逻辑 | `G5 G1` |
| 3 | `C/WeaponUseState.java`、`C/WeaponUseHolder.java`、`M/LivingEntityWeaponUseMixin.java`、`J/WeaponUseStateTest.java` | 建立本次使用的所有者、开始、续用和结束规则。先测两人交替、拒绝启动与清理，随后与 4、5 联测 | `G2 G3`，待 4、5 接入后判通过 |
| 4 | `L/SoulGreatSwordItemMixin.java`、`L/LegendaryForgeEventsMixin.java` | G2 将物品方法和 `ForgeEvents` 的读写同时接入，覆盖射线和弹反两条路径。检查第三刻刚好释放 | `G2` |
| 5 | `L/WitheredScytheItemMixin.java` | G3 接管四个运行期字段，不重写原位移或伤害。在同一个服务端同时使用剑和镰 | `G3 G2` |
| 6 | `L/LegendaryForgeEventsMixin.java`、`M/PlayerAnnihilatorAttackMixin.java`、`C/CriticalStrikeContext.java`、`J/CriticalStrikeContextTest.java`、`J/EquipmentRollTest.java` | G4 在主击调用内传递最终暴击结果，保留原护腿回调和结算时机。只换落距、攻击强度和概率判断，核对完全格挡及弹反仍能触发 | `G4 G2 G5` |
| 7 | `L/ShieldHurtEventMixin.java`、`L/LegendaryForgeEventsMixin.java`、`M/LivingEntityShieldBlockMixin.java`、`C/LegendaryShieldEffects.java`、`J/EquipmentRollTest.java` | G6 两个同签名 `onEntityAttacked` 共用 Mixin，尖刺用独立回调。仅成功写入格挡量后分派实际用盾。验证每次最多分派一次 | `G6 G4 G2` |
| 8 | `L/ChorusInfectionMixin.java`、`C/ChorusMaskProtection.java` | G7 防护侵染更新，通过公共游戏事件订阅处理申请与既有状态。按注册键限物品和效果，普通玩家无面具时快速返回 | `G7 G1` |
| 9 | 整合包 `kubejs/assets/legendary_monsters/lang/` 下四个 JSON | T1、T2 按设计第六节在 `zh_cn.json`、`zh_tw.json`、`en_us.json`、`vi_vn.json` 共改 8 个键值。只修改对应行，核心不改资源 | `T1 T2 G6` |

验证命令示例。构建成功后，控制器应先把新产物复制到本轮 B 目录，并在启动前比对新产物、B 目录和测试实例三处 SHA-256，三者必须相同。纯逻辑测试不得依赖游戏注册表初始化，实际物品、效果、注入、多人状态另在隔离环境验证。仅选择已实现的测试类运行。

```powershell
.\gradlew.bat test --tests "com.zonlong.beloong.compat.legendarymonsters.*" --rerun-tasks --no-build-cache
.\gradlew.bat build --rerun-tasks --no-build-cache
Get-FileHash -LiteralPath build\libs\beloong-1.1.9.jar
python -B src/test/python/check_lm_equipment.py --groups A B --cases G6 G4 G2
```

## 四、分项验收矩阵

测试顺序在所有组中一致。先跑原脚本条件，再跑边界与组合。固定种子和位置，分别记录状态、触发次数与实付伤害。单次概率结果不能判成败。采样时分批执行，避免长时间阻塞服务端主线程。

### G1 大气之靴

- 先按实际注册表枚举全量白板物品 × 附魔，复核原始规模 178 × 97 = 17,266。记录组件等级、物品单项、栈单项和全表。排除明确由外部事件添加的等级后，大气之靴的 97 个错误归零，其他 177 种物品与 A 一致。检查附魔能力仍为 15。
- 分别写入冰焰共鸣 I、保护 II、摔落缓冲及多附魔组合，读取 1、2 和实际等级，其他项不冒出。测一次合法外部等级修正，事件只应用一次。白板物品经保存、重登、卸装、再穿、死亡重生不产生伪附魔。保留旧档已穿的白板靴并复查过高容量消失。
- 角色未学冰焰护盾、无其他共鸣。白板靴最大生命 62、移速 0.10（流动 I 时 0.12）、冰焰容量和当前盾均为 0。对照旧测试同源 10 点伤害应从 62 降至 52。生命调至 1106.96 时也无 2490.7。共鸣 I 应为 9.3，炽火之靴同条件一致。另做仅在独立变体停用 `armors.js` 的对照，确认生命 20 时原 45 点伪盾消失。补测来自其他护甲和已学习技能的合法护盾不丢，摔落减伤与 A 的对应分支一致。

### G2、G3 武器使用状态

- 每人分别录制单人轨迹，再做 A 玩家先用 2 刻、B 玩家开始第 1 刻，互换次序、同时开始、同人两把、交替换手。比较时按每人动作开始后的相对刻数对齐。不要继续用已废弃的物品字段作为成功依据。
- **巨剑**　B 第 1 刻仍在使用，A 自己第 3 刻收招。A 弹反成功而 B 失败时独立得到 70 和 20 刻冷却，反过来再测。核对原受击取消、治疗、反击、绕甲、不可弹反来源、关闭配置及互相弹反无递归。潜行 19 / 20 / 21 刻交错释放，前者无匕首，后两者各 6 枚、冷却 120 刻。分置两个目标和遮挡方块，核对弹主、追踪目标与各自单人结果，不能串用最后瞄准点。
- **镰刀**　两人分别以 (12°, 4°)、(129°, 38°) 启动。每刻记录服务端角度、三轴速度、坐标、落地状态、命中者及凋零。B 开始或松手不能改变 A 的锁向和剩余时间。测地面、空中、倒计时 2 刻时落地、提前松手和完整冲刺，核对 120 / 75 刻冷却及击退，无非有限速度。
- 公共边界覆盖同帧重入、拒绝开始、冷却中尝试、取消释放、切换槽位、合法续用时等价栈替换、丢弃、死亡、重连、跨维、龙形切换和集成服双逻辑端。结束后再次使用从初值开始，其他玩家和另一武器不受影响。无组件变更引起的额外物品同步。

### G4 暴击与联合结算

- 复跑旧实战方法。独立观察生物置于攻击者范围内，逐次恢复主目标和观察者生命与无敌帧，确保攻击已蓄满。种子 734 起步，地面、下落、疾跑下落各 240 次，逐次采集最终 `CriticalHitEvent`、护腿抽样及 `ANNIHILATION` 伤害。地面与疾跑下落未暴击时触发必须为 0。原先直接调用 `ForgeEvents.onLivingHurt` 的 320 次探索测试没有主击上下文，只能作为负例。
- 纯逻辑测试覆盖攻击者、受击者、来源任一不符、重复消费、同刻连续两击、嵌套暴击 / 非暴击、异常恢复。单独让测试监听器把原本非暴击改为暴击、把下落暴击改为非暴击，验证遵循最终结果。无护腿、横扫副目标、弓箭、尖刺反伤、巨剑反击、范围伤害自身不得另抽。攻击冷却、落距和主击倍率与 A 一致。
- **按用户裁定验证时机。** 对普通命中、正面完全格挡、巨剑弹反成功三种情况分别制造有效暴击。每组均进入原护腿分支，每击恰好一次 25% 判定。用抽样成功和失败各一组轨迹证明主目标掉血为零时仍可触发。记录主击进入、弹反取消标记、护腿抽样、盾牌结算及主击返回的实际顺序，护腿在原回调内完成。成功格挡可同时触发对应盾牌反击，弹反不会凭空产生盾牌反击。弹反伤害须与护腿伤害按来源区分。
- 核对触发时攻击者和主目标无二次命中。观察者收到原伤害类型与攻击者归属，输入伤害为攻击属性一半。分别在攻击者所在方块的包围盒向外扩 3 格后的边界内外放观察者，对照声音、粒子、次数和无护甲 / 有护甲目标。对中途取消、根本没有进入受伤回调的攻击，不能补发范围伤害。

### G5 雷霆之钺

- 无护甲干扰，分次清无敌帧，按 8 点雷击、普通、普通重放。主手持钺应为 0 / 8 / 8，铁斧、空手和钺仅在副手均为 8 / 8 / 8。另测连续雷击、先普通再雷击、雷击后换手、刚进入世界没有上次来源、火焰和其他法术伤害。
- 单独记录 `LivingIncomingDamageEvent` 的数量、类型和伤害变化，不能用火焰后续掉血判断雷击是否免疫。与大气之靴、抗爆头盔组合，原分支对摔落、两类爆炸伤害的倍率分别保持 0.5、0.65。额外测不持钺的基准。

### G6a、G6b、G6c 盾牌

| 场景 | 通过条件 |
|---|---|
| 原版盾实际格挡，另一手分别持三种盾，交换主副手。再做不同特殊盾两两组合 | 重放旧 12 次，原版盾无任何特殊效果。混持只认正在使用的那面盾，每击最多分派一次 |
| 三种盾及原版盾各做正面、背面各 32 次，切换举盾第 4、5 刻，松手和冷却 | 成功正挡保留对应效果。背击、尚未生效和已松手均零触发。掉血、耐久和击退与实际挡下的伤害相符 |
| 穿盾伤害、穿透箭、无来源、零伤害、格挡事件取消、改为未挡或挡下 0 点 | 不触发反击。不能干预原伤害判定或其他监听器 |
| 只挡一部分、最后一点耐久、格挡被其他模组合法修改 | 事件未取消且实际用盾挡下正数伤害时仍只判一次。记录写入的容器值及破盾前实际用盾 |
| 普通近战、投射物射手、非生物直接来源、双方举盾、附魔荆棘 | 霜冻和潜影按责任生物，尖刺只反直接生物。冻结 60 刻，漂浮 II 40 刻，尖刺伤害为 5 + 攻击者攻击属性 × 0.25。无新增流血、无限递归或重复反击 |

- 每次清除上次效果或使用新目标，避免刷新被计成新触发。正面、背面都记录最终格挡量与双方生命变化，不能只记 `isBlocking`。按整合包 `kubejs/data/dragonsurvival/dragonsurvival/dragon_penalty/item_blacklist.json:10–13` 保留原龙形限制，正向用例优先用可正常举盾的人形。

### 概率检查

- 先检查变换后的实际抽样调用和乘数。用独立测试夹具枚举有界随机输入，验证变换后的比较指令。对护腿有界整数 0–99 穷举并断言恰好 25 个成功，特别核对 24 / 25。尖刺核对 49 / 50，潜影按原浮点 `< 0.6` 判定。测试必须覆盖实际生产判据，禁止仅复制一份公式自证。用隔离探针记录抽样输入与对应事件结果，不能修改候选的抽样结果。
- 真实战斗各取至少 2,000 个合格样本，分批记录普通暴击、完全格挡暴击、成功弹反暴击以及两种概率盾的样本数和命中数。每组比较观测频率与对应的 `p = 0.25 / 0.50 / 0.60`，偏离超过 `4 × √(p × (1−p) / n)` 时保留原始记录、换第二个预定种子复查并排查原因。不能靠反复抽样挑一次通过。禁触发场景容许次数一律为 0。

### G7、T1、T2 免疫和说明

- 紫颂面具先戴再感染、先感染再戴、刷新、重新登录、换装同刻、脱下重施、放手上 / 背包 / 错槽。戴上至迟在下一次服务端效果更新前清掉旧侵染，佩戴期间正常申请均被拒绝，无侵染引起的伤害或传送。用实际侵染来源和 `/effect give @s legendary_monsters:chorus_infection 30 0` 双测。脱下后可正常施加。
- 验证潜影贝胄清漂浮、凋零胸腔清凋零、覆藓胸甲清中毒、湮灭者靴子清虚弱和缓慢仍正常。紫颂面具不清以上效果，其他装备不额外免疫侵染。
- 胸甲分别在略高于一半、正好一半、低于一半生命时测试，先穿戴再按当前实际最大生命设值。触发时为 80 刻，同一旧采样时点为 79 刻，保留 20 秒冷却。确认触发前后、冷却中及冷却结束后行为和 A 一致。
- 用严格 UTF-8 和重复键检测解析四份 JSON，与实施前逐键比较。胸甲四语各一项，尖刺简繁各两项，共 8 个键值。逐语重载资源并实际查看说明，核对颜色、百分号、换行、伤害公式、半血与 4 秒，不再出现流血、750% 或空白行。留图记录客户端实际加载的资源优先级。

## 五、全量回归和交付判据

- **X，现有功能。** 同步比对 `weapons.js` 中 21 件有基础伤害的传奇怪物武器的属性、修饰符 ID 和攻速，以 A 实际栈为准，区分物品修饰符和玩家面板值。保留三件未配置基础伤害的武器原状。复跑普通盾、非目标防具、普通附魔、无护腿攻击和无装备受伤。结合[选敌保护](2026-12-27-legendary-monsters-target-guard-plan.md)和[投射物与击退保护](2026-12-28-legendary-monsters-projectile-knockback-plan.md)，抽查目标消失、无主幽魂弹与水平重合击退，无崩服、错误归属或非有限速度。复查龙爪切换、正常技能与上次龙魂同步改动未受影响。
- **构建与产物。** 全部 JUnit 通过，记录执行时间、退出码、测试数量、警告及新增项。检查原有和新增 Mixin 注册、产物条目、版本、哈希和测试类排除。将本次最终 B 文件与隔离服实际加载文件逐字节比对，重新运行全组，不能只跑最后修改的一项。
- **开发客户端。** 必须实际 `runClient`。进世界加载相关类，执行使用、格挡、暴击、装备和效果测试。保留 `run/logs/debug.log` 中每个新增类的 `Mixing … into …` 和运行期证据。一个 Mixin 有两个目标时分开记。另用测试专用 Gradle 初始化脚本仅移除传奇怪物运行依赖，验证缺模组时客户端及开发独立服可启动、通用战斗正常。遇到已有缺依赖时记录对照首错，按原项目约定解决，不把启动失败计为成功。
- **隔离发行环境。** 21.1.268 独立服重复全矩阵。使用相同资源版本的隔离整合包客户端连接本地隔离服，并在集成服复查使用预测、视角、护盾、冷却和四语提示。至少两名服务端模拟玩家交错操作，另记是否有两名真实客户端参与。需要手工复核时可用 `/give @s legendary_monsters:soul_great_sword`、`/give @s legendary_monsters:withered_scythe` 和 `/item replace entity @s armor.legs with legendary_monsters:annihilator_leggings`，按 G2–G4 的角色、位置和预期进行。模拟玩家不代表真人联机。
- **日志与注入。** 检查修复前后启动、测试、存档、重进和正常退出，比较移除时间及线程前缀后的异常堆栈、警告、错误和崩溃报告。核查新注入匹配数和实际分支计数，特别是巨剑外部字段、护腿的乘数和随机调用、三面盾旧入口与结算入口。只看到类混入或启动到菜单均不够。新增错误、漏注入、重复调用、基准外数值变化或未解释的差异均阻止交付。

```powershell
.\gradlew.bat compileJava --rerun-tasks --no-build-cache
.\gradlew.bat build --rerun-tasks --no-build-cache
jar tf build\libs\beloong-1.1.9.jar | Select-String 'beloong.mixins.json|legendarymonsters|WeaponUse|AnnihilatorAttack|ShieldBlock|lm_equipment|Probe|Hook.class|Agent.class'
Get-FileHash -LiteralPath build\libs\beloong-1.1.9.jar
.\gradlew.bat runClient
rg -n 'Mixing .* into |InjectionError|InvalidInjection|Mixin apply failed|NoClassDefFoundError|Critical injection failure' run/logs/debug.log
python -B src/test/python/check_lm_equipment.py --groups R A B
git diff --check
git status -sb
git -C $pack diff --check
git -C $pack diff -- kubejs/assets/legendary_monsters/lang
git -C $server status -sb
```

必要时按[仓库约定](../../AGENTS.md)使用已缓存依赖的 `--offline`。若开发端复现先前 FTB 运行依赖缺失，仅在 `src/test/lm_equipment/probe.gradle` 的验证模式补远程 `dev.ftb.mods:ftb-library-neoforge:2101.1.30` 和 `dev.ftb.mods:ftb-teams-neoforge:2101.1.9`。约定 `-PlmEquipmentClient` 启用验证依赖，`-PwithoutLegendaryMonsters` 仅过滤开发运行时的目标模组，编译依赖保留。分别保存各次日志和实际加载清单，不在正式构建里留下过滤规则。

```powershell
.\gradlew.bat -I src/test/lm_equipment/probe.gradle -PlmEquipmentClient runClient
.\gradlew.bat -I src/test/lm_equipment/probe.gradle -PlmEquipmentClient -PwithoutLegendaryMonsters runClient
.\gradlew.bat -I src/test/lm_equipment/probe.gradle -PlmEquipmentClient -PwithoutLegendaryMonsters runServer
```

## 六、结果回填与撤回

| 项目 | 本轮状态 | 实施后需附证据 |
|---|---|---|
| 范围、版本和原始复现 | 已核对并复现 R、A | 执行时重新核对的 R / A / B 哈希与环境清单 |
| G1–G7 及交互 | 已修复，分项数据见 rev 3 | 各编号 A / B 实测、正反例、分母、异常、双人轨迹与日志位置 |
| T1、T2 | 整合包已改，四语客户端已查 | 8 个键值差异、四语截图和未变的机制对照 |
| X、打包、可选兼容、客户端与服务端 | 已分环境验证，覆盖范围见下文 | 命令、时间、退出码、警告差异、加载记录、产物与各端验收范围 |
| 正式部署、Git 提交 | 本轮不执行 | 列明两仓文件和服务端只读状态，不将候选写成已发布 |

如某组失败，保留失败证据并在隔离副本恢复 A 与原语言资源，分组缩小差异后重测相关项和全量。撤回时按配对关系同时撤掉新注入和对应的旧入口拦截，保护用户同期修改，禁止整仓重置。清理本次临时实例与探针，保留可复跑的测试源码和报告。最终只对实测版本、场景与已通过断言声明“未发现回归”，缺失的环境或路径单列待验证。

## 修订 rev 2 · 2026-12-28

按用户裁定，第三节步骤 6 和第四节 G4 改为暴击判定后在原受伤回调中抽取 25%。完全格挡与弹反成功是可触发的正例。取消初稿中“主击返回成功才触发”的前置条件，不改变三盾的格挡判据。

## 修订 rev 3 · 2026-12-28 · 实施与实测

用户批准在核心主分支实施。核心基线 `master / 9235c35`，整合包 `dev / a613d526`，正式服只读。第一至五节为原验收规格，以下仅记录实际执行的部分。本机证据目录为核心的 `build/lm-equipment/`。构建清理会移除该目录，复跑入口见第二节和 [控制器](../../src/test/python/check_lm_equipment.py)。

| 对照 | 本地记录 | SHA-256 |
|---|---|---|
| R 发行版 | `R/20261228-173930`，162 条 | `603705C53BE0CDDA5E1E42D44B45CB69D05EBE86B6EE54BFB0C85C97B3585B62` |
| A 修复前 | `A/20261228-174318`，171 条 | `223EAE5A04962F24BB5FF22B36BAD97B77D267AD397EFF0AF9824553AC88724E` |
| B 候选 | `B/20261228-174319`，171 条，0 FAIL | `335ADBD8E230391F173CD861666769AD0816532EFCE9F27E9830CAECE81A0FD6` |

三次均正常退出，目录内留有 `manifest.json`、`results.jsonl`、`console.log`。三组 2,873 个配置、脚本和模组文件只有核心哈希不同，mods 顶层为 193 个 JAR。R 用于复现，最终扩展探针以 A、B 同版比较。171 条包括属性、减伤、战斗统计和结束标记，不等同于 171 个独立测试。

| 项目 | A 与 B 在本地 21.1.268 隔离独立服的结果 |
|---|---|
| G1 | 白板 178 × 97 的等级差异 97 → 0。62 生命时盾 139.5 → 0，同源伤害掉血 0 → 10。1106.96 生命时盾 2490.6602 → 0。共鸣 I 与炽火之靴同为 9.3。摔落缓冲 II 叠加一次外部 +1 得 3，序列化重读仍为 2。白板速度 0.10，流动 I 为 0.12，详见设计 rev 3。另见 `B/20261228-173915`，移除副本盔甲脚本后 20、1064.96 生命时均无伪盾，共鸣 I 在 20 生命下为 3。 |
| G2 | 双人交错时第二人不再首刻收招。成功和未成功冷却从串位的 20/70 恢复为 70/20。蓄力 19/20/21 刻各生成 0/12/12 枚匕首，后两轮追踪均 12/12 正确，双方各冷却 120。遮挡时 6 枚均未穿墙锁敌。绕甲、治疗、反击、换手、等价栈同步、取消释放和库存读回通过。关闭弹反立即失血 6、反击 0、冷却 0。 |
| G3 | A 双人均被锁成 (129°,38°)，B 分别保持 (12°,4°)、(129°,38°)。重复使用、取消开始、空中、地面、剩余 2 刻落地、完整冲刺 75 刻冷却和提前释放 120 刻通过。受击者损失 10，凋零 II 100 刻，速度有限。 |
| G4 | 普通、满挡、成功弹反三组每组 2,000 次暴击，A 触发 1004/1004/1038，B 为 485/485/482。后两组主目标失血均为零，满挡同时冻结 2,000 次。B 每组实见 0–99 全部取值，每击一次抽样，命中与小于 25 的比较无偏差。疾跑下落非暴击 120/240 → 0/240。强制暴击、取消暴击、站立、无护腿、直伤、箭矢以及范围内外、伤害来源和数值均通过。 |
| G5 | 主手连续雷、普通、普通、雷、雷从 8/0/8/8/0 改为 0/8/8/0/0。副手、铁斧均全 8，火焰、魔法、换空手仍受伤。铁斧和钺两组摔落 5，两类爆炸 9.75，与 A 一致。 |
| G6 | 82 组 A、B 的实际格挡次数、格挡量、生命损失、耐久及破盾状态一致。三盾各背击 32 次均无特效，原版盾与混持、提前举盾、松手、穿透、零挡、取消、部分格挡和破盾通过。正面冻结 32/32，漂浮 1176/2000，尖刺 970/2000。反伤公式、持续时间、无流血及双方举盾无递归通过，独立荆棘仍生效。 |
| G7 | 手持面具仍可感染，头戴能清旧效果并拒绝新施加与强制施加，脱下后可再感染。漂浮、凋零、中毒、虚弱、缓慢与四件原免疫装备逐项对照通过。 |
| T1、T2 | 半血以上未触发，恰好半血 80 → 79 刻，低于半血冷却中不重复，405 刻后可再触发。四份 UTF-8 JSON 无重复键，键集合相同，仅 8 个值变化。连接隔离服后逐语重载并调用实际物品提示渲染，截图存于 `evidence/screenshots/gear-*.png`。 |
| X | 24 件武器主手修饰符 ID、操作、数值逐行相同。无主幽魂标枪和三叉戟均造成 11 点幽魂伤害，未归属给攻击者。沙丘哨兵无当前目标且水平重合时速度为 (0,0.3,0)。 |

### 构建、客户端和回归证据

- 2026-12-28 本地时间，Java 21。执行 `.\gradlew.bat build --rerun-tasks --no-build-cache --offline`，A 16:55 起耗时 25 秒，B 首次成功构建 17:00 起耗时 10 秒。移除开发探针的运行参数后，17:43:20 至 17:43:48 再次强制构建，Gradle 报 27 秒、退出 0。70 项 JUnit 全通过，含新增 8 项，跳过 0。编译器警告 0，保留既有过时 API 提示，测试日志有 4 条无效音效输入警告。最终 JAR 与独立服、联机客户端及联机服务端逐字节一致。版本仍为 1.1.9，注册表含 11 个新增 Mixin，未含测试类。见 `release.out`、`release.err`、`evidence/audit.txt`、`evidence/compare.txt`。
- 开发端 21.1.236 使用第五节命令、离线缓存、测试专用 Gradle 初始化脚本和临时游戏目录。带传奇怪物的 `runClient` 17:35–17:37 退出 0，耗时 2 分 20 秒。进入单人世界，查大气之靴保护 0/2，调用凋零之镰、巨剑和霜冻盾的使用、更新与释放。开发客户端 `dev-present.log` 与 B 独立服 `console.log` 均核对到 12 条目标混入，另保留隔离服 `transformed/` 字节码。开发客户端并未代替独立服的战斗断言。
- 去除传奇怪物后 `runClient` 约 17:38–17:40，1 分 59 秒，原版钻石靴保护 0/2、盾牌使用通过。`runServer` 17:41–17:43，2 分 5 秒，原版铁傀儡受 5 点伤害后生命 95。两者退出均为 0。Gradle 未转发控制台输入，仅对该临时服由测试程序在服务端线程执行原版召唤、伤害、查询和停服命令。见 `dev2.out`、`dev3.out`、`evidence/absent-server.log`。
- 21.1.268 隔离整合包首连被客户端独有的 Polymorph 必需通道拒绝。只移出副本中的 `记得删 polymorph-neoforge-1.1.0+1.21.1.jar` 后，228 个客户端 JAR 对 193 个独立服 JAR，17:36:21 进入世界，17:36:48 完成四语实测并正常断开。每语 97 项白板与附魔后读数差异均为 0，保护 II 为 2，附魔能力为 15。见 `evidence/pack-client.log`、`evidence/pack-server.log`。未经处理的正式包与当前参考服存在该连接障碍，本次未修改其模组清单。
- A、B 隔离服控制台各 WARN 423、ERROR 22、FATAL 0。去除线程和时间后 22 条错误逐条一致，含资源、Curios 槽位和传奇怪物粒子类端隔离报错。警告差异来自目录、配置输出及其他模组的类版本提示，后者也见 A 的 17:37 轮。开发客户端有 / 无传奇怪物的 WARN 和 ERROR 分别为 751 / 442、794 / 370，主要为 FTB 图标和资源问题。无传奇怪物开发服 74 / 34，联机客户端 438 / 66，联机服务端 181 / 19。均无 FATAL，未见新增注入失败。不同运行环境的日志总数不能直接相减归因。
- 龙魂同步复用仓内 `check_dragon_soul_sync.py` 的 count 测试，各 1 轮、300 刻。初次误把装备 A 当成龙魂优化前版本，P7 报错。核对该测试的 `fixed = group.equals("B")` 后，两个核心均使用已包含龙魂优化的 B 判据，以目录和哈希区分核心。最终 `soul/A/count-20261228-174824` 与 `soul/B/count-20261228-174620` 各 45 条，退出 0。除组名和纳秒耗时外完全相同，含 40 条轨迹。见 `evidence/soul.txt`。

### 修正与覆盖边界

首次编译修正了面具的物品注册键读取。初轮白板速度断言错误，按设计 rev 3 更正并增加真实流动 I 对照。巨剑关闭弹反的扩展用例曾在四刻后读取生命，现于受击返回时记录失血和反伤，四刻后单独检查持续使用与冷却。扩展用例并入最终 A、B 全组复跑。隔离实例、测试代理和临时开发源码已移除，保留测试源码、运行清单、日志、截图与本地对照 JAR。

本轮有一个真实整合包客户端连接本地服。双人战斗由两个不同 UUID 的服务端模拟玩家驱动，未做两名真人客户端联机。尚未逐场复现旧玩家档迁移、死亡重登及跨维、龙形与龙爪切换、已学技能叠盾、面具自然感染传送、整合包集成服长时间操作和全部视听表现。未覆盖的场景不能据此承诺无回归。正式两端 JAR 均未替换，武器配置未改，未执行 Git 提交。
