"""Check archived Dragon Soul probes and real loopback runs without modifying game data."""
import argparse
import hashlib
import io
import json
import re
import zipfile
import zlib
from pathlib import Path

import nbtlib

from check_dragon_soul_sync import COUNT_CASES

DEFAULT = Path("build/dragon-soul-dual-side/inputs.json")
LOGS = {g: "client-local.log" if "single" in g else "count.log"
        for g in ("Aserve", "Bserve", "Asingle", "Bsingle")}


def require(ok, message):
    if not ok:
        raise ValueError(message)


def read(file):
    return file.read_text(encoding="utf-8-sig", errors="replace")


def sha(file):
    return hashlib.sha256(file.read_bytes()).hexdigest().upper()


def records(log, label="SOUL_JSON"):
    return [json.loads(s.split(label+" ", 1)[1]) for s in log.splitlines() if label+" {" in s]


def identical(a, b):
    if type(a) is not type(b):
        return False
    if isinstance(a, dict):
        return a.keys() == b.keys() and all(identical(a[k], b[k]) for k in a)
    if isinstance(a, list):
        return len(a) == len(b) and all(identical(x, y) for x, y in zip(a, b))
    if hasattr(a, "tobytes"):
        return a.tobytes() == b.tobytes()
    return a == b


def verify_inputs(manifest):
    lab = manifest.parent
    hashes = json.loads(read(manifest))["sha256"]
    require({"soul.nbt", "A/core.jar", "B/core.jar"}.issubset(hashes), "incomplete manifest")
    for rel, expected in hashes.items():
        require((lab/rel).resolve().is_relative_to(lab.resolve()), rel)
        require(sha(lab/rel) == expected, rel)
    for kind in ("serve", "single"):
        a, b = [json.loads(read(lab/(g+kind)/"actual-mods.json")) for g in "AB"]
        require({k for k in a.keys() | b.keys() if a.get(k) != b.get(k)} == {"core.jar"}, kind)
    for group in (*LOGS, "Bclient", "Bclient2", "Bplay"):
        mods = lab/group/("server" if group.endswith(("serve", "play")) else "game")/"mods"
        mapping = json.loads(read(lab/group/"actual-mods.json"))
        require(mapping["core.jar"].upper() == hashes[group[0]+"/core.jar"], group+" manifest")
        if not mods.exists():
            # Compact evidence bundles omit third-party binaries. Only accept previously audited lists.
            require(group+"/actual-mods.json" in hashes and group+"/core-id.json" in hashes, group)
            require(json.loads(read(lab/group/"core-id.json")) == ["core.jar"], group+" archived IDs")
            continue
        matches = []
        for jar in mods.glob("*.jar"):
            with zipfile.ZipFile(jar) as z:
                try:
                    metadata = z.read("META-INF/neoforge.mods.toml").decode("utf-8-sig")
                except KeyError:
                    continue
                if re.search(r"""(?m)^\s*modId\s*=\s*["']beloong["']""", metadata):
                    matches.append(jar)
                    require(not any("/lab/" in p or p.startswith("lab/") for p in z.namelist()), "probe in jar")
                    require(any("DragonSoulSkinMixin.class" in p for p in z.namelist()) == group.startswith("B"), group)
        require(len(matches) == 1 and sha(matches[0]) == sha(lab/group[0]/"core.jar"), group+" core")
        require(sha(lab/group/"soul.nbt") == sha(lab/"soul.nbt"), group+" fixture")


def skins(stack):
    dragon = stack["components"]["dragonsurvival:dragon_soul"]["dragon_handler"]
    return dragon["dragon_species"], dragon.pop("skin_data")


def verify_statues(lab):
    # Both test statues occupy chunk (-7, 4) in r.-1.0.mca. Verify actual saved data.
    region = (lab/"placed.mca").read_bytes()
    row = 4 * ((-7 % 32) + 4 * 32)
    offset = int.from_bytes(region[row:row+3], "big") * 4096
    last = offset + 4 + int.from_bytes(region[offset:offset+4], "big")
    require(offset > 0 and region[offset+4] == 2, "invalid test chunk")
    chunk = nbtlib.File.parse(io.BytesIO(zlib.decompress(region[offset+5:last])))
    saved = {int(e["x"]): e for e in chunk["block_entities"] if e["id"] == "dragonsurvival:dragon_soul"}
    peer = nbtlib.load(next((lab/"first-playerdata").glob("55*.dat")))
    retrieved = nbtlib.load(lab/"picked-up.dat")
    for x, slot, locked, animation in ((-105, 0, True, "sleep"), (-109, 4, False, "idle")):
        block = saved[x]
        source = next(s for s in peer["Inventory"] if s["Slot"] == slot)
        require(identical(source["components"], block["components"]), f"placed item changed at {x}")
        require(identical(source, next(s for s in retrieved["Inventory"] if s["Slot"] == slot)), "pickup")
        require(block["locked"] == locked and block["animation"] == animation and
                identical(block["player_uuid"], peer["UUID"]), "statue metadata")
    after = nbtlib.load(lab/"after-death.dat")
    require(after["Health"] > 0, "not respawned")
    remaining = list(after["Inventory"])
    for before in retrieved["Inventory"]:
        before.pop("Slot")
        index = next((i for i, s in enumerate(remaining)
                      if identical(before, nbtlib.Compound({k: v for k, v in s.items() if k != "Slot"}))), None)
        require(index is not None, "lost drop")
        remaining.pop(index)
    require(not remaining, "extra drop")
    log = read(lab/"Bplay/restart.log")
    for token in ("SoulPeer joined the game", "SoulTrial joined the game", 'entity data: "done"',
                  "SoulPeer was killed", 'block data: "sleep"'):
        require(token in log, token)
    require(log.count("-105, 100, 70 has the following block data: 1b") >= 2, "lost lock")


def verify_contract(lab, logs, baseline):
    for g, log in logs.items():
        b = g.startswith("B")
        if baseline and b:
            continue
        data = records(log, "DUAL_CONTRACT")[0]
        require(data["initial"] == 18 and data["storedKeys"] == (1 if b else 18)
                and data["target"] and data["compact"] == b and data["preference"] != b
                and data["otherPreserved"] == b, g+" contract")
        require("SOUL_DONE contract " in log, g+" contract incomplete")
        if b:
            require("DUAL_SWAP_PASS 20" in log, g+" swap")
        if "serve" in g:
            side = "dual" if b else "dedicated"
            timing = read(lab/g/"bench.log")
            require(f"SOUL_DONE registry {side} 7 300" in timing and f"DUAL_REGISTRY_PASS {side} 17" in timing, g)
        if not b:
            continue
        for path in ("stored.nbt", "star.nbt") if "serve" in g else ("stored.nbt",):
            a, new = [nbtlib.load(lab/(v+g[1:])/path) for v in "AB"]
            ident, full = skins(a)
            other, slim = skins(new)
            require(other == ident and set(slim) == {ident} and identical(full[ident], slim[ident]), g+" "+path)
            require(identical(a, new), g+" changed non-skin data "+path)


def verify_menu(logs):
    controls = {}
    for g, log in logs.items():
        for i in range({"Bsingle": 3, "Bserve": 4}.get(g, 2)):
            slim = i >= 2
            rows = {r["case"]: r for r in records(log) if r["round"] == i}
            where = f"{g} {i}"
            require(not COUNT_CASES.difference(rows), where+" missing cases")
            require(re.search(rf"SOUL_DONE count \w+ {i} 300"+(" slim" if slim else "")+r"$", log, re.M), where)
            for n in (1, 2, 4):
                row = rows["P9-"+str(n)]
                require(row["ticks"] == 300 and row["equals"] == ([0, n*300, n*300, 0]
                        if g == "Asingle" else [0]*4), where)
                require(sum(row["firstWrites"]) == (0 if g == "Asingle" else n*2), where+" first")
            for case, row in rows.items():
                if case.startswith("P") and "equals" in row and g != "Asingle":
                    require(not sum(row["equals"]+row["writes"]) and not row["strict"]
                            and not row["copies"] and not row["trace"], where+" "+case)
                if case.startswith("N2"):
                    expected = 3 if g == "Asingle" and case.endswith("distinct") else 0
                    require(len(row["notifications"]) == expected, where+" "+case)
                if case.startswith("N3"):
                    require(len(row["trace"]) == 3, where+" "+case)
                if "trace" in row:
                    # F -> S adds a real component delta only in the native use sequence.
                    k = (slim, g[0] if case == "N1" else "common", case)
                    require(row["trace"] == controls.setdefault(k, row["trace"]), where+" "+case)
            native = rows["N1"]["trace"]
            require(len(native) == (16 if not slim and g[0] == "B" else 12), where+" N1")
            for pos in range(0, len(native), 2):
                listener, slot = native[pos:pos+2]
                require(listener.startswith("listener 0/36/1xdragonsurvival:dragon_soul#") and
                        slot == listener.replace("listener 0/36/", f"slot 0/36/{pos//2+1}/"), where+" state")
            if len(native) == 16:
                original = controls[(False, "A", "N1")]
                require(native[::2][:2] == original[::2][:2] and native[6] == original[4]
                        and native[2] != native[4] == native[8] and native[10:14:2] == original[8:12:2]
                        and native[14] != native[12], where+" native transition")
        if g != "Asingle":
            require("SOUL_NO_SERVER_PASS" in log, g+" lifecycle")


def validate(manifest, mode):
    lab = manifest.parent
    verify_inputs(manifest)
    logs = {k: read(lab/k/v) for k, v in LOGS.items()}
    for name, log in logs.items():
        # The deliberate red contract on A is retained as evidence.
        expected = int(name == "Aserve" and "AssertionError: A1 failed" in log)
        require(log.count("SOUL_FAIL") == expected, name+" probe failed")
    if mode in ("baseline", "contract", "all"):
        verify_contract(lab, logs, mode == "baseline")
    if mode in ("menu", "all"):
        verify_menu(logs)
        dev = read(lab/"dev.log")
        require("SIDE_PASS Render thread shared=false" in dev and "SIDE_PASS Server thread shared=true" in dev
                and "SIDE_FAIL" not in dev and "BUILD SUCCESSFUL" in dev, "development client")
    if mode in ("bench", "all"):
        for key in ("Aserve", "Bserve"):
            timing = read(lab/key/"bench.log")
            require("SOUL_FAIL" not in timing, key+" timing failure")
            for i in range(30, 34):
                require(len(re.findall(rf"DUAL_BATCH \w+ {i} ", timing)) == 81, f"{key} {i}")
                for cmd in ("bench", "usebench"):
                    require(re.search(rf"SOUL_DONE {cmd} \w+ {i} 300", timing), f"{key} {cmd} {i}")
                require(re.search(rf"SOUL_DONE usebench \w+ {i+20} 300", timing), f"{key} reverse {i}")
        for key, count in zip(LOGS, (3, 6, 4, 6)):
            require(logs[key].count("SOUL_DONE bench ") >= count, key+" bench")
    if mode in ("profile", "all"):
        for key in ("Aserve", "Bserve"):
            require(len([r for r in records(logs[key]) if r["case"] == "world-ticks"]) == 3, key+" tick data")
            require(any((lab/key/"server/config/spark").glob("*.sparkprofile")), key+" spark")
            stable = read(lab/key/"stable.log")
            require("SOUL_FAIL" not in stable and "STABLE_COMPLETE" in read(lab/"stable-sequence.log"), key)
            require([r["end"] for r in records(stable) if r["case"] == "window" and r["round"] == 44]
                    == list(range(200, 3701, 100)), key+" stable windows")
    if mode in ("paired", "all"):
        verify_statues(lab)
        log = read(lab/"Bplay/clean.log")
        for token in ("SoulPeer joined the game", "SoulTrial joined the game", '"soul_use"', '"soul_change"',
                      "finish_beginner", '"minecraft:overworld"'):
            require(token in log, token)
        player = nbtlib.load(lab/"stored-player.dat")
        ident, table = skins(player["Inventory"][0])
        require(ident == "dragonsurvival:aether_dragon" and set(table) == {ident}, "stored checkpoint")
        require(player["NeoForgeData"]["PlayerPersisted"]["BeloongStoryV1"]["beloong:prologue"]["stage"]
                == "soul_change", "wrong story state")
        peer = nbtlib.load(lab/"peer-swapped.dat")
        for i, expected in enumerate((ident, ident, "star_dragon:star_dragon")):
            species, preset = skins(peer["Inventory"][i])
            require(species == expected and set(preset) == {expected}, "wrong swap species")
            if i < 2:
                require(identical(table, preset), "skin changed across transfer")
        frames = read(lab/"25944-down.csv").splitlines()
        for size in [4367723, 348341]:
            require(sum(s.endswith(","+str(size)) for s in frames) >= 3, f"chest {size}")
    return logs


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--manifest", type=Path, default=DEFAULT)
    parser.add_argument("--mode", choices=("baseline", "menu", "contract", "paired", "bench", "profile", "all"),
                        default="all")
    args = parser.parse_args()
    validate(args.manifest, args.mode)
    print("PASS", args.mode)
