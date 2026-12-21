# 黑暗二重身 4.6.0 的多语言兼容设计

2026-12-21，已按用户选定的方案 B 实施。开发依赖取 CurseMaven `dark-doppelganger-1110803:9676803`，可选依赖声明维持 BOTH。原有阶段切换修复独立保留。

## 文本归属

- 核心的 `compat/darkdoppelganger/DoppelgangerTranslations.java` 管理 31 组匹配规则和英文回退。核心不复制整合包语言文件。
- 整合包的 `kubejs/assets/darkdoppelganger/lang/{en_us,zh_cn,vi_vn}.json` 维护 `beloong.darkdoppelganger.*`。每个客户端按本地语言解析参数。既有击杀进度由 KubeJS 覆盖。
- 只拦截本模组指定的文字构造或传参处。保留未知原文、召唤者名字、击杀者显示组件与样式。伤害类型仅翻译确定的箭矢、近战两类，其他保留上游提供的名称。旧存档中已保存为固定字面文本的实体自定义名不作批量迁移。

## 血条与容错

服务端 BossEvent 保持英文，读档时同样处理。客户端只在 `DarkDoppelBossBar.renderBossBar` 内，经过 `setCanceled(true)` 之后修饰 `BossEvent.getName()`，由原绘制方法测量译文并居中。额外检查事件取消状态，避免切片边界变化时干扰前置判断。不接管贴图、位置、生命值或游戏逻辑。预期未匹配时沿用原文。上游若改动方法描述符或移除类型仍需重新验证。

所有新 Mixin 用 `@Pseudo`、`require = 0`、`remap = false`。血条只在 client 列表注册。原有 `DarkDoppelgangerPhaseGoalRebuildMixin` 保持独立，后续上游修复时可单独评估去留。

## 升级检查

在核心根目录使用 Python 3.10+ 和 JDK 21 的 javap。脚本不启动游戏，不联网，不执行待查 JAR 的代码。

```powershell
$pack = 'D:\BeLoong\.minecraft\versions\BeLoong'
python -X utf8 scripts/check_darkdoppelganger.py $pack
python -X utf8 scripts/check_darkdoppelganger.py $pack --jar 'D:\Downloads\darkdoppelganger-4.6.0-1.21.1.jar'
```

退出码 0 表示静态检查通过，1 表示有差异，2 表示输入或工具出错。脚本对比 `scripts/darkdoppelganger-sites.json` 中的签名、literal 调用次数及字符串（含动态拼接片段），检查血条顺序、阶段修复、三语翻译和占位符。无法推断所有间接生成的文本、其他模组的变换或实际画面。未翻译的玩家名和空格也在基线中，以便审查变动。

发现差异后先复核原始字节码。若上游已有翻译，撤销对应拦截。若出现新文案，更新集中映射、相关局部拦截和三语资源。重新运行隔离客户端核对后，用 `--snapshot` 输出到临时文件，人工对比后再替换基线。勿直接覆盖基线跳过审查。
