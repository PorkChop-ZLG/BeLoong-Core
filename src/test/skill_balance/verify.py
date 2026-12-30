"""Replay the assertions on saved lab evidence. No game installation needed."""
import hashlib
import json
import re
import sys
from pathlib import Path
from zipfile import ZipFile

lab = Path(sys.argv[1]) if len(sys.argv) > 1 else Path("build/skill-lab")
checks = []


def check(ok, name):
    if not ok:
        raise AssertionError(name)
    checks.append(name)


def log(tag):
    path = lab / tag / ("client-26844.log" if "client" in tag else "out.log")
    return "\n".join(line.split("SKILL ", 1)[1] for line in
                     path.read_text(encoding="utf8", errors="replace").splitlines() if "SKILL " in line)


def session(tag, command):
    # Keep preliminary attempts in the raw log. Verify the last run of each protocol.
    matches = re.split(r"(?m)^\d+ request " + re.escape(command) + r"$", log(tag))
    check(len(matches) > 1, f"{tag} invoked {command}")
    return re.split(r"(?m)^\d+ request ", matches[-1])[0]


def sha(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


for env in ("42", "44", "client"):
    a, b = [json.loads((lab / (v + env) / "manifest.json").read_text(encoding="utf8")) for v in "AB"]
    check([key for key in a | b if a.get(key) != b.get(key)] == ["core.jar"], env + " matched mod sets")
    for version, manifest in zip("AB", [a, b]):
        check(manifest["core.jar"] == sha(lab / (version + ".jar")), version + env + " artifact")
    if env == "client":
        continue
    for version in "AB":
        tag = version + env
        run = session(tag, "libra 351")
        check("post player final=1.0 hp=350.0" in run and "result " in run, tag + " initial hit")
        if version == "A":
            check(run.count("post ") == 2 and "post beloong.execute final=999999.0 hp=0.0" in run
                  and re.search(r"result \d+ hp=185\.0 .*execCD=0 remaining=80 cow=0\.0/", run),
                  tag + " old automatic kill")
        else:
            check("post beloong.execute" not in run and
                  re.search(r"result 221 hp=185\.0 .*remaining=0 cow=185\.0/1000\.0 .*mark=null", run),
                  tag + " safe until expiry")
            extra = session(tag, "libra 351 extra")
            check(extra.count("post beloong.execute") == 1 and
                  re.search(r"cow=185\.0/1000\.0 .*mark=effect.*\n\d+ post generic final=1\.0 hp=184\.0\n"
                            r"\d+ post beloong.execute final=999999\.0 hp=0\.0", extra)
                  and "remaining=1200 cow=0.0" in extra, tag + " follow-up kill")

for tag in ["B42", "B44", "Minimal"]:
    for cmd in ["cases", "healing"] if tag == "B42" else ["cases", "guards"]:
        run = session(tag, cmd)
        check("FAIL" not in run and cmd + " complete" in run, tag + " " + cmd)
        if cmd == "cases":
            names = re.findall(r"(?m)^\d+ case (\w+)$", run)
            check(len(names) == len(set(names)) == 20 and all("PASS " + name + "\n" in run for name in names),
                  tag + " all cases")

old = session("A42", "heal 11 hit")
check("heal 1 hp=70.0 mana=60.0" in old and "cast=false t=0 healCD=20" in old, "old healing")
healing = session("B44", "healing")
check("FAIL" not in healing and "healing complete" in healing, "B44 channel suite")
for tick in (1, 50, 99, 100, 101, 110, 120):
    check(f"PASS interrupt {tick}\n" in healing and f"PASS ready {tick}\n" in healing, f"interrupt {tick}")

live = log("B44")
check("FAIL" not in live, "no failed server assertions B44")
check("PASS boss refused" in live, "real boss refusal")
check("cow=185.0/1000.0" in session("B44", "livelibra 351")
      and "result 221 hp=185.0" in session("B44", "livelibra 351"), "connected Libra no extra hit")
check("execCD=1200 remaining=1200 cow=0.0" in session("B44", "livelibra 351 extra"), "connected Libra extra hit")
strikes = re.findall(r"incoming .*?cast=true t=(\d+).*?\n(?:.*?\n)*?\d+ strike .*?cast=false t=0 healCD=1200 ", live)
check(any(0 < int(t) < 100 for t in strikes) and any(int(t) >= 100 for t in strikes), "client started both phases")
deadlines = [int(tick) + int(cd) for tick, cd, left in re.findall(
    r"(\d+) inspect .*?execCD=(\d+) remaining=(\d+)", live.split(" request livelow ")[1].split(" request liveboss")[0])
    if cd == left and int(cd)]
check(len(deadlines) >= 6 and len(set(deadlines)) == 1, "one deadline across transitions")
client = log("Bclient")
check("mark=39" in client and "mark=-1" in client, "mark cache applied and cleared")
for name, positive in {"openBoth":(True,True), "openMiddle":(True,True), "openLast":(False,False),
                       "openUpgrade":(True,False), "openRejoin":(True,False), "openRespawn":(True,False),
                       "openAfter":(False,False), "openRefused":(True,False), "openBossEnd":(False,False),
                       "openEarly":(False,True), "openLate":(False,True), "openReleased":(False,True),
                       "openReleaseEnd":(False,False)}.items():
    before, found, _ = (client + "\n").rpartition("captured " + name + "\n")
    check(found, name + " recorded")
    segment = before.rsplit("captured ", 1)[-1]
    values = {k:int(v) for k,v in re.findall(r"panel beloong:(\w+) level=\d+ cd=(\d+)", segment)}
    check(tuple(values[k] > 0 for k in ("execute","life_heal")) == positive and
          (lab / "Bclient/game/screenshots" / (name + ".png")).is_file(), name)
    if name == "openUpgrade":
        check(values["execute"] > 1200, "level change did not truncate timer")

for tag, baseline in [("Bpair", "B44"), ("Bmainclient", "Bclient"), ("Bobsclient", "Bclient")]:
    check(json.loads((lab/tag/"manifest.json").read_bytes()) ==
          json.loads((lab/baseline/"manifest.json").read_bytes()), tag + " matched mod set")
    if tag == "Bpair":
        continue
    seen = log(tag)
    active = "watch TryCaster dragon=true animation=true sounds=[beloong:life_heal"
    ended = "watch TryCaster dragon=true animation=false sounds=[] casting=false"
    check(active in seen and ended in seen.split(active, 1)[1], tag + " casting effects stopped")
    check("observed id=21 mark=39" in seen, tag + " same target threshold")
check("observed id=37 mark=39" in log("Bobsclient"), "late tracking")
duo = session("Bpair", "livelibra 351 peer")
check("post player final=1.0 hp=184.0" in duo and "peer hit cooldown=0" in duo and
      duo.count("post beloong.execute final=999999.0 hp=0.0") == 1 and
      "execCD=1200 remaining=1200 cow=0.0" in duo, "peer finishing hit")
check(re.search(r"participants owner=[1-9]\d* peer=0", log("Bpair")), "owner cooldown only")
legacy = log("Bpair").split("legacy restored 80")[-1]
check("legacy restored 80" in log("Bpair") and "execCD=28 remaining=28" in legacy
      and "execCD=0 remaining=0" in legacy, "legacy deadline")
check(re.search(r"execute level=16 cd=47\ncaptured openLegacy\b.*execute level=16 cd=0\ncaptured openLegacyEnd",
                log("Bmainclient"), re.S), "legacy deadline UI")

extra = (lab / "B44/extra.log").read_text(encoding="utf8", errors="replace")
for command in ("levels", "edges", "duration"):
    body = extra.rsplit("request " + command + "\n", 1)[-1].split(" request ", 1)[0]
    check("request " + command + "\n" in extra and command + " complete" in body
          and " FAIL" not in body, command + " suite")
    if command == "levels":
        for level in range(1, 7):
            check(f"PASS pulses level {level}" in body, f"120 ticks level {level}")
    if command == "edges":
        for case in ("immune marked", "capped survival", "dimension before settlement",
                     "removed owner", "already dead before settlement", "independent owners"):
            check("PASS " + case in body, case)
    if command == "duration":
        for age in (0, 1, 600, 1200, 1800, 2399, 2400):
            check(re.search(fr"age={age} packets=1 .*execCD={2400-age} remaining={2400-age} ", body),
                  f"level 1 timer at {age}")

with ZipFile(lab / "B.jar") as z:
    check(not any(name.startswith("lab/") or "SkillBalanceTest" in name for name in z.namelist()), "no test classes")
    check("star_dragon" not in z.read("beloong.mixins.json").decode(), "no star mixin")
    check(not any(b"beloong:execute" in z.read(f) for f in z.namelist()
                  if f.endswith("/damage_type/bypasses_invulnerability.json")), "no invulnerability bypass")
    for skill in ("execute","life_heal"):
        f = "data/beloong/dragonsurvival/dragon_ability/" + skill + ".json"
        check(json.loads(z.read(f)) == json.loads((Path("src/main/resources") / f).read_bytes()), skill + " packaged")

print(json.dumps(dict(checks=checks, passed=len(checks), candidate=sha(lab/"B.jar")), indent=2))
