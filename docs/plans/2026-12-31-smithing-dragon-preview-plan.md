# 锻造台龙模型预览实施与验证

2026-12-31 在化龙核心 `master` 实施[预览角度修复](2026-12-31-smithing-dragon-preview-design.md)。未变更版本号。

## 已完成

- 在 `beloong.mixins.json` 的 `client` 注册补丁，核对整合包 NeoForge 21.1.268 的调用描述符和龙之生存 2.0.78 的参数替换点。
- 19:08:47 至 19:09:26 使用 Java 21 执行 `.\gradlew.bat build --offline --rerun-tasks --no-build-cache`，退出码 0。109 项测试通过，无跳过。编译器有弃用 API 提示，测试日志的 6 条 WARN 来自开场音效和商店进度 ID 的无效输入用例。
- 核对字节码中的历史角度写入与恢复。新旧 JAR 解包比对仅新增 Mixin 类、修改注册文件。开发实例 `mods/beloong-1.1.10.jar` 与构建产物 SHA-256 均为 `8a48efe3a5b356a3a8f400b89a4807ccc00a5fc3e0755c610c749aa950d923c7`。

## 待实机验收

按用户要求未启动客户端，Mixin 运行时加载和视觉效果由用户验证。

1. 重启整合包，以龙形态打开空锻造台，观察身体朝向是否稳定，坐姿动画是否自然。
2. 放入装备并更换预览物品，确认装备外观正常，重新打开界面仍无抽搐。
3. 切回人类形态确认盔甲架显示正常。若仍抽搐，检查客户端 `logs/debug.log` 中 `SmithingScreenDragonPreviewMixin` 的加载记录。
