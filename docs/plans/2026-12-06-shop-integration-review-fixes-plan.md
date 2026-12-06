# 商店集成复核修复计划（2026-12-06）

- 基线：`46374e4`（工作树含未提交的商店集成改动）。
- 来源：`docs/reviews/2026-12-06-shop-integration-implementation-review.md`（ChatGPT，7 条）。
- 现行状态：**已实施，构建与离线回归通过，待游戏内验收**。早期方案及验证记录见 §1–5，最终实施以 §6 为准。

## 一、核实结论

7 条全部成立；其中第 1、4 条我做了实测，第 2、3、5、6、7 条按本仓库与上游源码核对（行号以当前工作树为准）。

| # | 复核结论 | 我的核实依据 |
|---|---|---|
| 1 | 成立（严重） | `ShopWorldReload.java:116-119` 只判 null；实测空 CompoundTag 的 `badtest.shop` 被加载为 `0 categories` |
| 2 | 成立 | 我方只做 `normalize + startsWith(书写路径)`；上游 `ShopHelper.java:75-98` 用 `listRuntimeFiles` + `toRealPath` |
| 3 | 成立 | 上游 `ShopHelper.java:94-95` 从 `Config.enableLegacyDataMigration` 取值，`Shop.java:146` 参数为 `(rootTag, shopTag)`；我方顺序反了 |
| 4 | 成立 | `defineList` → `NON_EMPTY`（`ModConfigSpec.java:487-489`、`:1134`），只约束配置页；实测 TOML `[]` 可通过且不重载 |
| 5 | 成立 | `NpcDialogueEntry.java:193-215` 只拒 blank；点击侧有 `catch RuntimeException`，不会崩但坏数据可入包 |
| 6 | 成立 | `ShopRefresh.java:94-99` 的 `(long)(hours * 3_600_000)` 对极小正数截断为 0 |
| 7 | 成立 | `zh_cn.json:204` / `en_us.json:204` 只写“完整周期”，共享库存实际按固定窗口 |

两点补充：

- 第 4 条中“手写 TOML `[]` 能通过校验”是对的：NeoForge 的 `test()` 只跑 validator，不看 sizeRange（`ModConfigSpec.java:1119-1121`），sizeRange 注释明确“Only used by the UI”。所以问题只在配置页，但修法应同时恢复“新增”按钮。
- 第 1 条的错误路径不限于空文件：缺 `categoryInfos` 或字段类型错误的任何 NBT 都会解码成空 `ShopInfo`；`reset_stocks=true` 时还会先清余量再覆盖。

## 二、修复批次

按依赖顺序：先“拒绝坏文件”，再“改配置/数据形状”，最后“改文案与常量”。所有改动都不新增依赖。

### A. 启动重载安全性（第 1–3 条）

1. **结构校验后安装** —— `compat/viscriptshop/ShopWorldReload.java:105-153`
   - 问题：解码结果没有分类/商品结构校验，缺 `categoryInfos` 的空 Compound 会覆盖旧店。
   - 修法：新增 `validateDecoded(ShopInfo parsed, CompoundTag unwrapped)`，满足以下全部才继续：
     - `unwrapped.get("categoryInfos")` 存在时必须是 `Tag.TAG_LIST`；列表为空但键存在 ⇒ 合法“显式空店”；
     - 解码结果为 0 分类且 `categoryInfos` 键不存在 ⇒ 拒绝（缺结构）；
     - 每个分类 id 非 blank、`getMerchants()` 非 null；每个商品 id 非 blank、`getStock() >= -1`。
   - 顺序固定：读文件 → unwrap → 解码 → **校验** → （可选）`reloadOpenShop`/`clearShop` → `setShopInfo` → `clampStocks`。校验失败只 WARN、保留旧定义，绝不触发 reset。

2. **真实路径与真实 ID** —— `ShopWorldReload.java:83-93`
   - 问题：`startsWith` 用的是书写路径，大小写别名/符号链接可绕过；Windows 下 `BELEONG` 会命中 `beloong.shop` 并被当成另一家店。
   - 修法：
     - `Path rootReal = root.toRealPath(); Path real = file.toRealPath();` 要求 `real.startsWith(rootReal)`（跟随符号链接后仍在店目录）；
     - 用 `rootReal.relativize(real)` 得到真实相对路径，去掉 `.shop` 得到 `actualId`；要求 `actualId.equals(normalized)` 且大小写完全一致，否则拒绝（含父目录大小写不一致）；
     - 后续 `setShopInfo`/`resetShopInfo` 一律用 `actualId`，不再用玩家给的字符串。

3. **迁移开关与版本参数** —— `ShopWorldReload.java:147-153`
   - 问题：`getRuntimeDataVersion` 的 `(rootTag, shopTag)` 参数顺序反了；是否迁移由 `version < 7` 推断，与上游 `enableLegacyDataMigration` 无关。
   - 修法：
     - 反射读 `com.viscriptshop.Config.enableLegacyDataMigration`（`ModConfigSpec.BooleanValue#get()`），结果缓存；读取失败只 WARN 一次并按 `false` 处理（宁可不动旧数据）；
     - 版本调用改为 `getRuntimeDataVersion(rootTag, unwrapped)`，仅用于日志与结构预检，不再决定迁移；
     - `deserializeRuntimeInfo(provider, unwrapped, migrateLegacy)` 的 `migrateLegacy` 直接用配置值。

### B. 配置页（第 4 条）

4. **换成允许空列表的定义** —— `Config.java:829-834`
   - 问题：`defineList` 带 `NON_EMPTY`，配置页删不掉最后一项，且没有“新增”。
   - 修法：改用 `defineListAllowEmpty("reloadShops", List.of("beloong"), () -> "beloong", s -> s instanceof String str && !str.isBlank())`（4 参，带新元素种子，恢复“新增”按钮）；默认值不变。

### C. 对话数据（第 5 条）

5. **`open_shop` 在反序列化时规范化并验形** —— `dialog/NpcDialogueEntry.java:193-215`
   - 问题：只拒 blank，绝对路径、`..`、`.shop` 后缀都能进数据包。
   - 修法：新增 `static String parseShopId(String raw)`，规则：
     - `strip()` 后非空；
     - `ShopHelper.normalizeShopLocation` 规范化（失败即拒绝）；
     - 拒绝以 `.shop` 结尾（大小写不敏感）、含 `\`、以 `/` 开头、任一段为 `..`；
     - 返回规范化后的字符串。
   - `Reply` 的 `open_shop` 改用 `Codec.STRING.comapFlatMap` 包装 `parseShopId`（错误信息写进 `DataResult`），点击时直接用已规范化的值，保留 `ShopCompat.isShopAvailable` 兜底。

### D. 常量与文案（第 6–7 条）

6. **周期至少 1ms** —— `ShopRefresh.java:94-99`
   - 问题：极小正数被截断成 0，补货静默关闭。
   - 修法：换算后 `return Math.max(1L, millis);`（配置上限不变）。

7. **说明改成与实现一致** —— `Config.java:815-819`、`zh_cn.json:204`、`en_us.json:204`
   - 问题：共享库存不是“各自满周期”，是固定窗口。
   - 修法：注释与 tooltip 改为「共享库存按固定窗口结算；个人库存按各自完整周期结算」/ “Shared stock settles on fixed windows; personal stock settles after each player's full period.”

## 三、验证

1. 构建：`.\gradlew.bat build --rerun-tasks --no-build-cache --offline --no-configuration-cache`，退出码 0、警告数 0。
2. 启动重载探针（`runServer`，临时改 `reloadShops`，验证后还原）：
   - 空 Compound `badtest.shop` ⇒ 出现 `rejected` WARN，`beloong` 仍加载 8 分类；
   - 合法 `beloong.shop` 复制为 `BeLoong.shop`，清单写 `BELEONG` ⇒ 拒绝（大小写不匹配）；
   - 清单写 `../beloong` ⇒ 拒绝（越界）；
   - 清单写 `[]` ⇒ 不重载、无 `not correct` 警告；
   - 正常 `["beloong"]` ⇒ `8 categories, reset stocks: false`。
3. 配置页（客户端手测）：能删到 0 项、能新增；`[]` 保存后重进存档不重载。
4. 对话：含 `open_shop: "../x"` 或 `x.shop` 的 JSON 在数据重载时被拒；正常 `beloong` 开店不变。

## 四、未能验证

- “显式空分类列表合法、缺键非法”依赖上游序列化一定写出 `categoryInfos` 键；若旧格式/迁移后的文件合法地省略该键，校验会误拒。规避：该规则只用于“解码结果为 0 分类”的情况，非空店不做此判。
- 反射读 `com.viscriptshop.Config.enableLegacyDataMigration` 依赖上游字段名；升级后需复核。
- 配置页新增/删除按钮为 NeoForge 客户端行为，留作者实机确认。

## 五、实施状态（2026-12-06）

已按 A–D 全部实施（未提交）。

- **A**：`ShopWorldReload.reloadOne` 改为 `toRealPath` + `relativize`：文件必须在店目录真实路径内，且由真实路径推出的 ID 必须与请求 ID **大小写一致**；新增 `validateDecoded`（0 分类必须由显式 `categoryInfos` 列表表达；分类/商品 id 非空、stock ≥ -1），校验在任何 reset 之前完成；解码顺序改为 `getRuntimeDataVersion(rootTag, unwrapped)`，迁移开关改为反射读 `com.viscriptshop.Config.enableLegacyDataMigration`（读不到按 `false` 并告警一次）。
- **B**：`Config.reloadShops` 改用 `defineListAllowEmpty("reloadShops", List.of("beloong"), () -> "beloong", ...)`。
- **C**：`NpcDialogueEntry.parseShopId` + `SHOP_ID_CODEC`（`comapFlatMap`）：拒空、拒 `.shop` 后缀、拒绝对路径 / `..` / `.` / 空段 / `:` / `\`，返回规范化 ID。
- **D**：`ShopRefresh.periodMillis` 下限 1ms；配置注释与中英 tooltip 改为「共享固定窗口、个人完整周期」。

验证：

- `compileJava --offline`、`build --rerun-tasks --no-build-cache --offline --no-configuration-cache`：均 `BUILD SUCCESSFUL`，退出码 0；产物 `beloong-1.0.0.jar` 5,638,036 字节。
- `runServer` 三探针（`reloadShops = ["badtest", "BELEONG", "beloong"]`）：
  - 空 Compound 的 `badtest.shop` ⇒ `'badtest' is structurally invalid (no category list and no categories); keeping the saved definition`；
  - 清单写 `BELEONG`（实际文件 `beloong.shop`）⇒ `not found at ...\BELEONG.shop`（拒绝；该目录对大小写敏感，未解析成别名）；
  - `beloong` ⇒ `reloaded 'beloong' from disk (8 categories, version 7, migrated true, reset stocks: false)`。`migrated true` 是因为 dev 的 `run/config/viscript_shop_config.toml` 里 `enableLegacyDataMigration = true`；整合包为 `false` 时这里应为 `migrated false`。
- 探针文件已删除、`run/config/beloong-server.toml` 已还原为 `["beloong"]`、服务端已停。

未验证（保留给作者）：配置页删到 0 项 / “新增”按钮（需客户端手测）；`../beloong` 越界拒绝未单独跑；显式空分类列表的样本未造。

## 六、收尾修复（2026-12-06）

本轮从 `7df08c0` 开始，修复第二次复核遗留的问题。 [复核报告](../reviews/2026-12-06-shop-integration-fixes-review.md)

- 启动重载先检查 NBT 分类与商品列表、记录类型、唯一 ID 和整数库存上限。显式空店有效，缺失列表或关键字段的文件会被拒绝。解码后再核对数量、ID 和库存上限，写入前先计算需要封顶的旧余量。
- 每轮存档启动读取一次 ViScriptShop 的实时迁移配置，把完整根标签交给上游解码。开启迁移时才接受 v1 的分类及商品 `payload` 包装。日志显示是否启用了迁移。读取用校验后的真实路径，拒绝大小写别名。
- 重载清单允许空列表，空白项由重载入口告警并跳过。白龙对白继续使用原有的规范化行为，并拒绝绝对路径、盘符、根相对路径、父目录和 `.shop` 后缀。保留原有 ChatBox 回复格式。

Java 21 离线强制构建通过。单独的 Java 回归探针通过 27 项断言，覆盖坏分类和商品、显式空店、v1 包装和实际依赖的迁移函数、外层版本、库存封顶预计算、空白配置以及对白 Codec。还只读验证了整合包中现有的 `beloong.shop`，其 8 个分类和 513 件商品均通过结构预检。本次没有启动游戏或修改运行配置。

### 待游戏内验收

1. 在独立存档用新 JAR 从白龙对白打开 `beloong`，购买一个限购商品并记录余量。保持 `resetStocksOnReload=false` 且补货周期未到，正常退出并重新进档，余量应保持。
2. 先让独立存档保存一份有效的商店定义，再将该测试实例中的 `.shop` 临时换成结构异常的副本。重进后应记录对应店的 `WARN`，旧定义、余量及计时应保留，配置里的其他有效商店仍应重读。测试完还原副本。
3. 在游戏配置页清空启动重载列表，保存后重进档，应没有该轮重载。再新增 `beloong`，下一次进档应重读一次。
4. 有旧版样本时，在隔离实例用同一个 v1 文件分别测试迁移开关打开和关闭。开启时合法包装应成功重读，关闭时应告警并保留原定义。
