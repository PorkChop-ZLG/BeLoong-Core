# 商店集成修复复核

> 本报告记录收尾修复前的发现。当前执行和验收状态见 [收尾记录](../plans/2026-12-06-shop-integration-review-fixes-plan.md#六收尾修复2026-12-06)。

2026-12-06 · 基线 `da7caea` · 复核当前未提交改动

**结论**　上一轮 7 项中，5 项已达到原设计，2 项只修了一部分。还需要一轮小修，集中在启动重载的结构校验、旧格式迁移和无效配置处理。

三名独立审查者分别检查商店结构、真实路径与迁移、对白及配置。主审核对实际依赖 JAR、构建产物、既有日志，并用独立 Java 进程验证部分边界。 [上一轮审查](2026-12-06-shop-integration-implementation-review.md) · [原设计](../plans/2026-12-05-shop-integration-design.md) · [本轮修复计划](../plans/2026-12-06-shop-integration-review-fixes-plan.md)

| 上一轮 | 复核结果 |
| --- | --- |
| 原第 1 项 · 坏文件保护 | 部分修复。拒绝缺分类键的空 NBT，允许显式空分类；仍可能接受损坏分类或商品。 |
| 原第 2 项 · 真实路径与大小写 | 已修复常规情况。本机 Java 21 验证 `BELOONG.shop` 会解析到真实拼写 `beloong.shop`，精确比较可以拒绝别名。 |
| 原第 3 项 · 旧数据迁移 | 部分修复。日志版本参数顺序正确，也开始读取上游开关；实际解码仍丢掉外层版本，已支持的旧包装仍会被拒绝。 |
| 原第 4 项 · 配置页空列表 | 已换允许空列表的定义，保留新增项种子。独立测试确认 `[]` 不回填；客户端界面仍待验收。 |
| 原第 5 项 · 对白商店 ID | 原设计已满足。当前 Codec 拒绝 `../bad`、`foo.shop`，并存储规范化后的合法 ID。 |
| 原第 6、7 项 · 补货周期及说明 | 正数亚毫秒实测返回 1 ms，0 仍关闭。中英文提示已区分共享固定窗口和个人完整周期。 |

## 严重

1. **损坏的分类或商品仍可能覆盖旧店。** 当前检查外层标签是否为列表及解码对象是否有值，没有核对原始列表中的条目类型、显式 ID 或商品数量。独立测试确认校验器会接受条目类型错误、解码结果为空的组合。实际依赖 JAR 的分类和商品还会为缺失 ID 生成新的 UUID，使旧余量即使保留也无法按原键命中。应验证原始或按版本迁移后的列表、关键 ID 及商品结构，核对解码前后 ID 与数量，并在写入前算完库存封顶。 [校验逻辑](/D:/Minecraft/BeLoong-Core-NPC/src/main/java/com/zonlong/beloong/compat/viscriptshop/ShopWorldReload.java:188) · [提交顺序](/D:/Minecraft/BeLoong-Core-NPC/src/main/java/com/zonlong/beloong/compat/viscriptshop/ShopWorldReload.java:164) · [上游库存键](/D:/Minecraft/开源模组参考文件/ViScriptShop/src/main/java/com/viscriptshop/gui/data/ShopSavedData.java:54)

## 重要

2. **版本和迁移开关仍未贯通实际解码。** 上游 API 应接收完整根标签。独立测试确认，仅外层声明版本 7 时，把内层单独交给上游会被识别为版本 1。合法旧版 `categoryInfos.payload` 也会在迁移后被现有的原标签校验拒绝。应每轮世界启动读取一次上游开关，将完整根标签交给解码器，并在开关开启、版本匹配时校验旧版包装及迁移结果。 [解码和开关](/D:/Minecraft/BeLoong-Core-NPC/src/main/java/com/zonlong/beloong/compat/viscriptshop/ShopWorldReload.java:249) · [旧包装校验](/D:/Minecraft/BeLoong-Core-NPC/src/main/java/com/zonlong/beloong/compat/viscriptshop/ShopWorldReload.java:199) · [上游迁移](/D:/Minecraft/开源模组参考文件/ViScriptShop/src/main/java/com/viscriptshop/gui/data/Shop.java:308)
3. **空白配置项会意外重载默认商店。** NeoForge 实际配置校正将 `reloadShops=[""]` 改成 `["beloong"]`。显式开启库存重置时也会影响该店余量。这是保留下来的边界问题。应由列表规格校验元素类型，由现有重载入口对非法或空白 ID 逐条告警并跳过。 [列表声明](/D:/Minecraft/BeLoong-Core-NPC/src/main/java/com/zonlong/beloong/Config.java:829) · [跳过无效项](/D:/Minecraft/BeLoong-Core-NPC/src/main/java/com/zonlong/beloong/compat/viscriptshop/ShopWorldReload.java:64)

## 可选

4. **校验和读取使用两个路径变量。** 可以直接打开已确认位于店目录的 `real`，并将别名拒绝日志改为描述真实路径或 ID 不一致。 [路径解析](/D:/Minecraft/BeLoong-Core-NPC/src/main/java/com/zonlong/beloong/compat/viscriptshop/ShopWorldReload.java:102) · [文件读取](/D:/Minecraft/BeLoong-Core-NPC/src/main/java/com/zonlong/beloong/compat/viscriptshop/ShopWorldReload.java:124)
5. **对白路径说明与实际规范化有出入。** `vendor/./shop`、重复斜杠和反斜杠会规范化为 `vendor/shop`，原设计允许这类规范化。建议修正文案及移回被分隔的 `Reply` Javadoc，省去对规范化后已不存在的符号做重复检查。 [商店 ID 处理](/D:/Minecraft/BeLoong-Core-NPC/src/main/java/com/zonlong/beloong/dialogue/NpcDialogueEntry.java:177)

## 已知取舍

- 不建议单独做一轮性能优化。修复第 1 条时，可以在校验阶段一次性提取分类 ID、商品 ID 和上限，供封顶阶段复用，顺带省掉按库存所有者重复反射同一批商品。 [封顶循环](/D:/Minecraft/BeLoong-Core-NPC/src/main/java/com/zonlong/beloong/compat/viscriptshop/ShopWorldReload.java:282)
- 正式整合包的 `beloong.shop` 有 8 个分类、513 件商品，关键 ID、列表和库存字段都齐全。整合包关闭旧数据迁移。旧文件兼容问题主要影响开启迁移的环境。

## 未能验证

- 本轮执行 Java 21 离线强制构建，退出码 0，测试任务为 `NO-SOURCE`。项目工作树未改源码或运行配置。本轮未启动游戏。
- 既有日志覆盖空 Compound 被拒及正常 `beloong` 仍加载 8 个分类。日志使用了拼写不同的 `BELEONG`，另用本机 Java 验证了真正的大小写别名 `BELOONG`。 [既有日志](/D:/Minecraft/BeLoong-Core-NPC/run/logs/latest.log:1289)
- 独立 Java 验证覆盖实际校验器、Codec、版本 API 和 NeoForge 配置校正，未运行完整存档写入流程。修复第 1–3 条后，需在独立存档验证坏分类或商品不会改变已有店的定义、余量和补货计时，合法旧店只在迁移开关开启时成功重读，以及配置页能清空、再新增列表项。
