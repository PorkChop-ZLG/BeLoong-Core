# BeLoong-Core 项目约定

本仓库是『化龍』整合包的核心模组（`beloong`）。工作区通用约定见 [上级 AGENTS.md](../AGENTS.md)。以下路径默认相对本仓库。

先看 `git status -sb` 和相关改动，保留用户的工作。默认只改本仓库，修改整合包或服务端文件须经用户明确授权。

**依赖必须通过远程 Maven 仓库解析，优先 CurseMaven，禁止使用本地 JAR 作为依赖。**

- 在 `build.gradle` 中用 `curse.maven:<slug>-<projectId>:<fileId>`，核对 Minecraft 版本、NeoForge 加载器和文件版本。CurseMaven 无对应文件时，改用提供该版本的其他远程 Maven 仓库。
- 编译和开发运行都禁止用 `files(...)`、`fileTree(...)`、`flatDir`、`mavenLocal()`、本地仓库或 `-P` 参数引入本地 JAR。不要从整合包 `mods/` 直接加载依赖。
- `localRuntime` 可以使用 Maven 坐标。允许 Gradle 正常缓存和只读检查 JAR。下载失败按第二节排查，找不到可用坐标时说明缺口，禁止改用本地文件。

## 一、项目入口与目录

Java 21 + NeoForge + ModDevGradle。游戏、加载器、映射和模组版本看 `gradle.properties`，插件、依赖和构建任务看 `build.gradle`。

Java 根目录为 `src/main/java/com/zonlong/beloong/`。`BeLoongCore` 负责公共注册、事件、重载、命令和网络，`BeLoongCoreClient` 负责客户端初始化，`Config` 管理 `CLIENT`、`COMMON`、`SERVER` 三类配置。

| 功能 | 包 |
|---|---|
| 注册与游戏对象 | `registry`、`block`、`item`、`entity`、`fluid` |
| 客户端表现与过场 | `client`、`cg` |
| 跨模组兼容、注入、性能保护 | `compat`、`mixin`、`perf` |
| 龙之生存技能与专项机制 | `ability`、`hellgate`、`dreadking` |
| NPC 对话、路线、剧本与表情 | `dialogue`、`route`、`npcstory`、`emote` |
| 世界生成、结构、传送石放置与财宝 | `worldgen`、`structure`、`waystoneplacement`、`treasure` |
| 传送、命令、网络与工具 | `teleport`、`transport`、`command`、`network`、`util` |

资源根目录为 `src/main/resources/`，客户端资源放 `assets/`，数据包内容放 `data/`。模组清单改 `src/main/templates/META-INF/neoforge.mods.toml`，避免直接改生成物。`src/generated/resources` 由 `runData` 生成，可不存在。

## 二、构建与验证

在本仓库根目录使用 Wrapper。按需选择命令。验证本轮编译或打包时保留 `--rerun-tasks --no-build-cache`。

```powershell
.\gradlew.bat compileJava --rerun-tasks --no-build-cache
.\gradlew.bat build --rerun-tasks --no-build-cache
.\gradlew.bat runClient
```

- 网络超时且依赖已缓存时加 `--offline`。缺少缓存时联网解析。配置缓存锁超时才加 `--no-configuration-cache`。
- 修改 Mixin 必须实际启动开发客户端。查 `run/logs/debug.log` 中该类的 `Mixing … into …`，另核对功能表现。启动失败先看本次 `run/crash-reports/*-fml.txt` 的 `Failure message:`，再查日志首个相关异常。
- 区分编译、打包、启动和实机验收。报告时间、命令、退出码、警告数与产物核对结果，追查新增警告。构建失败时不能沿用旧 JAR。
- 核对本次 `build/libs/<mod_id>-<mod_version>.jar` 的条目和相关字段。移除临时探针、确认未打包并还原测试配置。需要实机验收时列出编号、场景、预期和判据。
- 性能改动用相同场景的 spark 前后数据和帧时间对照，不能用 CPU 采样占比推算 FPS。

## 三、源码与排查

- 原版和 NeoForge 优先读 `build/moddev/artifacts/neoforge-<neo_version>-sources.jar` 或对应的 `build/review-src/neoforge-<neo_version>/`。字节码看同版本 `-merged.jar`。
- 第三方参考目录只读。先用 `rg` 定位再精读，必要时用 `Select-String`。新增开源参考时完整克隆到工作区的开源参考目录，查历史用 `git show`、`git grep`，不切换参考仓库的分支。
- 参考源码可能是 fork 或不同版本。按 Maven 坐标定位 Gradle 缓存中的实际 JAR，用 `javap -p -c -l -classpath <jar> <类全名>` 核对声明、签名和行号。查事件实际触发处、状态写入点及 lambda 内的条件。结论附来源路径和行号。
- 复现崩溃要写明触发条件、配置路径与键、游戏命令、对照组和日志判据。

## 四、Mixin 与可选兼容

- 原版放 `mixin/minecraft/`，第三方按目标模组分包。命名 `*Mixin`、`*Accessor`。增删改名同步 `src/main/resources/beloong.mixins.json`，客户端专属项进 `client`。
- 新增 `@Mixin`、注入器、`@Shadow`、`@Accessor`、`@Invoker` 及引用具体成员的 `@At` 显式写 `remap = false`。注入目标方法的实际声明类，必要时按实例限范围。核对处理器签名，`@Inject` 必须带对应的 `CallbackInfo` 或 `CallbackInfoReturnable<T>`。
- 可选兼容同时核对 Gradle、清单和 Mixin。开发依赖通常用 `compileOnly` + `localRuntime`，清单声明 `type="optional"`，按需设 `side`、`ordering` 和 `versionRange`。按作者约定，清单不声明 `yuushya`，不给 `betterendisland` 加版本限制。
- 可选或未声明模组的目标类用 `@Pseudo`，注入器用 `require = 0`。本项目 `injectors.defaultRequire = 1`。放宽匹配数量不能修复签名错误。涉及原版或龙之生存私有成员、lambda 或序号时，在设计里登记升级必查项。

## 五、语言与配置

- `src/main/resources/assets/beloong/lang/` 下 `zh_cn.json`、`en_us.json` 同步维护键、格式占位符和 `§` 颜色码。格式化文本的字面百分号写 `%%`。可点击选项默认用 `§e`。对话数据存翻译键。
- 为配置节和配置项补齐 `beloong.configuration.*` 双语翻译，通用键用显式前缀避免冲突。本机有脚本时用 `python tools\check_lang_parity.py` 核对，否则直接比对语言文件。

## 六、工作边界

- 模组提供机制、判据和数据入口，整合包维护实际进度与最终配置。开发端用 `run/config/`、`run/logs/`。实机整合包在 `D:\BeLoong\.minecraft\versions\BeLoong`，服务端相关目录为 `..\BeLoong-Server\`、`..\化龍服务端\`。
- 核实目标实例的模组、配置和日志并注明来源。开发端日志用 UTF-8，整合包日志出现乱码时核对 CP936。开发端通过不代表整合包已验收。

## 七、代码放置与端隔离

按第一节的功能分包。公共代码不得直接依赖客户端专属类，客户端逻辑从客户端入口注册。双端共用对象在公共端注册。新增可重载数据沿用现有 Codec 和服务端重载机制，从 `BeLoongCore.addServerReloadListeners` 追踪注册。

## 八、代码审查

- 审查任务先出报告，等用户裁定再修。用户允许委派时由 2–3 名子代理分工，逐条复核，合并为 `docs/reviews/YYYY-MM-DD-<slug>-*.md`。区分自审和独立审查。
- 按严重、重要、可选、已知取舍分节，全篇连续编号。每条写 `文件:行号`、问题和修法。已裁定的取舍单列，末尾列出未能验证的事项。

## 九、文档与留痕

- 功能改动在 `docs/plans/` 成对维护 `YYYY-MM-DD-<slug>-design.md` 和 `YYYY-MM-DD-<slug>-plan.md`。已有系统以 `docs/<系统>总设计.md` 为准。数值对照实际数据 JSON，写明口径。
- 决策变更追加「修订 rev N」及日期，记录裁定人、理由和未采纳方案，标明被取代的章节。顶部指明现行版本，收尾如实回填实施、验证及计划外变化。
- `memory/`、`tools/` 被 Git 忽略，干净克隆可能没有，禁止强制提交或加白名单。接手陌生系统时若有 `memory/decisions-log.md`，先查相关条目并对照当前分支。跨环境需保留的结论写入 `docs/`。

## 十、协作方式

中文简答。讨论方案时给选项、推荐和代价。仅要求排查或讨论时不改文件。能用现有命令或配置验证关键假设时优先验证。以用户最新裁定和实机证据为准，发现与推断不符时说明并更正。默认不增配置项，新增配置节须经用户明确同意。

## 十一、实现约定

- 日志用英文 ASCII、`[BeLoong] <subsystem>: <message>` 和 SLF4J `{}`。多行 tooltip 拆成多个 `Component`，不依赖 `\n`。
- 复用第三方状态和判定。读取可选属性前确认已注册且实体拥有该属性。`getAttribute()` 可返回 `null`，`getAttributeValue()` 返回 `double`。
- 数据标签引用可选模组条目写 `"required": false`。同一标签默认合并，追加时用 `"replace": false`。覆盖前核对低优先级数据。
- 状态机检查初始化、累积、钳制、衰减和复位，尤其注意跨世界和切形态。暂停时停止累加，保留必要清理。零附近的对称权重用绝对值并检查连续性。
- 取消移除事件按当前对象判断，区分主动移除和自然到期。改阵营兼容时同时检查主动选敌与受击反击的 `isAlliedTo` 调用。
- 提交由用户完成，智能体不执行 `git commit`。

## 十二、维护本文件

只保留跨任务约定和稳定入口。版本、分支、数量与构建耗时按需现场核对。单模块排障细节写对应文档，本机可查 `memory/learned-patterns.md`。
