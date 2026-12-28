"""Dedicated-server comparison. Stage core.jar per group under build/lm-equipment first."""
import argparse
import json
import shutil
import subprocess
import time
from pathlib import Path
import check_dragon_soul_sync as harness

LAB = harness.ROOT / "build/lm-equipment"
CASES = "G1 G2 G3 G4 G5 G6 G7 T1 T2 X".split()


def prepare(group, no_armor):
    server = harness.SERVER
    job = LAB / group / time.strftime("%Y%m%d-%H%M%S")
    job.mkdir(parents=True)
    game = job / "server"
    for name in ("mods", "libraries", "kubejs", "config", "template", "ldlib2"):
        shutil.copytree(server / name, game / name)
    for name in ("agent.jar", "hook.jar"):
        shutil.copy2(harness.LAB / name, job)
    shutil.copy2(server / "eula.txt", game)
    source = LAB / group / "core.jar"
    target = game / "mods" / harness.CORE
    assert target.is_file()
    shutil.copy2(source, target)
    assert harness.sha(source) == harness.sha(target)
    if group == "B":
        assert harness.sha(source) == harness.sha(harness.ROOT / "build/libs" / harness.CORE)
    if no_armor:
        (game / "kubejs/startup_scripts/armors.js").rename(job / "armors.js")
    props = (server / "server.properties").read_text("latin1").splitlines()
    updates = {"server-ip": "127.0.0.1", "server-port": 0, "level-name": "world",
               "level-type": "minecraft:flat", "difficulty": "hard", "level-seed": 45512,
               "enable-query": "false", "enable-rcon": "false", "max-tick-time": 240000}
    props = [s for s in props if s.partition("=")[0] not in updates]
    props.extend(f"{k}={v}" for k, v in updates.items())
    (game / "server.properties").write_text("\n".join(props) + "\n", "latin1")
    manifest = {p.relative_to(game).as_posix(): harness.sha(p)
                for root in ("mods", "config", "kubejs") for p in sorted((game/root).rglob("*")) if p.is_file()}
    (job / "manifest.json").write_text(json.dumps(manifest, ensure_ascii=False, indent=2), "utf8")
    return job


def run(job, cases, wait_for_probe):
    log = job / "console.log"
    print(job, flush=True)
    command = [harness.JAVA / "java", "-Xms1G", "-Xmx5G", "-XX:ActiveProcessorCount=6",
               "-Dmixin.debug.verbose=true", "-Dmixin.debug.export=true",
               "-Dmixin.debug.export.filter=net.miauczel.legendary_monsters.**", "-Dmixin.debug.export.decompile=false",
               "--add-exports", "java.base/jdk.internal.org.objectweb.asm=ALL-UNNAMED",
               "-javaagent:../agent.jar=profile", "@libraries/net/neoforged/neoforge/21.1.268/win_args.txt", "nogui"]
    with log.open("wb") as out:
        p = subprocess.Popen(command, cwd=job/"server", stdout=out, stderr=subprocess.STDOUT, stdin=subprocess.PIPE)
        def wait(marker, timeout=300):
            end = time.monotonic() + timeout
            while p.poll() is None and time.monotonic() < end:
                data = log.read_bytes()
                if b"SOUL_FAIL" in data:
                    break
                if marker in data:
                    return
                time.sleep(1)
            raise RuntimeError(f"Missing {marker} in {log}")

        try:
            wait(b"Done (")
            if wait_for_probe:
                deadline = time.monotonic() + 900
                while not (job/"ready").exists() and time.monotonic() < deadline and p.poll() is None:
                    time.sleep(1)
            shutil.copytree(LAB/"probe", job/"probe")
            request = " ".join([job.parent.name, *cases])
            tmp = job/"next"
            tmp.write_text(request, "ascii")
            tmp.replace(job/"trigger")
            wait(b"SOUL_DONE " + request.encode())
        finally:
            if p.poll() is None:
                p.communicate(b"stop\n", timeout=120)
    data = log.read_text("utf8", errors="replace")
    rows = [line.split("LM_TEST ", 1)[1] for line in data.splitlines() if "LM_TEST " in line]
    (job/"results.jsonl").write_text("".join(json.dumps({"result": row}) + "\n" for row in rows), "utf8")
    if p.returncode or not rows or rows[-1] != "DONE" or any("FAIL" in r for r in rows):
        raise AssertionError(log)
    print(f"Exit {p.returncode}, {len(rows)} records. Compare results.jsonl against plan.", flush=True)


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--groups", nargs="+", choices=list("RAB"), required=True)
    parser.add_argument("--cases", nargs="+", choices=CASES, default=CASES)
    parser.add_argument("--no-armor", action="store_true")
    parser.add_argument("--wait-for-probe", action="store_true")
    parser.add_argument("--reuse-agent", action="store_true")
    args = parser.parse_args()
    if not args.reuse_agent:
        harness.build()
    for group in args.groups:
        run(prepare(group, args.no_armor), args.cases, args.wait_for_probe)
