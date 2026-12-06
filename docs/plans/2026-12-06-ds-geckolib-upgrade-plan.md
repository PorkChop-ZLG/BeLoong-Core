# Dragon Survival & GeckoLib 升级兼容修复计划（2026-12-06）

- 基线：`ffdcf24`（`master`），`build.gradle` 依赖坐标已预先改好。
- 目标依赖（已在 `build.gradle:137-140` 落盘）：
  - Dragon Survival：`curse.maven:dragons-survival-420799:10073669`（原 `8973485` = `2.0.71`；本地参考树最新为 `2.0.78`）
  - GeckoLib：`curse.maven:geckolib-388172:9939003`（原 `8893490` = `4.9.3`；本地参考树最新为 `4.9.6`）
- 现行状态：**已实施，构建与 dev 客户端启动验证通过，待作者实机验收**（实施记录见文末 §实施记录）。

> 执行红线（见仓库根 `AGENTS.md`）：
> - 本仓库只改模组侧，**不碰**整合包实例目录（`D:\BeLoong\...`、`BeLoong-Server`、`【化龍】服务端`）。
> - **不执行 `git commit`**，由用户自行提交；不恢复 `local-repo/`。
> - Shell 为 Windows PowerShell 5.1：不用 `&&` / `||`，不用 `rg`，统计行数用 `(Get-Content <file>).Count`，`.NET` 静态文件 API（如 `ZipFile::OpenRead`）一律传绝对路径。

---

## 一、背景与已核实的兼容面

基于本地源码树 `D:\Minecraft\开源模组参考文件\DragonSurvival`（`2.0.71..2.0.78`）与 `D:\Minecraft\开源模组参考文件\Geckolib`（`4.9.3..4.9.6`）的静态核查结论：

1. **硬阻塞 1 — `DragonEmoteScreenMixin` 必现启动崩溃**：
   - DS 2.0.75（`f7893929c`）将 `DragonEmoteScreen#addEmote(String)` 改名为 `playEmote(String)`。
   - 本仓库 `src/main/java/com/zonlong/beloong/mixin/dragonsurvival/DragonEmoteScreenMixin.java:57` 仍注入 `"addEmote"`，且 `beloong.mixins.json` 默认 `defaultRequire = 1` ⇒ 客户端启动直接抛 `InvalidInjectionException`。
   - **上游已在同一次提交原生修复了 `emote == null` 断连崩溃**（改为动作栏弹提示并 `return`）。
2. **硬阻塞 2 — GeckoLib 最低版本抬升**：
   - DS 2.0.76（`e1093d1c3`）将 `geckolib` 依赖下界从 `[4.6,)` 抬至 `[4.9.5,)`；`build.gradle` 已同步换为 `9939003`，需在 `neoforge.mods.toml` 同步收紧依赖声明。
3. **其余 15 个 DS Mixin 与 GeckoLib 用法**：
   - 14 个 DS Mixin 目标类在 `2.0.71..2.0.78` 源码零改动；`ExplodeBlockEffect` 仅把爆炸交互常量从 `BLOCK` 改为 `MOB`，`apply(...)` 签名不变。
   - 本仓库无 GeckoLib Mixin；`NpcAttackAnimationController` / `DihuangLoongModel` / `MoModel` / `WhiteDragonModel` / `NpcRenderer` / `EmoteAnimationLookup` 所用 API 在 GeckoLib `4.9.3..4.9.6` 中兼容。

---

## 二、执行步骤

### 步骤 1：拉取新依赖并核对实际 jar 元数据与字节码

1. **不要加 `--offline`**（需要首次从 CurseMaven 下载 `10073669` 与 `9939003`；若遇到配置缓存锁超时再加 `--no-configuration-cache`）：
   ```powershell
   Set-Location 'D:\Minecraft\BeLoong-Core'
   .\gradlew.bat compileJava --rerun-tasks --no-build-cache
   ```
   > 说明：此步预期能通过或只用于触发依赖解析下载；`DragonEmoteScreenMixin` 的注入点错误只在客户端启动期暴露，编译期不会报错。

2. **核对实际下载的两个 jar 的版本号与依赖范围**（不要猜，直接读 jar 内 `META-INF/neoforge.mods.toml`）：
   ```powershell
   Add-Type -AssemblyName System.IO.Compression.FileSystem
   foreach ($pair in @(
     @('dragons-survival-420799', '10073669'),
     @('geckolib-388172', '9939003')
   )) {
     $root = Join-Path $env:USERPROFILE ".gradle\caches\modules-2\files-2.1\curse.maven\$($pair[0])\$($pair[1])"
     $jar = Get-ChildItem $root -Recurse -Filter '*.jar' | Select-Object -First 1
     Write-Output "=== $($jar.FullName) ==="
     $z = [System.IO.Compression.ZipFile]::OpenRead($jar.FullName)
     $e = $z.GetEntry('META-INF/neoforge.mods.toml')
     $r = New-Object System.IO.StreamReader($e.Open())
     Write-Output $r.ReadToEnd()
     $r.Close(); $z.Dispose()
   }
   ```
   - 确认 DS 实际版本（预期 `2.0.78`）与 GeckoLib 实际版本（预期 `4.9.6` 或 `>= 4.9.5`）。
   - **安全闸门**：如果实际版本高于本地源码树（`2.0.78` / `4.9.6`），先用 `javap` 核对全部 16 个 DS Mixin 目标类成员，再继续下一步。

3. **用 `javap -p` 复核关键 DS 类的真实字节码签名**（尤其是含 lambda 序号的注入点）：
   ```powershell
   $dsJar = (Get-ChildItem "$env:USERPROFILE\.gradle\caches\modules-2\files-2.1\curse.maven\dragons-survival-420799\10073669" -Recurse -Filter '*.jar' | Select-Object -First 1).FullName
   & 'D:\Java\jdk-21.0.11\bin\javap.exe' -p -cp $dsJar `
     by.dragonsurvivalteam.dragonsurvival.client.gui.screens.DragonEmoteScreen `
     by.dragonsurvivalteam.dragonsurvival.server.handlers.DragonDestructionHandler `
     by.dragonsurvivalteam.dragonsurvival.network.flight.ToggleFlight `
     by.dragonsurvivalteam.dragonsurvival.registry.dragon.ability.block_effects.ExplodeBlockEffect
   ```
   必须确认：
   - `DragonEmoteScreen`：已无 `addEmote`，改为 `public static void playEmote(java.lang.String)`。
   - `DragonDestructionHandler`：`lambda$destroyBlocksInRadius$1` 与 `lambda$checkAndDestroyCollidingBlocks$0` 仍在且签名未变。
   - `ToggleFlight`：`lambda$handleServer$1` 仍在且签名未变。
   - `ExplodeBlockEffect`：`apply(ServerPlayer, DragonAbilityInstance, BlockPos, Direction)` 签名未变。
   - 若任一 lambda 序号漂移，按 `javap -p -c` 反查新序号并同步更新对应 Mixin。

---

### 步骤 2：移除失效的 `DragonEmoteScreenMixin`（采用 DS 原生修复）

> 默认按推荐方案执行（删除旧 Mixin、改用 DS 2.0.75+ 原生 `emote == null` 提示）。
> 若用户另行指示要保留“按到无效键位时停掉当前全部表情”的行为，则改为保留该文件并仅把 `:57` 的 `method = "addEmote"` 改为 `method = "playEmote"` 并更新类 javadoc。

1. 删除文件：
   - `src/main/java/com/zonlong/beloong/mixin/dragonsurvival/DragonEmoteScreenMixin.java`
2. 编辑 `src/main/resources/beloong.mixins.json`：
   - 删除 `client` 数组第 9 行的 `"dragonsurvival.DragonEmoteScreenMixin",`。
   - 校验 JSON 合法（无多余逗号）：
     ```powershell
     Get-Content 'D:\Minecraft\BeLoong-Core\src\main\resources\beloong.mixins.json' -Raw | ConvertFrom-Json | Out-Null
     ```
3. 确认源码中无其他对 `DragonEmoteScreenMixin` 的引用：
   ```powershell
   Get-ChildItem 'D:\Minecraft\BeLoong-Core\src' -Recurse -File | Select-String -Pattern 'DragonEmoteScreenMixin'
   ```
   预期返回为空。

---

### 步骤 3：更新 `neoforge.mods.toml` 依赖版本下界

编辑 `src/main/templates/META-INF/neoforge.mods.toml`（约第 128–140 行）：

1. **`dragonsurvival`**：将 `versionRange="[2.0.53,)"` 抬高到 `"[2.0.75,)"`（或与步骤 1 实测一致的 `"[2.0.78,)"`），并在上方加简短注释说明：DS 2.0.75 起已原生修复无效表情键位断连并重命名 `DragonEmoteScreen#playEmote`，本模组不再携带 `DragonEmoteScreenMixin`，故要求 `>= 2.0.75`。
2. **`geckolib`**：将 `versionRange="[4.6,)"` 抬高到 `"[4.9.5,)"`（若步骤 1 确认 `9939003` 为 `4.9.6`，建议写 `"[4.9.6,)"` 并在注释注明：满足 DS 2.0.76+ 的 `[4.9.5,)` 要求，且 4.9.6 加回了 `GeoModel` 空壳字段以防整合包内第三方旧 Mixin 崩溃）。

> 本次不新增任何配置项或翻译键，无需改动 `Config.java` 或 `lang/*.json`。

---

### 步骤 4：全量编译打包与产物校验（零警告门禁）

1. 执行干净重建（输出需保留时间戳与退出码）：
   ```powershell
   Set-Location 'D:\Minecraft\BeLoong-Core'
   Get-Date -Format 'yyyy-MM-dd HH:mm:ss'
   .\gradlew.bat build --rerun-tasks --no-build-cache
   Write-Output "EXIT=$LASTEXITCODE"
   ```
2. 验收标准：
   - 退出码必须为 `0`。
   - **编译警告数必须为 `0`**（基线为 0，出现任何警告须排查消除）。
3. 校验产物 jar（按最新写入时间或精确版本号定位 `build/libs/beloong-1.1.0.jar`，不要 `Select-Object -First 1` 盲取）：
   ```powershell
   Add-Type -AssemblyName System.IO.Compression.FileSystem
   $jarPath = 'D:\Minecraft\BeLoong-Core\build\libs\beloong-1.1.0.jar'
   $z = [System.IO.Compression.ZipFile]::OpenRead($jarPath)
   Write-Output '--- check removed mixin class ---'
   $z.Entries | Where-Object { $_.FullName -like '*DragonEmoteScreenMixin*' } | Select-Object -ExpandProperty FullName
   Write-Output '--- beloong.mixins.json inside jar ---'
   $r1 = New-Object System.IO.StreamReader($z.GetEntry('beloong.mixins.json').Open()); $r1.ReadToEnd(); $r1.Close()
   Write-Output '--- neoforge.mods.toml (ds & geckolib) ---'
   $r2 = New-Object System.IO.StreamReader($z.GetEntry('META-INF/neoforge.mods.toml').Open())
   $r2.ReadToEnd() | Select-String -Pattern 'dragonsurvival|geckolib' -Context 0,3
   $r2.Close(); $z.Dispose()
   ```
   确认：jar 内无 `DragonEmoteScreenMixin.class`、`beloong.mixins.json` 无对应条目、`neoforge.mods.toml` 已包含新版本下界。

---

### 步骤 5：客户端启动验证（必跑 `runClient`）

> 原因：Mixin 改动与依赖升级后，应用期注入错误、方法/字段缺失、依赖版本不匹配只在客户端启动时暴露，`build` 全绿不足以结案。

1. 启动开发客户端：
   ```powershell
   Set-Location 'D:\Minecraft\BeLoong-Core'
   .\gradlew.bat runClient
   ```
   等待客户端完整进入主菜单（如可自动化或手动进入测试存档更好），随后正常退出。
2. 检查崩溃与日志：
   - 检查 `run\crash-reports\*-fml.txt`：不得产生本次启动的新崩溃报告；若失败，直接读其中 `Failure message:` 行定位真因。
   - 统计 `run\logs\latest.log` 中的错误（用 `[线程/LEVEL]` 口径）：
     ```powershell
     Select-String -LiteralPath 'D:\Minecraft\BeLoong-Core\run\logs\latest.log' -Pattern '\[[^\]]+/(ERROR|FATAL)\]'
     ```
     确认无 `beloong` / `dragonsurvival` / `geckolib` 相关的注入错误、加载错误、`NoSuchMethodError`、`NoSuchFieldError`、`Untranslated configuration keys`。
   - 检查 `run\logs\debug.log` 中 DS 相关 Mixin 的应用记录：
     ```powershell
     Select-String -LiteralPath 'D:\Minecraft\BeLoong-Core\run\logs\debug.log' -Pattern 'Mixing dragonsurvival\.'
     ```
     确认核心 DS Mixin（如 `ClientFlightHandlerMixin`、`ToggleFlightMixin`、`DragonDestructionHandlerMixin`、`DragonStateHandlerMixin`、`DSAttributesMixin`、`ExplodeBlockEffectMixin`、`MixinDragonGrowthHandler`、`TreasureBlockMixin`、`AbilityButtonMixin`、`AbilityAndPenaltyTooltipRendererMixin`）均成功应用。
3. 若验证期间改过 `run\config\*.toml`，收尾前必须还原。

---

### 步骤 6：回填本计划并输出验收清单

1. 将本文件顶部 `现行状态` 更新为「已实施，构建与 dev 客户端启动验证通过，待实机验收」，并在文末追加一节「实施记录」，附上：
   - 实际核对的 DS / GeckoLib jar 版本号；
   - 带时间戳的 `build --rerun-tasks --no-build-cache` 证据块（命令、退出码、警告数、产物核对）；
   - `runClient` 日志与 Mixin 应用核对结论；
   - 任何计划之外的实际变更。
2. 向用户交付实机验收清单（至少覆盖以下 5 项）：

| 编号 | 场景 | 期望表现 | 判据 |
|---|---|---|---|
| 1 | 龙表情热键（含切换龙种后按旧/无效键位） | 有效键位正常播表情；无效键位不掉线不崩溃 | 客户端无断连、动作栏弹出 DS 金色提示 |
| 2 | 龙飞行（展翅、滑翔、悬停、禁飞/飞行等级 < 0） | 滑翔手感、平视推力、暂停不瞬移、飞行等级门控正常 | 与升级前一致，无 `moved too quickly` |
| 3 | 龙模型渲染（背包界面 + 世界内 + 暂停/恢复） | 背包龙头跟鼠标、进世界不 T-pose、暂停无抽搐 | 视觉无错位/卡顿 |
| 4 | 本模组 NPC 动画（地黄龙 / 末 / 白龙） | 地黄龙头部跟随方向正确（左右不反向），攻击与表情动画衔接正常 | 头部跟随方向正常、无日志报错 |
| 5 | 龙技能方块爆炸（FTB 认领区 & `mobGriefing`） | 认领区内仍受保护不炸方块；关闭 `mobGriefing` 时不破坏方块 | 方块完好 |

> 整合包侧提醒（不在此仓库改）：整合包客户端与服务端需同步升级 Dragon Survival 与 GeckoLib（建议直接升 GeckoLib 至 `4.9.6`），并注意确认整合包内其他依赖 GeckoLib 的模组正常启动。

---

## 实施记录（2026-12-06）

### 1. 依赖实测

| 项 | 结果 | 证据 |
|---|---|---|
| Dragon Survival | `2.0.78` | jar 内 `META-INF/neoforge.mods.toml` 的 `version`；dev 日志 `Found valid mod file dragons-survival-420799-10073669.jar … versions {2.0.78}` |
| GeckoLib | `4.9.6` | 同上（`geckolib-388172-9939003.jar … versions {4.9.6}`） |
| 首次拉取 | 未加 `--offline`，`compileJava` 1m57s 内完成 | CurseMaven 缓存原先没有这两个 fileId |

### 2. 字节码 / 源码核对（16 个 DS Mixin 目标）

`javap -p` 打实际 jar：`DragonEmoteScreen` **已无 `addEmote`**，改为 `public static void playEmote(String)`（另有 `EMOTE_UNAVAILABLE` 常量）；`ToggleFlight.lambda$handleServer$1`、`DragonDestructionHandler.lambda$destroyBlocksInRadius$1` / `lambda$checkAndDestroyCollidingBlocks$0`、`ExplodeBlockEffect.apply(ServerPlayer, DragonAbilityInstance, BlockPos, Direction)` 均未变。

源码 diff（2.0.71=`6638c759c`、2.0.75=`c1c6b7b99`、HEAD=`b54e00aa1`=2.0.78）：16 个目标类**14 个零改动**；`DragonEmoteScreen` = 改名 + 原生 `emote == null` 守卫（动作栏金色提示 + `return`）；`ExplodeBlockEffect` = 1 行 `Level.ExplosionInteraction.BLOCK` → `MOB`（`apply` 签名不变）。本模组 import 的 **51 个 DS 类**在 2.0.75..2.0.78 之间源码**零改动**；`registry/dragon` + `common/codecs` 同期只有 `ProjectileEffect` 变动（**无 codec schema 变化**），DS 自带 `data/dragonsurvival` 零改动 ⇒ `data/beloong/dragonsurvival/dragon_ability/*.json` 的 schema 未变。

### 3. 实际改动

1. 删除 `src/main/java/com/zonlong/beloong/mixin/dragonsurvival/DragonEmoteScreenMixin.java`。
2. `src/main/resources/beloong.mixins.json`：`client` 数组去掉 `dragonsurvival.DragonEmoteScreenMixin`（9→8，总条目 56）。
3. `src/main/templates/META-INF/neoforge.mods.toml`：DS `[2.0.53,)`→`[2.0.75,)`、GeckoLib `[4.6,)`→`[4.9.6,)`，各附注释说明依据。
4. 无新增配置项 / 翻译键（`Config.java` 与 `lang/*.json` 未动）。

### 4. 证据块

```
2026-12-06 21:32:59
.\gradlew.bat build --rerun-tasks --no-build-cache --no-configuration-cache
BUILD SUCCESSFUL in 10s    EXIT=0    javac 警告 0（日志内仅 4 条「注:」）
产物 build\libs\beloong-1.1.0.jar   5,646,466 B   2026/12/6 21:33:10
jar 校验：无 DragonEmoteScreenMixin.class；beloong.mixins.json client=8 / mixins=48；
          META-INF/neoforge.mods.toml 内 versionRange="[2.0.75,)" 与 "[4.9.6,)"
```

`runClient`（21:33:24 启动 → 进主菜单 → 21:36:38 正常退出）：
- `run\crash-reports\` **无新增**文件；`latest.log` 无 `NoSuchMethodError` / `NoSuchFieldError` / `InvalidInjectionException` / `Mixin apply failed` / `Failure message` / `Untranslated configuration keys`。
- `debug.log`：`Mixing dragonsurvival.*` **13 条**（`AbilityButtonMixin` / `AbilityAndPenaltyTooltipRendererMixin` 是客户端懒加载类，主菜单阶段尚未加载，进世界抬头像才会出现）；**无** `DragonEmoteScreenMixin`。
- ERROR 计数（`[线程/LEVEL]` 口径）**331** 条，来源与升级前那轮完全同源：FTB 实体图标 152+152、字幕 16、GeckoLib 动画解析 6、`beyonddimensions` 中文路径 3、LowDragLib2 2。升级前那轮（`run\logs\2026-12-06-1.log.gz`）371 条，多出的是进过世界才有的 `RecipeManager` 26 / `LootDataType` 4；`GeckoLib: Unable to parse animation: attack_single/supernova` **升级前就存在**（旧 15 / 新 6，差别只是旧那轮多解析了几次）。

### 5. 计划之外 / 对计划的更正

1. **更正 §一.2 的版本归属**：GeckoLib 下界抬升发生在 `e1093d1c3`，该提交的 `gradle.properties` 标的是 **2.0.75**（与 `playEmote` 同版），不是计划写的 2.0.76 ⇒ toml 注释按 2.0.75 写。
2. **DS 下界取 `[2.0.75,)` 而非 `[2.0.78,)`**：2.0.75..2.0.78 之间本模组用到的 51 个 DS 类零改动；抬到 2.0.78 只会制造「装了 2.0.76/2.0.77 就启动硬失败」的风险（LM 已踩过：`versionRange` 不满足 = 启动失败，不是跳过）。
3. **GeckoLib 下界取 `[4.9.6,)`**（计划建议项）：4.9.6 加回了 `GeoModel` 的空壳字段（上游 "Re-add dummy fields because people keep mixin'ing them"），可防整合包内第三方旧 Mixin 崩；本模组自身无 GeckoLib Mixin。
4. **本轮未进世界**（计划 §5 的「进入测试存档更好」未做）：主菜单已覆盖启动期 Mixin 应用，世界内行为交给下方实机验收清单。

### 6. 未能验证

- 世界内运行时行为（下方 5 项验收全部未取证）。
- 整合包实例（`D:\BeLoong\...`）同步升级后的实际启动 —— 本仓库不碰整合包侧。
