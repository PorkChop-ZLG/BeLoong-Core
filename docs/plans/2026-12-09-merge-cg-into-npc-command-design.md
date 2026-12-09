# 将 `beloong cg` 合并入 `beloong npc` 指令设计

> 状态：**已实现**
> 适用分支：`NPC`（工作目录 `D:\Minecraft\BeLoong-Core-NPC`，仅改模组侧，整合包侧无需改动）
> 裁定摘要：用户确认 **签名 A（`cg <name>`）+ 策略 1（仅允许单只 NPC）+ 删除旧入口 `/beloong cg`**

---

## 1. 目标与核心决策

| 编号 | 决策项 | 最终方案 |
| --- | --- | --- |
| D1 | 指令签名（**方案 A**） | 在 `NpcCommand#actions` 中新增 `cg <name>` 动作，同时支持 `/beloong npc <targets> cg <name>` 与 `/beloong mynpc <type> cg <name>`；`<name>` 使用 `StringArgumentType.word()` 并挂 `CG_SUGGESTIONS`（动态列出 `CgRegistry.names()`）。 |
| D2 | 单目标约束（**策略 1**） | 过场动画同一时刻只能以单个 NPC 为锚点。若 `<targets>` 筛选出的 `NpcEntity` 数量 `> 1`，直接报错拒绝（新增语言键 `beloong.command.cg.multiple_targets`），不做“自动挑最近一只”的隐式降级。 |
| D3 | 删除旧入口 | 删除独立命令类 `CgCommand.java` 并移除 `BeLoongCore#onRegisterCommands` 中的注册，彻底收敛 `/beloong cg` 入口。 |
| D4 | 观众（viewer）与权限 | 维持原语义：权限等级 `2`（与 `NpcCommand` 既有 `requires` 一致）；观众为当前执行命令的玩家（`source.getPlayerOrException()`，非玩家执行时由原版给出标准“仅玩家可用”提示；`mynpc` 分支会在目标解析阶段先行报 `beloong.command.mynpc.not_a_player`）。 |
| D5 | 保持不变的部分 | `cg/` 包全部类（`CgAnimation`、`CgRegistry`、`CgCompletionHandler`、`MoEntrance`、`WhiteDragonEntrance` 等）运行期逻辑、序章自动开场（直调 `CgAnimation#playOpening`，不走命令层）、以及中途中断方式（`/fdlib fix cutscene`）均保持不变。 |

---

## 2. 模组与整合包引用盘点结果

已完成全量检索，确认删除 `/beloong cg` **没有任何运行期破坏性影响**：

### 2.1 整合包侧（`D:\BeLoong\.minecraft\versions\BeLoong`）
全目录扫描 `kubejs/`、`config/`、`defaultconfigs/`、`data/`、`datapacks/`、`docs/`、`fancymenu_data/`、`moonlight-global-datapacks/`、`patchouli_books/`、`resourcepacks/`、`template/`：
- **0 处引用** `beloong cg`、`CgCommand` 或 `beloong.command.cg.*`，整合包侧无需修改。

### 2.2 模组侧（`D:\Minecraft\BeLoong-Core-NPC`）

| 类别 | 文件与位置 | 当前引用 | 计划处理 |
| --- | --- | --- | --- |
| 删除类 | `src/main/java/com/zonlong/beloong/command/CgCommand.java` | 旧指令实现 | **删除文件**，核心校验与播放逻辑迁入 `NpcCommand#playCg` |
| 注册与 Javadoc | `src/main/java/com/zonlong/beloong/BeLoongCore.java:20,299-314` | `import CgCommand`、`CgCommand.register(...)`、Javadoc `{@link CgCommand}` | 删除 import 与注册调用，更新类/方法注释避免悬空 `@link` |
| 目标命令类 | `src/main/java/com/zonlong/beloong/command/NpcCommand.java:51-124,215` | 动作树与注释中提及 `CgCommand` | 在 `actions(...)` 中加入 `cg <name>`，实现 `playCg(...)`，更新注释 |
| Javadoc 清理 | `src/main/java/com/zonlong/beloong/command/EssenceCommand.java:37` | `{@link CgCommand}` | 从共享根字面量列表注释中移除 `{@link CgCommand}` |
| Javadoc 清理 | `src/main/java/com/zonlong/beloong/cg/instances/MoEntrance.java:98` | `/beloong cg <target> play mo_entrance` | 更新为 `/beloong npc <target> cg mo_entrance`（及 `mynpc` 示例） |
| Javadoc 清理 | `src/main/java/com/zonlong/beloong/cg/instances/WhiteDragonEntrance.java:45` | `/beloong cg <target> play white_dragon_entrance` | 更新为 `/beloong npc <target> cg white_dragon_entrance`（及 `mynpc` 示例） |
| 语言文件 | `src/main/resources/assets/beloong/lang/zh_cn.json:25-28`、`en_us.json:25-28` | `beloong.command.cg.{failed,not_npc,play,unknown}` | 复用 `play` / `unknown` / `failed`；移除不再使用的 `not_npc`；新增 `multiple_targets` |
| 历史文档 | `docs/plans/2026-09-30-*.md` 等旧归档文档 | 历史设计与审查记录 | 保留历史归档不回写，以本文档作为最新变更记录 |

---

## 3. 详细实现设计

### 3.1 指令树变更（`NpcCommand`）

在 [NpcCommand.java](file:///D:/Minecraft/BeLoong-Core-NPC/src/main/java/com/zonlong/beloong/command/NpcCommand.java) 中：

1. 新增补全器常量（与 `STATE_SUGGESTIONS`、`ROUTE_SUGGESTIONS` 并列）：
   ```java
   private static final SuggestionProvider<CommandSourceStack> CG_SUGGESTIONS =
           (ctx, builder) -> SharedSuggestionProvider.suggest(CgRegistry.names(), builder);
   ```
2. 在 `actions(...)` 中挂载 `cg` 子分支（自动对 `beloong npc` 与 `beloong mynpc` 双入口生效）：
   ```java
   targets.then(Commands.literal("cg")
           .then(Commands.argument("name", StringArgumentType.word())
                   .suggests(CG_SUGGESTIONS)
                   .executes(ctx -> execute(ctx, resolver, (npcs, source) ->
                           playCg(npcs, StringArgumentType.getString(ctx, "name"), source)))));
   ```
   - 合并后 Brigadier 树：
     - `/beloong npc <targets> cg <name>`
     - `/beloong mynpc <type> cg <name>`
   - 与现有 `play <animation>`（播表情）完全正交，无参数歧义。

### 3.2 执行与校验顺序（`NpcCommand#playCg`）

`execute(ctx, resolver, ...)` 已先行完成目标解析并保证 `npcs` 非空（且元素均为 `NpcEntity`）：
- `npc` 入口：若选择器未命中任何 `NpcEntity`，已报 `beloong.command.npc.no_targets` 并返回 `0`。
- `mynpc` 入口：若非玩家、未知类型或当前维度无归属分身，已由 `MynpcCommand` 报对应错误并返回 `0`。

进入 `playCg(List<NpcEntity> npcs, String name, CommandSourceStack source)` 后按 4 步逐条校验（均不静默）：

1. **必须由玩家执行**：`ServerPlayer viewer = source.getPlayerOrException();`
2. **仅允许单只 NPC（策略 1）**：
   ```java
   if (npcs.size() > 1) {
       source.sendFailure(Component.translatable("beloong.command.cg.multiple_targets", npcs.size()));
       return 0;
   }
   ```
3. **CG 名称必须存在**（fail-closed）：
   ```java
   Optional<CgAnimation> found = CgRegistry.byName(name);
   if (found.isEmpty()) {
       source.sendFailure(Component.translatable(
               "beloong.command.cg.unknown", name, String.join(", ", CgRegistry.names())));
       return 0;
   }
   ```
4. **交由 `CgAnimation#play` 执行**：
   ```java
   CgAnimation cg = found.get();
   NpcEntity npc = npcs.getFirst();
   if (cg.play(viewer, npc) == 0) {
       source.sendFailure(Component.translatable("beloong.command.cg.failed", cg.name()));
       return 0;
   }
   source.sendSuccess(() -> Component.translatable(
           "beloong.command.cg.play", cg.name(), npc.getDisplayName()), true);
   return 1;
   ```

### 3.3 语言键变更

复用 `beloong.command.cg.*` 命名空间（与 `NpcCommand` 内 `route` 复用 `beloong.command.route.*`、`tp`/`effect` 复用 `beloong.command.mynpc.*` 的既有风格一致）：

- **保留**：
  - `beloong.command.cg.play`
  - `beloong.command.cg.unknown`
  - `beloong.command.cg.failed`
- **移除**：
  - `beloong.command.cg.not_npc`（已由 `beloong.command.npc.no_targets` 统一接管，避免孤儿语言键）
- **新增**：
  - `zh_cn.json`：`"beloong.command.cg.multiple_targets": "过场动画只能指定单个 NPC（当前选中了 %s 个，请使用 limit=1 等选择器）"`
  - `en_us.json`：`"beloong.command.cg.multiple_targets": "A cutscene can only target a single NPC (%s selected; narrow the selector, e.g. with limit=1)"`

---

## 4. 验证计划

1. **编译与构建**：运行 `.\gradlew.bat build --console=plain`，确认编译 0 错、0 警告、无残留 `CgCommand` 引用。
2. **实机验收用例（`runClient`）**：
   - **Tab 补全**：`/beloong npc @e[type=beloong:mo,limit=1] cg ` 与 `/beloong mynpc beloong:mo cg ` 均补全 `mo_entrance`、`white_dragon_entrance`。
   - **旧入口移除**：输入 `/beloong cg` 不再出现补全且提示未知子命令。
   - **正常播放**：对单只末/白龙执行 `/beloong npc @n[type=beloong:white_dragon] cg white_dragon_entrance` 与 `/beloong mynpc beloong:mo cg mo_entrance`，正常播放并回显成功提示。
   - **多目标拒绝**：同时存在 2 只及以上 NPC 时执行 `/beloong npc @e[type=beloong:mo] cg mo_entrance`，拒绝播放并提示 `multiple_targets`。
   - **非 NPC / 未知 CG 名 / 非玩家执行**：分别触发 `no_targets`、`cg.unknown` 与原版仅玩家提示，均不静默、不抛未捕获异常。
