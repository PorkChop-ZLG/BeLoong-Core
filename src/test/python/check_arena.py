"""Verify the N14–17 data contract against the actual pack and LockDown template."""
import argparse
from pathlib import Path
from math import floor
from check_flight import Palace, load


def verify(instance):
    root = instance / "kubejs/data/beloong"
    data = root / "beloong"
    story = load(data / "npc_script/prologue.json")["stories"]["beloong:prologue"]
    stages = story["stages"][:46]
    assert [s["id"] for s in stages[29:]] == (
        "arena_hold breath_cast breath_scene walk_ring pig_drill sword_intro sword_slot iron_magic "
        "creeper_drill dusk walk_bed bed_talk bed_rest sleep_cg wake breakfast morning_hold"
    ).split()
    assert not any(s.get("hold") for s in stages)
    schedule = [(2,18000),(3,20000),(2,21000),(1,23000),(2,23900),
                (1,500),(3,1500),(1,2000),(3,3000),(1,4000),(1,6000),
                (2,7000),(2,8000),(3,9000),(1,9500),(1,10500),(2,11700),
                (3,12300),(3,12800),(2,13500),(3,15000),(1,None),(2,1500),(1,2500)]
    actual = [s.get("environment", {}).get("time", {}).get("value") for s in stages]
    assert actual == [value for length, value in schedule for _ in range(length)]
    assert all(s["environment"]["time"]["rate"] == 4 for s in stages if s["id"] != "sleep_cg")
    assert not any("mirror" in s or "history" in s for s in stages[29:])
    source = next((Path(__file__).resolve().parents[3] / "docs/plans").glob("*arena-design.md"))
    lines = [line.split("|") for line in source.read_text(encoding="utf-8-sig").splitlines()
             if line.startswith("| ") and line[2:5].isdigit() and line[5:8] == " | "]
    assert len(lines) == 65
    for locale in ("zh_cn", "en_us"):
        text = load(instance / f"kubejs/assets/beloong/lang/{locale}.json")
        counts = {}
        for _, number, scene, speaker, content, face, _ in lines:
            chapter = 14 + sum(int(number) >= start for start in (324,368,400))
            counts[chapter] = counts.get(chapter, 0) + 1
            key = f"beloong.prologue.n{chapter}.line{counts[chapter]:02d}"
            assert text[key].startswith("§e") == speaker.strip().startswith("玩家"), key
            if locale == "zh_cn":
                assert text[key].removeprefix("§e") == content.strip(), key
    nodes = load(data / "npc_script/mo.json")["roles"][0]["nodes"]
    for name in ("arena_hold", "bed_talk"):
        assert sum(c.get("direct") and c.get("stage") == name or False for c in nodes["start"]["choices"]) == 1
    assert nodes["bed_end"]["choices"][0]["automatic"]
    assert nodes["bed_end"]["choices"][0]["result"] == "goodnight"
    goal = {s["id"]: load(data / "tutorial" / (s["tutorial"].split(":")[1]+".json"))["goal"]
            for s in stages[29:] if "tutorial" in s}
    assert goal["breath_cast"]["fallback_slot"] == 0
    assert goal["sword_slot"]["slot"] == 1
    for name, skill, advancement, grace in (("pig", "wind_breath", "wind_breath", 0),
                                              ("creeper", "iss_jade3", "wind_sword", 40)):
        g = goal[name+"_drill"]
        assert g["entity"] == "minecraft:"+name
        assert g["spawn"] == [.5, 65, 203.5]
        assert g["grace_ticks"] == grace and g["nonlethal_explosion"] == bool(grace)
        assert g["ability"] == goal["sword_slot" if grace else "breath_cast"]["ability"] == "dragonsurvival:"+skill
        assert g["advancement"] == "beloong:beloong/"+advancement
        assert (root / f"advancement/beloong/{advancement}.json").exists()
        assert g["retry_scene"] == "beloong:prologue/"+name+"_retry"
    palace = Palace(instance)
    assert palace.block(0, 65, 203) == "minecraft:air"
    for y in (55, 64):
        assert palace.block(0, y, 203) == "minecraft:beacon"
    for y in (61, 62):
        assert palace.block(0, y, 203) == "minecraft:stone"
    for n in (7, 8):
        route = load(data / f"npc_route/mo_route_{n}.json")
        assert route.get("movement", "ground") == "ground"
        for x, y, z in route["waypoints"]:
            for h in (y, y+1):
                assert palace.block(floor(x), h, floor(z)) == "minecraft:air", (x, h, z)
        if n == 7:
            assert route["waypoints"][-1] == [-10,65,191]
    for z in (233, 235):
        assert palace.block(31,65,z).endswith(":copper_dragon_treasure")
    assert goal["bed_rest"]["type"] == "treasure_rest" and goal["wake"]["type"] == "treasure_wake"
    print("ARENA_PASS stages, clocks, outcomes, native advancements, R7/R8, spawn, treasure")


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--instance", type=Path, required=True)
    verify(parser.parse_args().instance)
