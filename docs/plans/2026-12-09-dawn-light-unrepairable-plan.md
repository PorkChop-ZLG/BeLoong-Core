# 黎明曙光：封锁常规修复 + 紫水晶祭坛恢复耐久（执行计划）

状态：**已实施**（2026-12-09），待作者实机验收。
设计：`docs/plans/2026-12-09-dawn-light-unrepairable-design.md`（裁决见其 §8 rev 1）。

## 1. 步骤与结果

| # | 动作 | 结果 |
|---|---|---|
| 1 | `DawnLightEffect` 构造器追加 `.setNoRepair()` | ✅ `item/effect/DawnLightEffect.java:37-44` |
| 2 | 新增数据包配方 `data/beloong/recipe/amethyst_bless/dawn_light_blessing.json`（`time: 500`） | ✅ 新建目录（本仓库此前无 `recipe/`） |
| 3 | 设计文档更新（§8 rev 1 + 状态指针） | ✅ |
| 4 | `docs/自定义物品总设计.md:102` 补"不可修复 / 祭坛恢复" | ✅ |
| 5 | `compileJava` + `build` 取证 | ✅ 见 §3 |
| 6 | 整合包侧 `allow_repairing = "TOOLS_AND_ARMOR"` | ⛔ **未由智能体执行**（整合包侧文件，按约定不动；留给作者） |

## 2. 计划之外真实发生的事

- 原设计里的 `AnvilUpdateEvent` 处理器在实施前被裁掉（用户："铁砧不用拦截了，简化代码"）⇒ 本次**没有**新增 Java 类、**没有**改 `BeLoongCore`、**没有**动 mixin。
- 因此"两把曙光可铁砧合并成满耐久"成为**明确接受的取舍**（设计 §8.4），它成立的前提是整合包只发行一把——仓库里查不到发放点（loot / advancement 均无 `dawn_light`）。
- 高级附魔台这一侧交付的是**一行整合包配置**而不是代码；若没改，"不可修复"在实机上不成立。

## 3. 证据

- 构建：`.\gradlew.bat build --rerun-tasks --no-build-cache` → `BUILD SUCCESSFUL in 34s`，退出码 **0**，**警告 0 条**（基线 0）。
- 产物：`build/libs/beloong-1.1.2.jar`（mtime 2026-12-09 15:26:15），jar 内 `data/beloong/recipe/amethyst_bless/dawn_light_blessing.json` 存在且解析为 `type=cataclysm:amethyst_bless; ingredient=beloong:dawn_light; result=beloong:dawn_light; time=500`。
- 字节码：`javap -c` 打 `build/classes/java/main`，构造器末尾确为 `Item$Properties.setNoRepair()`（偏移 23）。
- 配方 schema 对账：安装版 `[灾变] L_Ender's Cataclysm 1.21.1-3.33.jar` 内 `data/cataclysm/recipe/amethyst_bless/blessed_amethyst_crab_meat.json` 与本配方同构（`ingredient{item}` / `result{id}` / `time`）。
- 未验证：祭坛的**实机计时**（5 秒）与高级附魔台按钮状态需要作者在客户端确认。
