"""Offline Dark Doppelganger upgrade check. Requires Python 3.10+ and a JDK 21 javap on PATH."""
import argparse
from collections import Counter
import difflib
import json
from pathlib import Path
import re
import subprocess
import sys
import zipfile

ROOT = Path(__file__).resolve().parents[1]
BASELINE = Path(__file__).with_name("darkdoppelganger-sites.json")
JAVA = ROOT / "src/main/java/com/zonlong/beloong/compat/darkdoppelganger/DoppelgangerTranslations.java"
PREFIX = "beloong.darkdoppelganger."
BOSS = "entity.DarkDoppelgangerEntity"
BAR = "client.gui.DarkDoppelBossBar"
PACKAGE = "net.bandit.darkdoppelganger."
LITERAL = "net/minecraft/network/chat/Component.literal:(Ljava/lang/String;)Lnet/minecraft/network/chat/MutableComponent;"


def disassemble(jar):
    # Only disassemble, never execute upstream code. Ignore the mod's test fixtures.
    with zipfile.ZipFile(jar) as z:
        classes = [name[:-6].replace("/", ".") for name in z.namelist()
                   if name.endswith(".class") and name.startswith(PACKAGE.replace(".", "/"))
                   and "/gametest/" not in name and
                   (b"literal" in z.read(name) or name.endswith(("DarkDoppelgangerEntity.class", "DarkDoppelBossBar.class")))]
    if not classes:
        raise ValueError("未找到黑暗二重身类，请检查 JAR 或上游包名")
    cmd = ["javap", "-J-Duser.language=en", "-J-Dstdout.encoding=UTF-8", "-J-Dfile.encoding=UTF-8",
           "-v", "-p", "-classpath", str(jar)]
    for i in range(0, len(classes), 32):
        result = subprocess.run(cmd + classes[i:i + 32], check=True, capture_output=True)
        for block in result.stdout.decode("utf-8").split("Classfile ")[1:]:
            owner = block.splitlines()[0].split("!/")[-1][:-6].replace("/", ".").removeprefix(PACKAGE)
            # Resolve invokedynamic recipes, including the names in command and minion messages.
            recipes = dict(re.findall(r"(?m)^  (\d+): .*StringConcatFactory\.makeConcatWithConstants:.*\n"
                                      r"    Method arguments:\n      #\d+ (.*)$", block.replace("\r", "")))
            method = None
            for line in block.splitlines():
                decl = re.match(r"^  (\S.*?[\w$<>]+)\(.*\).*;$", line)
                if line == "  static {};":
                    method = "<clinit>"
                elif decl:
                    method = decl[1].split()[-1]
                    if method == PACKAGE + owner:
                        method = "<init>"
                    continue
                if line.startswith("    descriptor: (") and method:
                    method_id = f"{owner}#{method}{line.split()[-1]}"
                    ops = []
                    yield method_id, ops
                elif method and re.match(r"^\s+\d+:\s+\w+", line):
                    op = line.partition("// ")[2]
                    if op.startswith("InvokeDynamic"):
                        recipe = recipes.get(op.split("#")[1].split(":")[0])
                        if recipe:
                            op = "Concat " + recipe
                    ops.append(op)


def inspect(jar):
    methods = dict(disassemble(jar))
    sites = {}
    for name, ops in sorted(methods.items()):
        count = sum(op.endswith(LITERAL) for op in ops)
        if count or name.startswith((BOSS + "#describeDamage(", BAR + "#renderBossBar(")):
            # Exclude unrelated NBT keys, but keep one-word labels passed directly to literal().
            texts = []
            for i, op in enumerate(ops):
                if op.startswith("Concat ") and (" " in op[7:] or
                        (i + 1 < len(ops) and ops[i + 1].endswith(LITERAL))):
                    texts.append(op)
                elif op.startswith("String ") and (" " in op[7:] or "#describeDamage(" in name
                        or (i + 1 < len(ops) and ops[i + 1].endswith(LITERAL))):
                    texts.append(op)
            sites[name] = [count] + texts
    return methods, sites


def verify_hooks(methods, errors):
    def body(owner, signature):
        key = owner + "#" + signature
        if key not in methods:
            errors.append("缺少目标方法 " + key)
        return methods.get(key, [])

    def ordered(ops, targets, name):
        it = iter(ops)
        for target in targets:
            if not any(target in op for op in it):
                errors.append(name + " 调用顺序或签名变化 " + target)
                break

    bar = body(BAR, "renderBossBar(Lnet/neoforged/neoforge/client/event/CustomizeGuiOverlayEvent$BossEventProgress;)V")
    getter = "net/minecraft/world/BossEvent.getName:()Lnet/minecraft/network/chat/Component;"
    cancel = "CustomizeGuiOverlayEvent$BossEventProgress.setCanceled:(Z)V"
    ordered(bar, [getter, "String Dark Doppelganger", "String.startsWith:", cancel,
                  getter, "Font.width:", "GuiGraphics.drawString:"], "血条")
    if sum(getter in op for op in bar) != 2:
        errors.append("血条名称读取次数变化")
    hurt = body(BOSS, "hurt(Lnet/minecraft/world/damagesource/DamageSource;F)Z")
    for phase, expected in (("Second", 1), ("Third", 2), ("Final", 1)):
        signature = "set" + phase + "PhaseGoals"
        body(BOSS, signature + "()V")
        count = hurt.count("Method " + signature + ":()V")
        if count != expected:
            errors.append(f"崩溃修复 {signature} 调用次数 {count}，预期 {expected}")
    ordered(body(BOSS, "tick()V"), [".tick:()V"], "崩溃修复")
    ordered(body(BOSS, "die(Lnet/minecraft/world/damagesource/DamageSource;)V"),
            ["PlayerList.broadcastSystemMessage:(Lnet/minecraft/network/chat/Component;Z)V"], "击杀消息")
    if not any("Method setCustomName:(Lnet/minecraft/network/chat/Component;)V" in ops
               for key, ops in methods.items() if key.startswith(BOSS + "#<init>")):
        errors.append("默认实体命名调用变化")


def unique(pairs):
    result = {}
    for key, value in pairs:
        if key in result:
            raise ValueError("重复翻译键 " + key)
        result[key] = value
    return result


def verify_languages(pack, sites, errors):
    lines = dict(re.findall(r'new Line\("([^"]+)", "([^"]+)"\)', JAVA.read_text(encoding="utf8")))
    if not lines:
        raise ValueError("未找到核心翻译映射")
    strings = {s[7:] for entry in sites.values() for s in entry[1:] if s.startswith("String ")}
    for key, value in lines.items():
        if "%s" not in value and value not in strings and not any(s[2:] == value and s.startswith("§") for s in strings):
            errors.append("可能失效的映射 " + key + " " + value)
    expected = {PREFIX + k: v for k, v in lines.items()}
    for locale in ["zh_cn", "en_us", "vi_vn"]:
        file = pack / "kubejs/assets/darkdoppelganger/lang" / (locale + ".json")
        lang = json.loads(file.read_text(encoding="utf-8-sig"), object_pairs_hook=unique)
        for key in sorted({k for k in lang if k.startswith(PREFIX)} - expected.keys()):
            errors.append(locale + " 多余翻译 " + key)
        for key, fallback in expected.items():
            value = lang.get(key)
            if not isinstance(value, str) or not value.strip():
                errors.append(locale + " 缺少翻译 " + key)
            elif locale == "en_us" and value != fallback:
                errors.append("英文与回退文本不一致 " + key)
            elif Counter(re.findall(r"%(?:\d+\$)?[a-zA-Z]", value)) != Counter(re.findall(r"%s", fallback)):
                errors.append(locale + " 占位符不一致 " + key)
    print(f"检查 {len(lines)} 组兼容翻译及三种语言")


def main():
    cli = argparse.ArgumentParser(description=__doc__)
    cli.add_argument("pack", type=Path, help="整合包实例根目录")
    cli.add_argument("--jar", type=Path, help="指定待检查版本，默认从实例 mods 中查找")
    cli.add_argument("--snapshot", action="store_true", help="只向标准输出写候选基线，需人工审查")
    args = cli.parse_args()
    jars = [args.jar] if args.jar else list((args.pack / "mods").glob("*darkdoppelganger-*.jar"))
    if len(jars) != 1:
        cli.error("请用 --jar 指定唯一的目标模组")
    methods, sites = inspect(jars[0].resolve())
    if args.snapshot:
        print(json.dumps(sites, ensure_ascii=False, indent=2))
        return 0
    errors = []
    expected = json.loads(BASELINE.read_text(encoding="utf8"))
    if sites != expected:
        def rows(data):
            return [key + " " + json.dumps(val, ensure_ascii=False) for key, val in sorted(data.items())]
        print("\n".join(difflib.unified_diff(rows(expected), rows(sites), "已审核", jars[0].name, n=0, lineterm="")))
        errors.append("文本调用、签名或常量变化，请复核差异（含动态拼接和非展示常量）")
    verify_hooks(methods, errors)
    verify_languages(args.pack, sites, errors)
    for issue in errors:
        print("[!] " + issue)
    if not errors:
        print(f"[OK] {jars[0].name} | {len(sites)} 个方法 | 血条、文本、阶段修复静态检查通过")
    return int(bool(errors))


if __name__ == "__main__":
    try:
        sys.exit(main())
    except (OSError, ValueError, zipfile.BadZipFile, subprocess.CalledProcessError) as exc:
        print(str(exc), file=sys.stderr)
        sys.exit(2)
