# 商店与 NPC 对话集成设计

> 2026-12-06 收尾。商店在存档启动时重读定义，默认保留余量。已实施并完成构建与离线回归验证，游戏内验收待完成。配套 [实施计划](2026-12-05-shop-integration-plan.md) · [收尾记录](2026-12-06-shop-integration-review-fixes-plan.md#六收尾修复2026-12-06)。

## 1. 目标与范围

| 需求 | 行为 |
| --- | --- |
| 周期补货 | 按真实时间计算，每次打开具体商店时结算，可配置周期 |
| 对话开店 | 玩家通过 NPC 对话打开服务端数据指定的商店 |
| 存档启动重载 | 每次加载存档时自动重读清单中的商店定义，各店执行一次。支持总开关和多个商店 ID。默认保留余量并继续按原周期补货。只有显式开启 `shop.resetStocksOnReload`，重启才会重置清单内成功重载商店的余量。 |
| 白龙 | 在化龙核心模组内新增初始对白与绿色「打开商店」按钮 |

本次范围仅限化龙核心模组侧，整合包侧不做任何修改。白龙对白数据与语言键随模组资源分发，不写入整合包的 KubeJS 目录。商品进度解锁、商店 UI 和 `.shop` 数据结构不在范围内。

此前草案的 NPC 重载动作和回复冷却已撤销。NPC 的商店动作只有打开商店。ViScriptShop 原有的管理员命令及编辑器上传重载仍可使用，沿用各自的权限和原生重置语义。 [编辑器上传入口](/D:/Minecraft/开源模组参考文件/ViScriptShop/src/main/java/com/viscriptshop/gui/util/ShopEditorUploads.java:55)

## 2. 源码与实装基线

| 项目 | 已核实的行为 |
| --- | --- |
| 打开商店 | 四参数 `ViScriptShopServerUtil.serverOpenShop` 先规范化商店路径、取存档有效定义，再调用 `getPlayerVisibleShopInfo` 复制并填入当前玩家余量，最后发界面快照。两参数入口委托给四参数。FTB 默认商店、商店选择后的 RPC 和指定店的命令走同一路径。只打开选择器并不会生成某店快照。 |
| 基准与余量 | `ShopSavedData.merchantStocks` 按规范化商店 ID、库存所有者、商品键分层。无余量时返回**当前生效商店定义**中商品的 `stock`，存档定义优先于文件定义。共享所有者为 `ShopSavedData.GLOBAL_STOCK_OWNER`，个人为 UUID 字符串。 |
| 原生重载 | `/viscript_shop reload <店>` 走 OP2 命令，调用 `reloadOpenShop`。它丢弃该店存档定义与所有所有者余量，同时清空文件缓存。下一次读取才重读磁盘。 |
| NPC 对话 | 已有回复会话做实体、距离、阶段和选项快照校验。客户端只收到文本键及原始索引，点击后关闭界面，服务端结束处理时注销匹配会话。 |
| 整合包 | 目前 `isPersonalStock=true`、`ftbDefaultShop="beloong"`。目标文件是 `ldlib2/assets/viscript_shop/shop/beloong.shop`。整合包只作为运行环境与只读核对对象，本设计不修改其任何文件；白龙对白与语言键新增在模组资源中，目前没有需要覆盖的既有白龙对话。 |

上游源码为 `D:/Minecraft/开源模组参考文件/ViScriptShop` 的 `09f3998`。已用整合包内 ViScriptShop 1.2.5 JAR 核对公开方法和关键字节码。 [开店、重载与存档 API](/D:/Minecraft/开源模组参考文件/ViScriptShop/src/main/java/com/viscriptshop/util/ViScriptShopServerUtil.java:67) · [库存分层](/D:/Minecraft/开源模组参考文件/ViScriptShop/src/main/java/com/viscriptshop/gui/data/ShopSavedData.java:12) · [命令权限](/D:/Minecraft/开源模组参考文件/ViScriptShop/src/main/java/com/viscriptshop/command/ShopCommand.java:42) · [回复入口](../../src/main/java/com/zonlong/beloong/dialogue/NpcDialogueReplyPayload.java)

## 3. 设计

### 3.1 依赖和注入点

- 开发依赖使用 ViScriptShop `curse.maven:viscriptshop-1408178:9413061`（1.2.5）和 LDLib2 `curse.maven:ldlib-626676:9786369`（2.2.47 两端版）。两项各用 `compileOnly` 与 `localRuntime`。旧稿的 LDLib2 `9866424` 实为 2.2.48。 [ViScriptShop 发布文件](https://www.curseforge.com/minecraft/mc-mods/viscriptshop/files/9413061) · [LDLib2 2.2.47 发布文件](https://www.curseforge.com/minecraft/mc-mods/ldlib/files/9786369) · [LDLib2 2.2.48 发布文件](https://www.curseforge.com/minecraft/mc-mods/ldlib/files/9866424)
- `neoforge.mods.toml` 将 `viscript_shop` 声明为 `required`、`versionRange = "[1.2.5]"`、`ordering = "AFTER"`、`side = "BOTH"`。LDLib2 的必选关系由 ViScriptShop 的清单带入。联机双端都需安装。ViScriptLib 1.1.9 已内嵌于商店 JAR，代码只用外层商店 API 与 LDLib2 API，避免直接引用内嵌的类型。
- 两个上游 JAR 均把 JEI 声明为客户端可选。实装 JEI `19.64.0.455` 要求 NeoForge ≥ `21.1.238`，整合包为 `21.1.267`，NPC 开发工程为 `21.1.236`。本次开发依赖以无 JEI 为基线，完整整合包继续验证已有 JEI 入口。 [JEI 发布文件](https://www.curseforge.com/minecraft/mc-mods/jei/files/9205121) · [项目 NeoForge 版本](../../gradle.properties)
- `@Inject(method = "serverOpenShop(Lnet/minecraft/server/level/ServerPlayer;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;)V", ...)` 锁定四参数静态入口。在 `INVOKE` 目标 `Lcom/viscriptshop/util/ViScriptShopServerUtil;getPlayerVisibleShopInfo(Lnet/minecraft/server/level/ServerPlayer;Ljava/lang/String;Lcom/viscriptshop/gui/data/ShopInfo;)Lcom/viscriptshop/gui/data/ShopInfo;` 之前注入，此时第二参数已经规范化且商店有效。`remap = false`，`require = 1`。无效 ID、仅打开选择器和打开编辑器的请求均不登记时间。刷新执行异常应留下诊断，原生打开流程继续。
- 升级 ViScriptShop 时，同步修改依赖和精确版本约束，重新用 `javap -p -s -c` 核对入口和调用点，重新编译并实测开店。`require = 1` 使找不到注入点时在启动阶段报错，避免补货静默失效。发布页已核实上述文件号，实施时仍需检查 Gradle 实际解析的 JAR。

### 3.2 周期补货

采用按次结算。使用化龙核心自己的主世界 `SavedData`，存档名 `beloong_shop_refresh`。首次需要时从 `player.server.overworld().getDataStorage()` 取得。在生成快照前于服务端主线程判定时间，移除该店对应所有者的余量并清理空表。直接修改 `merchantStocks` 后显式调用 `ShopSavedData#setDirty()`，更新时间记录后单独调用化龙核心 `SavedData#setDirty()`。

基准库存来自 ViScriptShop 当前生效的定义。启动重载成功的商店使用本次从 `.shop` 解码并安装的定义。其余店及重载失败的店沿用上游存档优先、磁盘回落的读取规则。

| 库存模式 | 时间规则 | 到期操作 |
| --- | --- | --- |
| 全服共享 | 每家店记录周期毫秒数及 Unix 时间窗口 `floorDiv(now, periodMillis)` 的最大已处理值 | 删除该店 `GLOBAL_STOCK_OWNER` 的余量，保留历史个人余量 |
| 每玩家独立 | 每家店、每个 UUID 记录周期毫秒数及上次结算时刻，从该时刻算完整周期 | 删除该店、该 UUID 的余量，其他玩家和历史共享余量保持原样 |

- `shop.autoRefreshEnabled` 默认 `true`，`shop.refreshHours` 默认 `24.0`，放在现有 `SERVER_SPEC`。`refreshHours=0` 关闭，负数、非有限和无法安全换算的值判无效。正值转换成至少 `1 ms`，再参与除法。关闭时跳过读写。
- 首次见到某店或某店的玩家库存，只登记起点，保留旧存档余量。周期变更后首次观察到某项记录时重设起点，按新周期等待。窗口或时钟倒退时保留已处理的旧值，等时钟越过该值并满足原规则。离线跨过几个周期只结算一轮。
- 个人和共享模式各自保留余量和计时。切回旧模式时恢复它已有的记录，并照常判断期间是否到期。主动切换模式本身不清余量，也不重设计时。
- 默认启动重载保留补货时间，首次开具体店时仍可结算已经到期的周期。显式选择启动重置余量时，同时删除该店的共享和个人补货时间记录。下一次打开时只登记对应模式或玩家的起点，避免把同一轮重启结算成两次补货。
- 已打开的界面持有旧快照。重新进店才显示该次补货结果，实际购买继续由上游按服务端当前库存校验。两份 `SavedData` 随世界保存，验收用正常停服重启，不承诺崩溃时跨文件原子落盘。 [服务端购买核验](/D:/Minecraft/开源模组参考文件/ViScriptShop/src/main/java/com/viscriptshop/network/c2s/BuyMerchantPayload.java:126)

### 3.3 对话动作与会话

| 回复方式 | 字段和校验 |
| --- | --- |
| ChatBox | 同时提供合法 `chatbox` 和非空 `group`，`index` 缺省为 `0`，提供时为非负。原 ChatBox 资料无需改写。 |
| 打开商店 | 提供 `open_shop`，值为服务端指定的商店 ID。普通玩家通过现有对话校验后即可打开商店。 |
| 共用字段 | `text` 为翻译键，沿用 `start_advancement`、`end_advancement` 和默认 `false` 的 `stop_emote`。 |

将 `Reply` 的 `chatbox` 和 `group` 改为 `Optional<ResourceLocation>`、`Optional<String>`，把现有 `Reply.CODEC` 的两处 `fieldOf` 改成 `optionalFieldOf`，并为 `open_shop` 加 `optionalFieldOf`。用 `validate` 或 `flatXmap` 要求每条回复恰好选择 ChatBox 或 `open_shop` 其中一种。ChatBox 仍须提供 `chatbox` 和非空 `group`，`index` 保持可选。商店回复携带孤立的 `group` 或 `index` 时拒绝加载。现有 `chatbox` 加 `group` 的写法仍合法。

商店 ID 使用 `ShopHelper.normalizeShopLocation` 校验并保存规范化字符串。ID 是不带 `.shop` 后缀的相对逻辑路径，允许子目录。路径中的当前目录段和重复分隔符会被规范化，绝对路径、Windows 盘符或根相对路径以及父目录段会被拒绝。加载阶段解析数据，点击时检查商店是否可用。现有加载器会跳过无效对话文件并报告位置。

点击后沿用现有会话校验及消费顺序。先验证完整 `Reply` 快照、进度与动作目标，再一次性消费会话并执行动作。找不到商店时用 actionbar 提示，玩家可以重新右键开对话。ChatBox 成功分支继续更新 `LastDialogueNpc`。开店分支调用 `ViScriptShopServerUtil.serverOpenShop(player, id)`，目标由服务端回复记录提供，沿用现有对话协议和原生 UI。

### 3.4 存档启动重载

在现有 `SERVER_SPEC` 的 `shop` 分节添加配置。默认启用，并选择整合包现有的 `beloong` 商店。列表支持为空，配置在下一次加载存档时读取。

```toml
[shop]
autoReloadOnWorldLoad = true
reloadShops = ["beloong"]
resetStocksOnReload = false
```

1. 将批量重载接入 `BeLoongCore` 已有的 `ServerStartedEvent`。ViScriptShop 在主世界 `LevelEvent.Load` 初始化 `shop_info`，所以在服务端启动完成后处理。每个单人存档会话或专用服务器启动只运行一轮。玩家登录、切换维度和数据包 `/reload` 均不触发。开关关闭或列表为空时跳过这轮。 [化龙核心启动入口](../../src/main/java/com/zonlong/beloong/BeLoongCore.java#L334) · [上游主世界初始化](/D:/Minecraft/开源模组参考文件/ViScriptShop/src/main/java/com/viscriptshop/event/ShopServerEvent.java:15)
2. 批量入口先确认上游 `ShopSavedData` 已就绪。逐条规范化列表中的商店 ID，去重并保持配置顺序。无效项写日志，其余项继续。空白字符串由重载入口跳过，`reloadShops=[""]` 不会回填默认店，`reloadShops=[]` 直接跳过重载。重载入口由世界启动事件调用，无需玩家会话，也无需持久化完成标记。
3. 从 `LDLib2.getAssetsDir()` 与 `ShopHelper.SHOP_PATH` 解析 `id + Shop.SUFFIX`。确认真实路径仍在商店目录内、文件为常规文件且实际路径拼写与 ID 一致，然后打开已校验的真实路径。用 `NbtIo.readCompressed` 和 `NbtAccounter.create(16L * 1024 * 1024)` 预读。现有 `beloong.shop` 解压为 644,936 字节，原版读取器实测记账 2,561,420 字节，16 MiB 留出扩展余量。`ShopHelper.getShop(id, false)` 会把读取异常转为空标签，所以单独预读。
4. 每轮启动读取一次上游 `enableLegacyDataMigration`。用 `Shop.unwrapRuntimeTag()` 取店数据，以 `Shop.getRuntimeDataVersion(rootTag, unwrapped)` 识别版本。安装前检查分类、商品列表及其中的记录类型，核对非空且各自唯一的分类和商品 ID，并要求存在合法整数库存上限（`-1` 表示无限）。ID 不得包含上游库存键分隔符 U+001F。允许显式空列表。在开启迁移且数据为 v1 时，也接受上游的 `categoryInfos.payload` 和 `merchants.payload` 包装。将完整根标签传给 `Shop.deserializeRuntimeInfo(Platform.getFrozenRegistry(), rootTag, migrateLegacy)`，保留根或元数据中的版本信息。解码后核对分类、商品的数量、ID 与库存上限。文件缺失、压缩异常、结构错误或解码不一致时按店记录 `WARN`，保留旧定义、余量和计时，其余店继续。 [上游文件读取](/D:/Minecraft/开源模组参考文件/ViScriptShop/src/main/java/com/viscriptshop/util/ShopHelper.java:73) · [上游解码和迁移](/D:/Minecraft/开源模组参考文件/ViScriptShop/src/main/java/com/viscriptshop/gui/data/Shop.java:121)
5. 通过校验后在同一服务端主线程提交。默认用 `ViScriptShopServerUtil.setShopInfo(id, parsed)` 安装定义，保留已记录的余量和周期。商品用分类 ID 与商品 ID 区分。同一商品的新有限库存上限低于已记余量时，仅把旧余额封顶到新上限。库存上限调高时已保存余量照旧，缺少余量的记录由上游回落到新基准。用 `ShopSavedData#getMerchantStock` 在安装前算出需要封顶的余量，安装后用 `setMerchantStock` 应用结果。封顶复用预检得到的分类、商品和库存上限。成功提交后清一次文件缓存。
6. 当 `resetStocksOnReload=true` 时，改走 `reloadOpenShop(id)` 的原生重置，再安装已验证的定义，并清除该店的周期补货记录、标记化龙核心的周期存档为脏。成功日志 `INFO` 应标明店名和是否重置库存。配置外商店的定义、余量和计时不变。 [上游定义写入](/D:/Minecraft/开源模组参考文件/ViScriptShop/src/main/java/com/viscriptshop/gui/data/ShopSavedData.java:37)

列入 `reloadShops` 的商店以服务端 `.shop` 文件为启动时的定义来源。仅写入世界存档的商品或价格调整会被文件覆盖。在编辑器保存或上传到服务端 `.shop` 的内容会在下次启动加载。需要保留只存在于运行存档的调整时，将该店移出启动清单。 [编辑器保存源码](/D:/Minecraft/开源模组参考文件/ViScriptShop/src/main/java/com/viscriptshop/gui/data/Shop.java:512)

### 3.5 白龙对白与颜色

白龙对白与语言键全部随模组分发，整合包侧不改。模组已随包分发 `data/beloong/beloong/npc_dialogue/mo.json` 与 `beloong.dialogue.mo.*` 语言键，白龙沿用同一位置与命名。新增模组资源 `src/main/resources/data/beloong/beloong/npc_dialogue/white_dragon.json`（与整合包 `kubejs/data` 下的既有对话共用同一加载器和目录约定，模组数据包与 KubeJS 数据包一起参与重载）：

```json
{
  "entity": "beloong:white_dragon",
  "trigger": "any",
  "name": "beloong.dialogue.white_dragon.name",
  "pages": [{ "text": "beloong.dialogue.white_dragon.p1" }],
  "replies": [{ "text": "beloong.dialogue.white_dragon.shop", "open_shop": "beloong" }]
}
```

三条键写入模组自己的 `src/main/resources/assets/beloong/lang/zh_cn.json` 和 `en_us.json`，与 §3.6 的配置及提示键共用同一对文件；整合包 `kubejs/assets/beloong/lang/` 保持不动。既有对话选项使用 `§e`，新增绿色选项沿用同一格式。若日后需要由整合包覆盖同名键，KubeJS 资源包优先级更高，但本设计不依赖这一点。

| 键 | 中文 | 英文 |
| --- | --- | --- |
| `beloong.dialogue.white_dragon.name` | 白龙 | White Dragon |
| `beloong.dialogue.white_dragon.p1` | 我喜欢亮晶晶的东西，好想每天躺在财宝堆上睡觉。 | I love shiny things. I wish I could sleep on a pile of treasure every day. |
| `beloong.dialogue.white_dragon.shop` | §a打开商店 | §aOpen the shop |

### 3.6 模组配置与提示翻译

在 `src/main/resources/assets/beloong/lang/zh_cn.json` 和 `en_us.json` 同时添加下表键。配置节和各配置项显式调用 `.translation()` 绑定对应键。找不到商店的提示传入一个商店 ID，对应两端各一个 `%s`。

| 配置或提示 | 翻译键 | 中文 | 英文 |
| --- | --- | --- | --- |
| `shop` | `beloong.configuration.shop` | 商店 | Shops |
| `autoRefreshEnabled` | `beloong.configuration.shopAutoRefreshEnabled` | 启用周期补货 | Enable periodic restocking |
| `refreshHours` | `beloong.configuration.shopRefreshHours` | 补货周期（小时） | Restocking interval (hours) |
| `autoReloadOnWorldLoad` | `beloong.configuration.shopAutoReloadOnWorldLoad` | 加载存档时重读商店 | Reload shops on world load |
| `reloadShops` | `beloong.configuration.shopReloadShops` | 启动重载商店列表 | Shops to reload on world load |
| `resetStocksOnReload` | `beloong.configuration.shopResetStocksOnReload` | 启动重载时重置库存 | Reset stock when reloading on world load |
| 缺少商店 | `beloong.shop.not_found` | 商店「%s」不可用。 | Shop “%s” is unavailable. |

## 4. 验收

实施顺序和测试场景见配套计划。重点验收从 FTB 默认商店和选择器选店进入时的补货行为，以及默认重启保留余量、显式重启重置和随后首次开店各自的效果。白龙对白与语言键在模组资源内，验收不依赖整合包改动。用户执行游戏内验收。
