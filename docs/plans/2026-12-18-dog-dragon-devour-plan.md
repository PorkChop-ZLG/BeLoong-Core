# 神龙吞噬者兼容实施与验收

## 执行记录

- [x] 在主仓库 `master` 快进至 `6b8e82f` 后核对整合包实际安装的 hotfix2 字节码。首次 `getHealth` 位于偏移 119，局部变量中只有一个 `EnderDragon`。
- [x] 注册通用 `dog.DragonDevourHandlerMixin`，声明 DoG 为可选依赖。开发依赖以文末修订为准。
- [x] 指定与不指定 DoG 路径分别执行 `gradlew.bat build --rerun-tasks --no-build-cache`。部署构建用临时 Gradle 初始化脚本排除了本机编辑器的 `spyglass.json`。
- [x] 在独立 JVM 中用 Mixin 和 MixinExtras 将成品内的兼容类应用到实际 DoG 类，确认仅注入一次，ASM 校验通过。用替身对象验证 `DYING` 与其他阶段各自在 0、1、20 血时的分支。
- [x] 备份旧核心并部署到整合包，核对 SHA-256。未启动客户端。

## 作者实机验收

- [ ] 在 DoG 尚未记录首杀演出的存档中，给飞行中的末影龙致命一击。返航期间不提前演出，归零后播放一次吞噬演出。
- [ ] 奖励开关开启时，触发约 200 刻后，中央祭坛上方出现龙魂碎片。日志可查 `[DoG-dragon] cameo trigger` 和 `releasing the devour reward`。
- [ ] 再次击杀可正常获取奖励，首杀演出不重复。栖息状态直接死亡也应正常结算。

## 修订 rev 2（2026-12-18）开发依赖改用 CurseMaven

按作者要求移除本地 JAR 参数。编译和开发运行均使用 `curse.maven:dog-1630975:9517708`，对应 [NeoForge 1.21.1 的 1.2.0 hotfix2](https://www.curseforge.com/minecraft/mc-mods/dog/files/9517708)。上文指定本地路径的构建记录仅供追溯。
