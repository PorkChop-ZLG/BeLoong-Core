# 1.4.1fix 热修复清理实施与验收

现行 rev 27 · 2026-12-29 · [设计](2026-12-29-hotfix-cleanup-design.md) · 代码基线 `4c8fb60`

## 已完成

- [x] 核心更新至 1.1.10，剧情通道版本更新至 12。分开警报确认和落幕关闭，服务端按本人现有书签和撤离记录校验。无有效书签时不因回执创建剧情数据。
- [x] 移除固定 18 秒提示、延迟重发和四条硬编码中文回退。登录、跨维度恢复仅处理尚待落幕的记录。未改整合包、独立服和龙魂专项。
- [x] 更新保护状态测试，覆盖长时间黑屏、错误及重复回执、重连、非死亡克隆、旧计时记录、超时、跳关、攻击及复活。检查两种回执的消息 ID 和 UUID 编解码。
- [x] 更新结局验收脚本，保留原任务差量校验入口。原基线有 33 个任务，当前龙宫章节有 30 个。原剧本第 533 行已在整合包 `da5229ea` 改为“快跳！”。新增核心单独更新时的检查方式，按指定整合包提交对照整章及中越两份任务文本，并检查三处奖励和跳关条件。

## 本机复核

在化龙核心根目录使用 Java 21。各命令退出码均为 0。

```powershell
$instance = 'D:\BeLoong\.minecraft\versions\BeLoong'
$jar = 'build/libs/beloong-1.1.10.jar'
.\gradlew.bat build --rerun-tasks --no-build-cache --offline
python -B -X utf8 tools/check_lang_parity.py
python -B -X utf8 src/test/python/check_prologue.py --instance $instance --jar $jar
python -B -X utf8 src/test/python/check_scenes.py --instance $instance
python -B -X utf8 src/test/python/check_finale.py --instance $instance --jar $jar --quests-release 85d0d9c2
```

- 最终构建 16:48:41 至 16:49:02，耗时 21 秒。21 组、79 项通过，失败、错误和跳过均为 0。保护 16 项、结局规则 4 项。编译警告 0，编译器提示既有弃用 API。测试日志有 4 条非法音效负例的预期警告。
- 506 个中英键、56 幕、21 个场景、17 个对话结果、337 个序章双语键、67 条结局台词或选项和 8 条结局字幕通过。反向测试指定 `719e51c0` 时，检查按预期在龙宫章节差异处失败，退出 1。
- 核对 JAR 完整性、清单版本、双语保护键、两个回执类和服务端注册字节码。旧共用回执、测试类和临时探针未打包。SHA-256 为 `760B5F7EA7EBE3337D8D83F28F2A4CB19E4A10C7CF6F9631FF39D7C24CF65676`。本机日志见 `build/hotfix-cleanup/`。

## 尚未实机验收

1. 配套新版双端连接，正常撤离后停留 30 秒。确认黑屏期间不发开始提示，点击淡出后只提示一次，原定 60 秒到期。
2. 落幕中断线，保护仍有效时重连。核对补发和原截止时间，已显示后重连不再提示。跨维度、跳关、复活、主动攻击各走一次。
3. 检查旧档中的剩余保护与已显示状态。核对旧端和新版的剧情通道协商结果。未进行真实联机、游戏画面或旧档加载测试。

未部署。发布时双端使用同一套核心。回滚时两端一同恢复原版本。
