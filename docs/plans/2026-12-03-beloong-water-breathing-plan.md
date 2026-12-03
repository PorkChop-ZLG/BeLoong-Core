# 化龙池水下呼吸实施计划

状态：已执行，Java 编译通过

1. 在 `BeloongWaterContactHandler` 中判断玩家是否需要续期水下呼吸，并在续期分支和祭坛分支间复用池水接触检测。
2. 在《龙宫维度总设计》追加修订，记录水下呼吸的触发条件、续期与出水行为。
3. 按用户要求，以 `.\gradlew.bat compileJava --rerun-tasks --no-build-cache` 验证编译。
