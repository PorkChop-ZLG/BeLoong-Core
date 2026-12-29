"""Recompute size, timing, allocation, frame and traffic results from the archived raw data."""
import argparse
import io
import json
import math
import re
import statistics
import zipfile
import zlib
from pathlib import Path

import nbtlib

from check_dragon_soul_dual_side import DEFAULT, read, records, require, validate


def summary(data):
    x = sorted(data)
    return dict(n=len(x), median=statistics.median(x), p95=x[math.ceil(.95*len(x))-1],
                p99=x[math.ceil(.99*len(x))-1], maximum=x[-1])


def sizes(path):
    stack = nbtlib.load(path)
    soul = stack["components"]["dragonsurvival:dragon_soul"]
    result = {}
    for name, item in (("stack", stack), ("component", soul)):
        buf = io.BytesIO()
        # Full file includes its root header. The component is the payload of a named tag.
        item.write(buf)
        result[name] = len(buf.getvalue())
        result[name+"_zlib"] = len(zlib.compress(buf.getvalue()))
    return result


def operations(log, repeat=False):
    batches = re.findall(r"DUAL_BATCH \w+ (\d+) (\w+) (\d+) (\d+) (\d+) (\d+)", log)
    rounds = range(61,65) if repeat else range(50,54)
    result = {}
    names = ["store", "withdraw", "swap"]
    if not repeat:
        names.extend(["encode", "restore", "wire", "swapStar", "swapFull", "withdrawFull"])
    for name in names:
        samples = [(int(i), int(k), int(ns)/int(n)/1000, int(b)/int(n))
                   for i, action, k, n, ns, b in batches if action == name and int(i) in rounds and int(n) == 24]
        require(sorted((i,k) for i,k,_,_ in samples) == [(i,k) for i in rounds for k in range(9)], name)
        result[name] = dict(us=summary([s[2] for s in samples]), bytes=summary([s[3] for s in samples]),
                            rounds=[statistics.median(s[2] for s in samples if s[0] == i) for i in rounds])
    return result


def menu(rows, rounds):
    result = {}
    for case in ("first", "both-1", "both-2", "both-4", "shared", "cursor", "remote", "dynamic", "empty", "full"):
        samples = [r["ns"] for r in rows if r["case"] == case and r["round"] in rounds]
        require(len(samples) == len(rounds) and all(len(s) == (41 if case == "first" else 9) for s in samples), case)
        result[case] = summary([ns/1000 for group in samples for ns in group])
    return result


def traffic(lab):
    result = {}
    for direction, sizes_by_type, count in [("up", (161777, 12911), 6), ("down", (4367723, 348341), 3)]:
        frames = [list(map(int, line.split(","))) for line in read(lab/f"25944-{direction}.csv").splitlines()]
        for kind, length in zip("FS", sizes_by_type):
            # The very first full-chest open was a warm-up. Use only the six F3+L runs.
            rows = [wire for _, wire, raw in frames if raw == length][-count:]
            require(len(rows) == count, str(length))
            result[direction+kind] = dict(uncompressed=length, wire=summary(rows), values=rows)
    return result


def client(lab):
    results = {"F": [], "S": []}
    runs = sorted((lab/"first-profiling").glob("*.zip"))
    require(len(runs) == 6, "client runs")
    for path, kind in zip(runs, "FSSFFS"):
        with zipfile.ZipFile(path) as z:
            raw = z.read("client/metrics/ticking.csv").decode().splitlines()
        require(raw[0] == "@tick,ticktime", "unknown frame data")
        times = [float(row.split(",")[1])/1e6 for row in raw[1:]]
        results[kind].append(times)
    return {k: dict(**summary([x for run in runs for x in run]), over50=sum(x > 50 for run in runs for x in run),
                    runs=[summary(s) for s in runs]) for k, runs in results.items()}


def report(manifest):
    lab = manifest.parent
    logs = validate(manifest, "all")
    result = dict(traffic=traffic(lab), frame_ms=client(lab))
    for g in "AB":
        log = read(lab/(g+"serve")/"bench.log")
        rows = records(log)
        data = sizes(lab/(g+"serve")/"stored.nbt")
        data["packet"] = {n: dict(item=int(item), payload=int(payload)) for n, item, payload in
                          re.findall(r"DUAL_BYTES \w+ (\d+) (\d+) (\d+)", log)}
        data["actions"] = operations(log)
        data["dedicated_us"] = menu(rows, range(30,34))
        data["single_us"] = menu(records(logs[g+"single"]), range(4))
        if g == "B":
            data["slim_us"] = menu(records(logs[g+"single"]), range(4,6))
        intervals = []
        stable = read(lab/(g+"serve")/"stable.log")
        data["repeat"] = operations(stable, repeat=True)
        clean = [r for r in records(stable) if r["case"] == "window" and r["round"] == 44]
        require([r["end"] for r in clean] == list(range(200,3701,100)), "incomplete control")
        for i in range(3):
            chunks = clean[i*12:i*12+12]
            samples = [ns/1e6 for r in chunks for ns in r["ns"]]
            require(len(samples) == 1200, "tick count")
            intervals.append(samples)
        data["mspt"] = dict(**summary(sum(intervals, [])), runs=[summary(s) for s in intervals])
        result[g] = data
    out = lab/"results.json"
    out.write_text(json.dumps(result, indent=2), encoding="utf8")
    print(out)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--manifest", type=Path, default=DEFAULT)
    report(parser.parse_args().manifest)
