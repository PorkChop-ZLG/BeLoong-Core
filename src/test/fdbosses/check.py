"""Check the paired 3.2 server probe logs. Run from the repository root."""
import json
import re
from pathlib import Path

LAB = Path("build/fd-lab")


def samples(tag):
    result = {}
    for line in (LAB / tag / "out.log").read_text(encoding="utf8", errors="replace").splitlines():
        if "FDBTEST " not in line:
            continue
        msg = line.split("FDBTEST ", 1)[1].split(" ", 1)[1]
        if msg.startswith("start "):
            scene = msg.split()[1]
            result[scene] = []
        else:
            result[scene].append(msg)
    return {k: "\n".join(v) for k, v in result.items()}


def expect(log, *patterns):
    for pattern in patterns:
        if not re.search(pattern, log):
            raise AssertionError(f"Missing {pattern!r} in {log}")


def verify(tag):
    scenes = samples(tag)
    normal = scenes["test"]
    for name in ("test", "control"):
        expect(scenes[name], r"jump v=0\.96.*,1\.64.* sins=0,1 cd=40",
               r"heights=5\.48.*,12\.91.* clock=120")
    expect(scenes["control"], "DS flying=true x2=40", "sins=1,2 knight=false coward=.*Duration: 60",
           "hp=1930.0->1293.1 particles=[1-9]", "punch=true targets=.*JumpOne")
    expect(scenes["limit"], "seventh hp=0.0 dead=true")
    expect(scenes["forced"], "ground crush speed=1.5", "punch=true targets=.*JumpOne")
    expect(scenes["return"], r"second jump speed=0\.5", r"double height=7\.11", "return ground=true,true")
    expect(normal, r"crush move=\(0.0, 1.5, 0.0\) packets=1 punch=true mixed=.*JumpOne",
           "distance=8.52.*->2.35", r"ejected=true move=\(.*-1.0, .*\) packets=[12] blind=true cd=150")
    if tag == "A":
        expect(scenes["return"], "targets=.*JumpOne", "knight=false coward=true")
        expect(scenes["forced"], "hp=1929.0->1292.4299 particles=4")
        expect(normal, "sins=1,2 knight=false coward=.*Duration: 60", "hp=1930.0->1293.1 particles=4",
               "punch=true targets=.*JumpOne.*JumpTwo", "chains=2 riding=true,true", "punch hp=1292.1->954.6")
    else:
        expect(scenes["return"], r"targets=\[\]", "knight=true coward=false")
        expect(scenes["forced"], "hp=1929.0->1929.0 particles=0", "sins=0,1 knight=true coward=null")
        expect(normal, "sins=0,1 knight=true coward=null", "hp=1930.0->1930.0 particles=0",
               r"punch=false targets=\[\]", "chains=1 riding=true,false", "punch hp=1929.0->1591.5")
    print(tag, "PASS")


if __name__ == "__main__":
    a, b = [json.loads((LAB / t / "manifest.json").read_text(encoding="utf8")) for t in "AB"]
    if {k for k in a.keys() | b.keys() if a.get(k) != b.get(k)} != {"core.jar"}:
        raise AssertionError("Unexpected mod differences")
    for version in "AB":
        verify(version)
