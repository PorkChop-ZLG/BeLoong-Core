# 序章商店兼容实施与验收

现行 rev 23 · 2026-12-26。早期构建与验证记录保留供追溯。

## 已完成 · 2026-12-26

1. 核心基线 `538987e`，整合包基线 `68b88c17`。只读检查旧档，发现已完成或已跳过且缺少标记的样本。按[设计](2026-12-26-npc-shop-legacy-design.md)在已有登录事件补权限，新增三项单元测试。无旧档写入。
2. 18:59:05–18:59:37 执行 `.\gradlew.bat build --offline --rerun-tasks --no-build-cache --console=plain`，退出 0。41 项测试通过，编译警告 0，保留弃用 API 提示。四条音效警告来自已有非法配置负例。新旧核心 JAR 只有 StoryTutorial 和 StoryTutorial$Active 的类文件不同，无网络、注册表或版本变化。
3. 19:01 部署至正式整合包。原件保存在本机 `build/shop-compat-20261226/`，清理构建目录时会移除。独立服未部署，发布到独立服需同时更新以下两个文件并重启。仅更新客户端无法修复旧服务器上的权限。

| 正式文件 | SHA-256 |
|---|---|
| `mods/beloong-1.1.8.jar` | `12828A365CECFCD89241564146CDC4BFE7156D90E5CBD2CD896B81C4DB56383C` |
| `ldlib2/assets/viscript_shop/shop/beloong.shop` | `6EBB49CAE9A3081455C6E65AFD16250F3337761CA0E55702380D1A521FFC3469` |

4. 旧基线 eba87224 早于忘忧露等调整，无法逐项匹配本次商店。改用本次热修复前的版本运行 `python -B -X utf8 src/test/python/check_shop.py --instance D:\BeLoong\.minecraft\versions\BeLoong --baseline 68b88c17`。8 分类、521 条目，仅两件商品的权限开关、条件组和提示改变。内存还原这三项后解压 NBT 逐字节相同。商店检查、正式 JAR 的 check_prologue.py 及 check_scenes.py 均退出 0。

## rev 22 · 2026-12-26 19:30 追加商品权限

以整合包 `f6b21d35` 为基线，正式实例的 `ldlib2/assets/viscript_shop/shop/beloong.shop` 已更新，现行 SHA-256 为 `C844EAC125B04F22E2ED0898E12073C37B270C95A354A26D6E8361236CAC4CA9`。本次无需更换 rev 21 的核心。独立服未修改。

执行 `python -B -X utf8 src/test/python/check_shop.py --instance D:\BeLoong\.minecraft\versions\BeLoong --baseline f6b21d35`，退出 0。对比全部 521 条商品，仅龙宫收购 30 件、兑换 8 件的权限开关、条件组和锁定提示变化。其余数据还原对照后逐字节一致。

## 修订 rev 23 · 2026-12-26 · 提前交易

作者裁定用提前成交记录替代临时权限。核心基线 `06ed9e5`，商店基线 `1a69eeaf`。20:01:24 至 20:02:02 执行 `.\gradlew.bat build --offline --rerun-tasks --no-build-cache --console=plain`，退出 0，45 项通过，编译警告 0，有既有弃用 API 提示。测试日志中四条音效警告来自无效音效负例。新旧 JAR 文件清单相同，仅 ShopScreenGuide、StoryProgress、StoryTutorial 及其 Active 和两份语言文件变化。

20:02:55 正式整合包已替换并核对 SHA-256。原件存于核心本机 `build/early-trades/`，清理构建目录会移除。独立服未修改，上线需同服同时替换两个文件并重启。

| 文件 | SHA-256 |
|---|---|
| `mods/beloong-1.1.8.jar` | `65A1708B154587029844C0142DC592EDE201E01D549591FD5C418B46838855C8` |
| `ldlib2/assets/viscript_shop/shop/beloong.shop` | `01834CC6962EAA51A154FC5EA6A011E7E5A019C6370A052B7AC353B041DB5102` |

正式实例运行 `check_shop.py --instance <实例> --baseline 1a69eeaf`，还原盾牌的条件组与锁定提示后 521 条商品解压数据逐字节一致。prologue、scenes、arena、rest_scene、flight 及双语检查均退出 0。

## 实机验收 · 2026-12-26

作者确认 rev 23 序章商店热修复实机验收通过。验收后复核正式整合包的核心 JAR 与商店文件，SHA-256 均与上表一致。新旧客户端与服务器交叉联机尚无实测结论。

## 回归测试用例

1. 在旧档副本分别用正常完成、跳过且缺少商店权限的角色登录。确认龙宫商店、收购和兑换的普通商品均可交易，木板、铁锭及盾牌带锁。重新登录无重复奖励。
2. 新角色在采购教学前买 4 块木板，重登后教学只补 2 块与 1 铁锭。另测提前全部买齐、超量购买、失败交易与原顺序交易。
3. 采购时切收购页卖盾，或排斥后先卖再找末。已成交玩家到白龙区域不再要求重卖。排斥前卖掉唯一盾牌时须补做或另取一面，实际持盾后再与末交谈。分别完成或跳过，重开店核对三件带锁、74 件普通商品开放。
4. 两名进度不同的玩家互不影响。新旧客户端与服务器交叉连接应能登录，商店行为由服务器所用核心与商店定义决定。
