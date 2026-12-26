# 序章旧存档中「末」的私人分身可见性 · 实施与验收

rev 26 · 2026-12-27 · 以 `47aaf28` 为基线，保持核心 1.1.9。作者已确认[修复设计](2026-12-27-npc-legacy-visibility-design.md)。开发端已完成构建和服务端隔离验证，正式整合包与独立服均未部署。

## 实施清单

- [x] [NpcScripts](../../src/main/java/com/zonlong/beloong/npcstory/NpcScripts.java#L27) 在原有重复序章校验处提取起点与实际剧本键，随快照发布。查询只比较一次起点，无玩家通关缓存。
- [x] [StoryProgress](../../src/main/java/com/zonlong/beloong/npcstory/StoryProgress.java#L92) 用已有书签读取幕名，未匹配序章才查终点进度。[NpcStoryHandler](../../src/main/java/com/zonlong/beloong/npcstory/NpcStoryHandler.java#L91) 提供跨包查询。
- [x] [NpcEntity](../../src/main/java/com/zonlong/beloong/entity/NpcEntity.java#L1708) 保留 `keepAfterFinish` 短路，改用统一通关结果。保持开场、归属、重开、调试和交谈条件。同步更正实体和剧情声明的注释。
- [x] [PrologueVisibilityTest](../../src/test/java/com/zonlong/beloong/npcstory/PrologueVisibilityTest.java) 覆盖实际剧本键、重复序章、缺失书签与切幕。未增加依赖、配置、存档迁移或网络包。
- [ ] 正式环境按[验收表](2026-12-27-npc-legacy-visibility-design.md#五复现与验收设计)复核画面、重连、交谈和结局。

## 服务端隔离对照

Java 21.0.11、NeoForge 21.1.236，使用本机回环地址与临时端口。通过临时 Gradle 初始化脚本执行 `runServer`，游戏目录位于 `build/legacy-visibility-1227/game`。复制整合包的 `npc_story/mo.json` 和旧进度定义，最小序章使用相同起点、不同剧本键 `probe:chapter`。两名 NeoForge 模拟玩家调用真实的 `broadcastToPlayer`。直接设置进度与书签以隔离通关条件，未播放 CG，未连接真人客户端。

| 普通视角、已获起点、本人的私人分身 | 修复前 | 修复后 |
| --- | --- | --- |
| 已有旧终点，缺书签或缺幕名 | 隐藏 | 允许追踪 |
| 已有旧终点，当前幕为 `meet`，含开关调试后 | 隐藏 | 允许追踪 |
| 已有旧终点，当前幕为 `done` | 隐藏 | 隐藏 |
| 没有旧终点，当前幕为 `done` | 允许追踪 | 隐藏 |

基线运行 97.6 秒，服务端正常停止，回归断言按预期失败。修复后运行 98.6 秒，退出码 0，21 个检查点全部通过，末尾记录 `VIS_PASS`。两次均按探针结果判定。日志留在本机 `build/legacy-visibility-1227/{baseline,after}.log`，临时探针和启动脚本已移除。

- 未获得起点时隐藏。新玩家正常可见。普通视角看不到他人分身，调试时可见但无法与他人分身交谈。本人通过实体交谈检查。缺书签时查询前后玩家持久数据相同。
- 人为拒绝一次剧本重载，旧绑定仍有效。成功移除序章后恢复独立剧情判断，验证终点未取得、已取得、通关保留三种分支。重新加载可恢复绑定，清空快照后无残留。缺失声明时仍隐藏私人分身。
- 登记演员并调用实际巡检方法。进行中的分身保留，写入 `done` 后记录 `reason: finished, progress revoked: false`，旧终点仍在。
- 复测日志包含预期的拒绝重载错误与缺失声明警告。两轮均有开发环境原有的客户端类、配方、战利品与生成注册报错。未发现新增的非预期剧情错误。

## 构建与交付

02:04:04–02:04:27 执行 `.\gradlew.bat build --offline --rerun-tasks --no-build-cache --console=plain`，耗时 22.5 秒，退出码 0，编译警告 0，保留 API 弃用提示。JUnit 60 项通过，0 失败、0 跳过，含新增 4 项。测试日志有 1 条终端能力提示和既有音效负例的 4 条警告。

产物为 `build/libs/beloong-1.1.9.jar`，SHA-256 为 `EBA3CEE94B6D48013155FAA70DF620A1FA67328D0B4FA9FE37C56416FDD05F9F`。压缩包校验通过，清单版本 1.1.9。与原构建对照仅五个相关类及其内部类有差异，新增 `NpcScripts$PrologueBinding.class`。资源、清单、Payload 均未变，无探针与测试类。已通过 `javap` 核实成品保留短路并调用统一判断。

## 尚待实机验收

在测试服副本使用已有旧终点、书签仍在进行中的玩家。先确认本人分身已加载，关闭调试后靠近「末」，验证能看见并在有话题的幕按 F 交谈。重连后核对演员 UUID 和旧终点。另验新玩家开场、双人同场、超时重开、正常撤离与虚空跳关的加载回收，以及有无 LoongAuth 时的表现。隔离结果仅覆盖服务端判定，未读取原测试服玩家存档。

