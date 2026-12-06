# ViScriptShop 与 NPC 集成实施复核

2026-12-06 · 基线 `46374e4` · 审查已跟踪和未跟踪的未提交改动

**结论**　启动重载、周期补货和白龙开店的主链已接通。构建和正常商店的启动重读有证据，启动重载的数据保护仍有缺口，实施计划暂不能判定全部完成。

三名独立审查者分别检查了启动重载、补货与依赖、NPC 对话与资源。主审复核实际依赖字节码、NeoForge 配置源码、构建产物和既有日志。 [设计](../plans/2026-12-05-shop-integration-design.md) · [实施计划](../plans/2026-12-05-shop-integration-plan.md)

## 完成情况

| 项目 | 复核结果 |
| --- | --- |
| A / F · 依赖、注入与构建 | Java 21 强制重新构建成功，退出码 0。Gradle 实际解析的 ViScriptShop 1.2.5、LDLib2 2.2.47 与正式整合包对应 JAR 的 SHA-256 相同。生成清单精确依赖 `viscript_shop [1.2.5]`。已核对四参数入口及快照调用描述符。产物包含 Mixin、新兼容类、白龙对话和中英语言文件，无额外嵌入依赖 JAR。 |
| B · 周期补货 | 在生成上游快照前结算，共享与个人库存各有独立计时，首见只登记，库存和计时改动分别标记待保存。极小正数周期存在偏差。 |
| C · 启动重载 | 接入 `ServerStartedEvent`，有总开关、逐店去重、16 MiB NBT 配额和可选重置。默认保留已有余量与计时的路径已接通。既有开发日志确认正常店 `beloong` 加载了 8 个分类，库存重置关闭。失败保护、旧格式及配置列表仍有缺口。 [开发日志](/D:/Minecraft/BeLoong-Core-NPC/run/logs/latest.log:2591) |
| D / E · NPC 对话与白龙资源 | 中英文各 397 个键，键集一致，无重复，缺店提示各含一个 `%s`。白龙对白自带绿色开店按钮，动作目标取自服务端回复，开店前沿用并消费原会话，旧 ChatBox 分支保留。商店 ID 的加载期校验不完整。 |

本轮构建命令为 `.gradlew.bat build --rerun-tasks --no-build-cache --offline --no-configuration-cache --warning-mode all`。构建输出有过时 API 提示，测试任务为 `NO-SOURCE`。 [开发 JAR](/D:/Minecraft/BeLoong-Core-NPC/build/libs/beloong-1.0.0.jar)

## 严重

1. **结构损坏的商店可以覆盖旧店。** 只要压缩和 NBT 语法合法，缺失 `categoryInfos` 的数据也能被上游解码成一个空 `ShopInfo`，通过当前判空检查并覆盖旧定义。开启库存重置时还会清掉原余量和计时。修法是提交前验证分类与商品结构、核对解码结果并完成封顶计算，保留合法的显式空分类列表。 [解码和安装](/D:/Minecraft/BeLoong-Core-NPC/src/main/java/com/zonlong/beloong/compat/viscriptshop/ShopWorldReload.java:121) · [上游解码](/D:/Minecraft/开源模组参考文件/ViScriptShop/src/main/java/com/viscriptshop/gui/data/Shop.java:121)

## 重要

2. **启动重载跳过了真实路径和实际 ID 检查。** 当前 `normalize` 与 `startsWith` 只校验书写路径，之后打开文件时仍会跟随链接。Windows 上大小写写错还可能读到同一个文件，却使用另一个库存键。修法是打开文件前核对真实目录边界与实际商店 ID 的大小写，按校验通过的 ID 提交。 [当前路径检查](/D:/Minecraft/BeLoong-Core-NPC/src/main/java/com/zonlong/beloong/compat/viscriptshop/ShopWorldReload.java:83) · [上游路径检查](/D:/Minecraft/开源模组参考文件/ViScriptShop/src/main/java/com/viscriptshop/util/ShopHelper.java:75)
3. **旧数据迁移不遵守上游开关，版本参数也传反了。** 当前按版本号决定是否开启迁移，正式整合包已将 `enableLegacyDataMigration` 设为 `false`。包装层与内层版本不同时，参数倒序还可能误判是否需要迁移。修法是沿用上游迁移配置，并按 `getRuntimeDataVersion(rootTag, unwrapped)` 做结构预检。 [当前调用](/D:/Minecraft/BeLoong-Core-NPC/src/main/java/com/zonlong/beloong/compat/viscriptshop/ShopWorldReload.java:149) · [上游调用](/D:/Minecraft/开源模组参考文件/ViScriptShop/src/main/java/com/viscriptshop/util/ShopHelper.java:94)
4. **游戏配置页删不掉重载列表中的最后一家店。** NeoForge 21.1.236 的 `defineList` 向界面提供最小长度 1，删除按钮受此约束。经主审复核，手写 TOML 的 `reloadShops=[]` 能直接通过校验，初审关于纯空列表被回填的判断不成立。修法是改用 `defineListAllowEmpty`，保留 TOML 与游戏配置页两种入口。 [配置声明](/D:/Minecraft/BeLoong-Core-NPC/src/main/java/com/zonlong/beloong/Config.java:829) · [配置页注册](/D:/Minecraft/BeLoong-Core-NPC/src/main/java/com/zonlong/beloong/BeLoongCoreClient.java:64)
5. **非法 `open_shop` 会作为可点击对白载入。** 回复解析只拒绝空白，未拒绝非法路径或 `.shop` 后缀，也未保存规范 ID。修法是在 Codec 中规范化、拒绝非法 ID，点击时继续检查商店实际存在。 [回复解析](/D:/Minecraft/BeLoong-Core-NPC/src/main/java/com/zonlong/beloong/dialogue/NpcDialogueEntry.java:193) · [设计 §3.3](/D:/Minecraft/BeLoong-Core-NPC/docs/plans/2026-12-05-shop-integration-design.md:67)

## 可选

6. **正数亚毫秒周期会静默关闭补货。** 转为整数后得到 0，偏离设计中的正值至少为 1 ms。修法是在通过有效性检查后将结果下限设为 1 ms。 [周期换算](/D:/Minecraft/BeLoong-Core-NPC/src/main/java/com/zonlong/beloong/compat/viscriptshop/ShopRefresh.java:94)
7. **补货提示将共享库存也描述为等待完整周期。** 实际共享库存跨固定窗口后就能结算。修法是同步调整配置注释和中英文提示，明确共享库存按固定窗口、个人库存按各自完整周期。 [中文提示](/D:/Minecraft/BeLoong-Core-NPC/src/main/resources/assets/beloong/lang/zh_cn.json:204) · [英文提示](/D:/Minecraft/BeLoong-Core-NPC/src/main/resources/assets/beloong/lang/en_us.json:204)

## 已知取舍

- 白龙对白和翻译随模组分发符合设计。正式整合包当前使用的化龙核心 JAR 不含新增功能，整合包侧未部署本次构建。
- 现有无 JEI 的开发客户端日志有两条上游错误，涉及 ViScriptShop 编辑器录制引导加载时找不到 JEI 类。无 JEI 属于设计允许的开发基线，日志仅证实引导加载失败。 [开发日志](/D:/Minecraft/BeLoong-Core-NPC/run/logs/latest.log:168)
- 显式开启启动重置会清除对应商店的余量与计时。启动重载名单内的定义以磁盘 `.shop` 为准。这两项都是已确认的设计行为。

## 未能验证

- 本轮未启动游戏。既有开发日志和字节码证明 Mixin 应用、正常文件重读与对话数据加载，实际点击对白、旧 ChatBox 交互、FTB 与选择器开店仍待实机验证。
- 库存方面仍待按计划实测两名玩家隔离、共享补货、正常重启后的余量和计时、显式重置后的首次进店，以及坏文件排在有效商店前时的隔离和数据保留。优先修复第 1–5 条，再用独立存档跑这些场景。
