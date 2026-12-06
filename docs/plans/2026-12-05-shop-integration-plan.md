# 商店与 NPC 对话集成实施计划

> 2026-12-06 收尾。存档启动重载默认保留余量，NPC 只负责开店。已实施并通过构建与离线回归，游戏内验收待完成。配套 [设计](2026-12-05-shop-integration-design.md) · [收尾记录](2026-12-06-shop-integration-review-fixes-plan.md#六收尾修复2026-12-06)。

实施范围仅为 `D:/Minecraft/BeLoong-Core-NPC`，白龙对白与语言键也随模组资源分发。整合包侧不改任何文件：原有 `.shop` 只用于只读核对，写文件及库存场景使用测试副本，实机测试使用独立测试存档。依赖升级、商品进度解锁和商店 UI 改造另行处理。

## A · 锁定依赖与验证注入点

1. 在 [build.gradle](../../build.gradle) 增加 `curse.maven:viscriptshop-1408178:9413061` 和 `curse.maven:ldlib-626676:9786369`，各配置 `compileOnly`、`localRuntime`。保持现有 NeoForge 及 IDEA 运行设置。发布文件号已核实，首次 Gradle 解析时对照实际产物。实装 JEI 的 NeoForge 最低版本高于开发工程，`9205121` 留在现有正式整合包的测试矩阵。 [ViScriptShop 1.2.5](https://www.curseforge.com/minecraft/mc-mods/viscriptshop/files/9413061) · [LDLib2 2.2.47](https://www.curseforge.com/minecraft/mc-mods/ldlib/files/9786369) · [JEI 19.64.0.455](https://www.curseforge.com/minecraft/mc-mods/jei/files/9205121)
2. 在 [模组清单模板](../../src/main/templates/META-INF/neoforge.mods.toml) 新增 `viscript_shop` 的 `required`、`[1.2.5]`、`AFTER`、`BOTH`。从 Gradle 实际解析的两份 JAR 核对清单及 `javap -p -s -c`。优先对照现有整合包 JAR 的 SHA-256，确认四参数开店方法、其快照调用和设计中的重载 API。ViScriptLib 在上游 JAR 内嵌，避免在源码签名里直接引用。如果编译器确实需要加载内嵌接口，再把**已解析上游 JAR 中的同版内嵌库**加入开发 `compileOnly`，交付产物不重复打包。依赖解析出错先核对远端文件号和 Gradle 解析日志，项目内保持同一套可复现的依赖坐标。
3. 新增 `src/main/java/com/zonlong/beloong/mixin/viscriptshop/ViScriptShopServerUtilMixin.java`，在 [beloong.mixins.json](../../src/main/resources/beloong.mixins.json) 的 `mixins` 登记。`method` 使用 `serverOpenShop(Lnet/minecraft/server/level/ServerPlayer;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;)V`，`@At` 的完整 `INVOKE` 目标见设计 §3.1。目标及注入点 `remap=false`，`require=1`，使用静态回调及 `CallbackInfo`。执行刷新捕获可预期的异常并给出诊断，保留原生开店分支。未来升级时先重核 ABI，再更新版本约束、重新编译及实测进店。

**检查** `.\gradlew.bat dependencies --configuration compileClasspath` 和 `.\gradlew.bat compileJava --rerun-tasks --no-build-cache`。在用户实机验收时，用一个实际有效的商店 ID 验证注入触发与快照时序。用于确认注入的临时日志在交付前收回。

## B · 周期补货

1. 新增 `compat/viscriptshop/ShopRefreshData.java`（路径均相对 `src/main/java/com/zonlong/beloong/`）。在 `player.server.overworld()` 的数据存储懒加载 `beloong_shop_refresh`，采用项目现有 `SavedData.Factory` 写法。保存共享窗口、每个 UUID 的上次结算和每条记录的周期毫秒数。按设计处理缺字段或非法值，首次或周期变更只建立新基线。
2. 在 [Config.java](../../src/main/java/com/zonlong/beloong/Config.java) 的 `SERVER_SPEC` 添加 `shop.autoRefreshEnabled=true`、`shop.refreshHours=24.0`。`0` 关闭。验证正值换算、上下文非有限输入与乘法边界。配置键和信息提示补进模组中英语言文件。
3. 新增 `compat/viscriptshop/ShopRefresh.java`，由 A 的回调在快照前调用。到期后仅移除 `merchantStocks[id]` 中对应所有者的记录并清理空表。直接改动库存表后调用 `ShopSavedData#setDirty()`，改动计时后调用化龙核心的 `SavedData#setDirty()`。共享用 `ShopSavedData.GLOBAL_STOCK_OWNER`，个人用 UUID。切换模式保留各自余量和计时。时间逻辑接受显式 `now`，供临时 JVM 探针测试。

**检查** 首次、刚到期、同窗口第二次、停服重进、个人隔离、模式切换、周期变更、时钟回拨、关闭开关，以及极小或无效周期。验证周期补货持久化时关闭启动重载，或测试未列入启动重载的商店。实机用专用测试存档的短周期推进，保持操作系统时钟。

## C · 存档启动重载

1. 在 [Config.java](../../src/main/java/com/zonlong/beloong/Config.java) 的 `SERVER_SPEC` 添加 `shop.autoReloadOnWorldLoad=true`、`shop.reloadShops=["beloong"]` 和 `shop.resetStocksOnReload=false`。列表允许为空。用设计 §3.6 的键显式绑定 `.translation()`，中英文同步。
2. 新增 `compat/viscriptshop/ShopWorldReload.java`，从 [BeLoongCore.java](../../src/main/java/com/zonlong/beloong/BeLoongCore.java) 已有的 `ServerStartedEvent` 回调调用一次。关闭、空列表或上游存档未就绪时提前结束，上游存档未就绪记 `WARN`。列表逐项规范化、去重及处理，空白项告警并跳过，某项失败后继续处理下一项。启动日志按项记录结果。
3. 按设计 §3.4 验证路径、16 MiB NBT 配额及必要结构，再用 `Shop.deserializeRuntimeInfo(Platform.getFrozenRegistry(), rootTag, migrateLegacy)` 解码。用现有 `beloong.shop`、包含物品组件的商品、合法空分类和启用迁移时的旧版包装回归。截断压缩流、结构错误、意外丢失分类或商品、路径越界或缺失文件，均记录 `WARN` 并保留旧定义、余量及计时。
4. 默认用 `setShopInfo(id, parsed)` 写入新定义并清文件缓存。分类 ID 和商品 ID 保持相同的有限商品，已有余量超过新上限时通过上游 `getMerchantStock` 和 `setMerchantStock` 封顶。默认保留周期记录。显式启用重置时才调用 `reloadOpenShop(id)`，安装新定义，并从 `ShopRefreshData` 删除该店两个模式的计时。实际改动计时后置脏。首次开店按新基线登记时间。

**检查** 单人退出再进入存档和专用服务器重启均执行一轮。覆盖多个商店、重复 ID、损坏文件排在有效文件前、关闭开关、空列表和仅含空白项的列表。玩家加入、换维度、再次开店和 `/reload` 期间不新增重载日志。

## D · 对话打开商店

1. 修改 [NpcDialogueEntry.java](../../src/main/java/com/zonlong/beloong/dialogue/NpcDialogueEntry.java)。`chatbox`、`group` 改用 `Optional` 与 `optionalFieldOf`，并新增可选 `open_shop`。用校验保证回复恰好选择一种动作，ChatBox 必须提供 `chatbox` 和非空 `group`，孤立的 `group`、`index` 判无效。保留完整 `Reply` 的值相等校验。用末、地黄龙现有 JSON 做旧数据回归。旧草案的 NPC 重载和回复冷却已撤销，ViScriptShop 的命令及编辑器上传入口仍有效。
2. 新增 `compat/viscriptshop/ShopCompat.java`，用 `ViScriptShopServerUtil.getShopInfo(id)` 查询该店是否可用，调用两参数 `serverOpenShop(player, id)` 打开。
3. 修改 [NpcDialogueReplyPayload.java](../../src/main/java/com/zonlong/beloong/dialogue/NpcDialogueReplyPayload.java)。保留归属、距离、实体、阶段、快照和 `finally` 注销，预检目标后一次性消费会话，再按原选项处理 `stop_emote` 并分发到两个动作。`LastDialogueNpc.remember` 留在原 ChatBox 分支。商店缺失时通过 `beloong.shop.not_found` 给 actionbar 提示。两种模组语言补齐提示文本，客户端继续使用原文本键和索引格式。

**检查** 普通玩家可打开配置的商店，缺失店有提示，混合动作配置被拒绝，旧会话和重复回复无法再次开店，原 ChatBox 交互正常。

## E · 白龙数据

按设计 §3.5 新增模组资源 `src/main/resources/data/beloong/beloong/npc_dialogue/white_dragon.json`，并把三条白龙中英文键写入 `src/main/resources/assets/beloong/lang/{zh_cn,en_us}.json`（与 §3.6 的配置及提示键同一对文件）。整合包侧不改。检查 JSON 可解析、`§a` 色码保留，并确认模组数据包在启动与 `/reload` 时都会走既有 `NpcDialogueLoader`。客户端加载资源后验证选项显示。

## F · 构建与交付

- 执行 `.\gradlew.bat build --rerun-tasks --no-build-cache`，记录时间、退出码、编译警告和目标 JAR。按设计 §3.6 校验中英文键和 `%s` 参数，使用项目的 `python tools\check_lang_parity.py`（本机工具存在时）。确认生成的清单锁定 `viscript_shop` 1.2.5，产物包含 Mixin 类及配置、`data/beloong/beloong/npc_dialogue/white_dragon.json` 与 `assets/beloong/lang/{zh_cn,en_us}.json`，无额外依赖 JAR、临时测试资源或硬编码实例路径。
- 游戏由用户在独立测试存档启动。用户先测开发环境的 Mixin 加载，再用完整整合包测试已有 JEI 和 FTB 入口。纯构建只能确认编译与打包。交付时在本文追加实施结果和实测状态。

| 场景 | 用户操作 | 通过标准 |
| --- | --- | --- |
| 开店入口 | `/summon beloong:white_dragon` 后右键点击绿色选项，另对照 `/viscript_shop open beloong`、FTB 直接进入默认店，以及从选择器点进同一家店 | 白龙对白正确。打开具体店后快照反映符合条件的补货。选择器仅显示列表时不结算。 |
| 共享、个人库存 | 关闭启动重载，对两种库存模式分别用两个账号消费有限库存，等待测试周期后重新进店，并在未到期时正常停服重开 | 共享同一窗口只补一次，个人仅补当前玩家，重启在未到期时保留余量。已开界面重开后取新快照。 |
| 启动重载默认保留余量 | 配置两家店和其中一家店的规范化别名，先消费、再修改价格并降低另一有限商品的上限，然后在周期未到时重进存档 | 每家有效店只重载一次，新价格生效，已消费余量保留。仅超出新上限的旧余量封顶，列表外的店不受影响。 |
| 启动重置及首次开店 | 让有剩余库存记录的店跨补货窗口，再以 `resetStocksOnReload=true` 启动，随后第一次进店 | 启动恢复基准库存，旧周期记录清除。第一次开店只登记起点，无第二次补货。用 `false` 重跑时，已经到期的周期应在开店时正常结算。 |
| 个人和共享切换 | 关闭启动重置，周期未到时个人→共享→个人，以两个玩家分别核对 | 切回时使用各自原有余量及计时。跨过周期后按该模式记录正常结算。 |
| 编辑器持久化 | 分别只修改世界的运行定义，以及保存或上传修改后的服务端 `.shop`，再重启 | 运行定义按磁盘覆盖。保存到 `.shop` 的编辑内容在下次启动加载。 |
| 部分重载失败 | 在列表开头配置缺失或损坏的文件，后面保留有效文件 | 失败项有带 ID 的警告，旧定义与余量保留。有效店仍重载。 |
| 关闭与空列表 | 分别关闭启动开关、保留开关但清空列表，再加载存档 | 启动时没有重载，旧定义与余量保留。验证时可关闭周期补货，或在周期未到时检查。 |
| 触发时机 | 启动后登录、换维度、重复与白龙对话并执行 `/reload` | 白龙照常打开商店。启动重载日志不重复出现。 |
| 原有对话 | 走完末和地黄龙的一条 ChatBox 回复 | 组、页、阶段筛选和路线目标照常。 |

## 实施状态（2026-12-06）

A–F 已实施，初版有开发环境启动记录。收尾版完成 Java 21 构建及 27 项独立 Java 回归断言，作者实机验收待做。收尾版记录见配套修复计划。

- 依赖：`build.gradle` 增加 `viscriptshop-1408178:9413061`、`ldlib-626676:9786369`（各 `compileOnly` + `localRuntime`）；`neoforge.mods.toml` 增加 `viscript_shop` required `[1.2.5]`（AFTER / BOTH）。
- 注入：`mixin/viscriptshop/ViScriptShopServerUtilMixin` 注入四参数 `serverOpenShop` 的 `getPlayerVisibleShopInfo` 调用点；`run/logs/debug.log` 已出现 `Mixing ... ViScriptShopServerUtilMixin ... into com.viscriptshop.util.ViScriptShopServerUtil`。
- 补货/重载：`ShopRefreshData`（`beloong_shop_refresh`）、`ShopRefresh`、`ShopWorldReload` 落地；开发服务端实测 `[BeLoong] shop: reloaded 'beloong' from disk (8 categories, reset stocks: false)`。
- 对话：`NpcDialogueEntry.Reply` 增加 `open_shop`，`chatbox`/`group` 改可选并校验"恰好一种动作"；`NpcDialogueReplyPayload` 先验目标与快照、一次性消费会话，再按 ChatBox / 开店分发；白龙对话与中英键已入模组资源。
- **与设计的偏差（必要）**：`Shop` 实现 `IRuntimeFileProject`、`CategoryInfo`/`MerchantInfo` 实现 `StageRestricted`，这些接口来自商店 JAR 内嵌的 ViScriptLib，编译期不可见。因此 `ShopWorldReload` 的 `.shop` 解码与分类/商品遍历改为反射（`Shop.unwrapRuntimeTag`/`getRuntimeDataVersion`/`deserializeRuntimeInfo`），`.shop` 后缀与数据版本号在本地另抄常量；`ShopInfo` 与 `setShopInfo` 仍直接调用。运行时反射失败会 WARN 并保留旧定义，不影响其它店。
- 证据：`.\gradlew.bat build --rerun-tasks --no-build-cache --offline --no-configuration-cache` 退出码 0；`runClient` 到主菜单，`latest.log` 无 BeLoong ERROR/FATAL；`runServer` 正常启动并停服。为验证重载，开发运行目录放了一份 `run/ldlib2/assets/viscript_shop/shop/beloong.shop`（`run/` 不入库）。
- 双语 `%s` 与键集已核对（`zh=en=397`，无单边键）。游戏内验收由作者在独立测试存档执行。

