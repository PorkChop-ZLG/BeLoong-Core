"""Run in a disposable copy of the release server. See the dragon-soul-server-sync plan for inputs."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import shutil
import subprocess
import time
from zipfile import ZipFile

ROOT = Path(__file__).resolve().parents[3]
SRC = ROOT / "src/test/dragon_soul"
LAB = ROOT / "build/dragon-soul-sync"
SERVER = ROOT.parent / "BeLoong-Server"
SOUL = LAB / "soul.nbt"
JAVA = Path(os.environ["JAVA_HOME"]) / "bin"
CORE = "beloong-1.1.9.jar"
COUNT_CASES = {
    "control", "P0", "P1", "P2", "P3", "P4", "P4-alone", "P5", "P6", "P7",
    "P8-swap", "P8-shift", "P8-reload", "P9-1", "P9-2", "P9-4", "P10-full", "P10-empty", "P10-legacy",
    "C1-skin", "C1-skill", "C1-scale", "C1-name", "C1-model", "C1-extra", "C1-remove", "C1-empty",
    "C1-other", "C1-count", "C2-id", "C2-skill", "C3", "C4", "C5", "N1", "N1-blank",
} | {f"N{i}-{part}-{state}" for i in (2, 3) for part in ("skin", "skill") for state in ("shared", "distinct")}


def sha(path):
    with path.open("rb") as stream:
        return hashlib.file_digest(stream, "sha256").hexdigest()


def build():
    subprocess.run([ROOT / "gradlew.bat", "-I", SRC / "probe.gradle", "compileSoulProbe",
                    "--rerun-tasks", "--no-build-cache", "--offline"], check=True, cwd=ROOT)
    for stem in ("Hook", "Agent"):
        dest = LAB / stem
        dest.mkdir(exist_ok=True)
        subprocess.run([JAVA / "javac", "--add-exports", "java.base/jdk.internal.org.objectweb.asm=ALL-UNNAMED",
                        "-encoding", "UTF-8", "-d", dest, SRC / (stem + ".java")], check=True)
        with ZipFile(LAB / (stem.lower() + ".jar"), "w") as jar:
            if stem == "Agent":
                jar.writestr("META-INF/MANIFEST.MF", "Manifest-Version: 1.0\nPremain-Class: Agent\n\n")
            for file in dest.rglob("*.class"):
                jar.write(file, file.relative_to(dest).as_posix())


def prepare(group, mode):
    base = LAB / group
    job = base / (mode + "-" + time.strftime("%Y%m%d-%H%M%S"))
    job.mkdir(parents=True)
    game = job / "server"
    for name in ("mods", "libraries", "kubejs", "ldlib2", "template", "config"):
        shutil.copytree(SERVER / name, game / name)
    for name in ("agent.jar", "hook.jar", "soul.nbt"):
        shutil.copy2(LAB / name, job)
    shutil.copytree(LAB / "probe", job / "probe")
    shutil.copy2(base / "core.jar", game / "mods" / CORE)
    if (LAB / "world").is_dir():
        shutil.copytree(LAB / "world", game / "world")
    shutil.copy2(SERVER / "eula.txt", game)
    props = (SERVER / "server.properties").read_bytes().decode("latin1").splitlines()
    updates = {"server-ip": "127.0.0.1", "server-port": 0, "level-name": "world", "level-seed": 1412712,
               "enable-query": "false", "enable-rcon": "false", "max-tick-time": 180000}
    props = [line for line in props if line.partition("=")[0] not in updates]
    props.extend(f"{k}={v}" for k, v in updates.items())
    (game / "server.properties").write_bytes(("\n".join(props) + "\n").encode("latin1"))
    manifest = {str(p.relative_to(game)): sha(p) for p in sorted((game / "mods").glob("*.jar"))}
    manifest["soul.nbt"] = sha(SOUL)
    (job / "manifest.json").write_text(json.dumps(manifest, ensure_ascii=False, indent=2), encoding="utf8")
    return job


def run(job, group, args):
    log = job / "console.log"
    command = [JAVA / "java", "-Xms1G", "-Xmx5G", "-XX:ActiveProcessorCount=6", "-XX:+UseG1GC",
               "-Xlog:gc:file=../gc.log", "--add-exports", "java.base/jdk.internal.org.objectweb.asm=ALL-UNNAMED",
               "-javaagent:../agent.jar=" + args.mode, "@libraries/net/neoforged/neoforge/21.1.268/win_args.txt", "nogui"]
    print(job, flush=True)
    with log.open("wb") as out:
        p = subprocess.Popen(command, cwd=job / "server", stdout=out, stderr=subprocess.STDOUT, stdin=subprocess.PIPE)

        def wait(marker, limit=240):
            end = time.monotonic() + limit
            while p.poll() is None and time.monotonic() < end:
                text = log.read_bytes()
                if b"SOUL_FAIL" in text:
                    break
                if marker.encode() in text:
                    return
                time.sleep(.4)
            raise RuntimeError(f"Failed waiting for {marker}, see {log}")

        def send(cmd):
            p.stdin.write((cmd + "\n").encode())
            p.stdin.flush()

        try:
            wait("Done (")
            for index in range(args.rounds):
                request = f"{args.mode} {group} {index} {args.ticks}"
                tmp = job / "next"
                tmp.write_text(request, encoding="ascii")
                tmp.replace(job / "trigger")
                wait("SOUL_DONE " + request)
                if args.mode == "profile":
                    time.sleep(6)
                    send("spark profiler start --interval 2 --force-java-sampler --save-to-file")
                    time.sleep(25)
                    send("spark profiler stop --save-to-file")
                    time.sleep(5)
                    send("spark tps")
                    time.sleep(2)
        finally:
            if p.poll() is None:
                send("stop")
                p.wait(timeout=90)
        if p.returncode:
            raise RuntimeError(f"Exit {p.returncode}, see {log}")
    output = log.read_bytes()
    if b"SOUL_FAIL" in output:
        raise AssertionError(f"Failed probe in {log}")
    if args.mode == "count" and group == "B" and b"SOUL_NO_SERVER_PASS" not in output:
        raise AssertionError(f"Missing null-server check in {log}")
    rows = [json.loads(line.split(b"SOUL_JSON ", 1)[1]) for line in output.splitlines() if b"SOUL_JSON " in line]
    (job / "results.jsonl").write_text("".join(json.dumps(r) + "\n" for r in rows), encoding="utf8")
    if args.mode == "profile" and len(list((job / "server/config/spark").glob("*.sparkprofile"))) < args.rounds:
        raise AssertionError(f"Missing local spark profiles in {job}")
    for index in range(args.rounds):
        cases = [r["case"] for r in rows if r["round"] == index]
        required = {"count": COUNT_CASES,
                    "bench": {"shared", "remote", "both-4", "first", "dynamic", "full"},
                    "profile": {"world-ticks"}}[args.mode]
        if len(set(cases)) != len(cases) or not (required | {"complete"}).issubset(cases):
            raise AssertionError(f"Incomplete round {index} {cases}")
    print(group, len(rows), "records", flush=True)
    return rows


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--groups", nargs="+", choices=["R", "A", "B"], required=True)
    parser.add_argument("--rounds", type=int, default=2)
    parser.add_argument("--ticks", type=int, default=300)
    parser.add_argument("--mode", choices=["count", "bench", "profile"], default="count")
    args = parser.parse_args()
    if args.rounds < 1 or args.ticks < 1 or not SOUL.is_file():
        parser.error("Need positive rounds and ticks and a full statue in build/dragon-soul-sync/soul.nbt")
    build()
    reference = None
    manifest = None
    for group in args.groups:
        job = prepare(group, args.mode)
        current = json.loads((job / "manifest.json").read_text(encoding="utf8"))
        del current[str(Path("mods") / CORE)]
        if manifest is not None and current != manifest:
            raise AssertionError(f"Different mod list or sample in {group}")
        manifest = current
        rows = run(job, group, args)
        if args.mode == "count":
            traces = {(r["round"], r["case"]): r["trace"] for r in rows if "trace" in r}
            if not traces or reference is not None and traces != reference:
                raise AssertionError(f"Event/packet mismatch in {group}")
            reference = traces


if __name__ == "__main__":
    main()
