"""Check the shipped NPC animation curves, sunrise and N17 reward page offline."""
import argparse
import hashlib
import io
import json
import math
import zipfile
from pathlib import Path

from PIL import Image


ROOT = Path(__file__).resolve().parents[2] / "main/resources"
ORIGINAL = ("idle", "fly", "sit", "walk", "run", "attack", "glide", "glide_flap")
SLEEP = ("sleep_start", "sleep", "sleep_end")
ORIGINAL_DIGEST = "52149b9ad71edb8e2cd90de9ff4170d400736e39e800059b42068b639c2e56f7"
SOURCE_DIGEST = "c7afb0409c0f5bc806ea7ea39da453cf5e7671c56423a123a8cc9021fe5fefec"
CALIBRATED = {"Left_Wing_Root", "LeftBackHair", "LeftMidSideHair", "LeftSideHangHair", "LeftCloak_2_1"}


def resource(jar, name):
    raw = jar.read(name)
    assert raw == (ROOT / name).read_bytes(), f"Rebuild stale resource {name}"
    return raw


def sample(track, seconds):
    if isinstance(track, (int, float)):
        return [track] * 3
    if isinstance(track, list):
        return track
    keys = sorted((float(t), v) for t, v in track.items())
    if seconds <= keys[0][0]:
        return keys[0][1]
    for (start, a), (end, b) in zip(keys, keys[1:]):
        if start < seconds <= end:
            return [x + (y - x) * (seconds - start) / (end - start) for x, y in zip(a, b)]
    return keys[-1][1]


def check_join(before, end, after, start):
    for bone, channels in before["bones"].items():
        for key, curve in channels.items():
            a = sample(curve, end)
            b = sample(after["bones"][bone][key], start)
            assert all(abs(x-y) < 1e-5 for x, y in zip(a, b)), (bone, key, end, start, a, b)


def check_animations(jar, instance):
    source = (instance / "kubejs/assets/dragonsurvival/animations/mo.animation.json").read_bytes()
    assert hashlib.sha256(source).hexdigest() == SOURCE_DIGEST, "Recheck repaired player animation"
    player = json.loads(source)["animations"]["sleep_left"]
    clips = json.loads(resource(jar, "assets/beloong/animations/mo.animation.json"))["animations"]
    previous = json.dumps({name: clips[name] for name in ORIGINAL}, sort_keys=True, separators=(",", ":"))
    assert hashlib.sha256(previous.encode()).hexdigest() == ORIGINAL_DIGEST
    model = json.loads(resource(jar, "assets/beloong/geo/mo.geo.json"))["minecraft:geometry"][0]
    rig = {bone["name"] for bone in model["bones"]}
    assert len(player["bones"]) == 228
    for name, ticks in zip(SLEEP, (52, 80, 48)):
        clip = clips[name]
        assert clip["loop"] is (name == "sleep") and clip["animation_length"] * 20 == ticks
        assert set(clip["bones"]) == set(player["bones"]) | {"Weapen"}
        assert set(clip["bones"]) <= rig
        for bone, tracks in clip["bones"].items():
            for channel, curve in tracks.items():
                assert channel in {"rotation", "position", "scale"}
                if isinstance(curve, dict):
                    times = [float(k) for k in curve]
                    assert times == sorted(set(times)) and times[0] == 0 and times[-1] == ticks / 20
                for tick in range(ticks + 1):
                    pose = sample(curve, tick / 20)
                    assert len(pose) == 3 and all(math.isfinite(x) for x in pose), (name, bone, channel, tick)
    down, bed, up = (clips[name] for name in SLEEP)
    for bone, channels in player["bones"].items():
        for key, curve in channels.items():
            if bone not in CALIBRATED or key != "rotation":
                assert bed["bones"][bone][key] == curve, (bone, key)
    check_join(down, 2.6, bed, 0)
    check_join(bed, 4, bed, 0)
    check_join(bed, ((300-112) % 80) / 20, up, 0)
    check_join(up, 2.4, down, 0)
    for clip, tick in ((down, 28), (up, 21)):
        assert sample(clip["bones"]["LeftLowerLeg"]["rotation"], tick / 20)[0] > 110
        assert sample(clip["bones"]["LeftForeArm"]["rotation"], tick / 20)[0] > -30
    assert sample(up["bones"]["ysmGlowLeftEyeball"]["scale"], .5)[1] == 1
    print("S03: 8 original actions, 228 repaired tracks, 3 clips, 4 phase joins and frame values OK")


def check_portrait(jar):
    portraits = json.loads(resource(jar, "data/beloong/chatbox/theme/gal/mo.json"))["portrait"]
    new = portraits["actor_morning_gentle"]
    old = portraits["actor_gentle"]
    assert new["texture"] != old["texture"] and new == {**old, "texture": new["texture"]}
    path = new["texture"].replace("beloong:", "assets/beloong/")
    with Image.open(io.BytesIO(resource(jar, path))) as image:
        assert image.size == (1024, 1024) and image.mode == "RGBA"
        assert image.getchannel("A").getextrema() == (0, 255)
    assert json.loads(resource(jar, path + ".mcmeta"))["texture"] == {"blur": True, "clamp": True}
    print("N17: morning_gentle RGBA, metadata and theme OK")


def check_script(instance):
    def load(name):
        return json.loads((instance / "kubejs" / name).read_text(encoding="utf-8-sig"))

    story = load("data/beloong/beloong/npc_script/prologue.json")["stories"]["beloong:prologue"]
    stages = {s["id"]: s for s in story["stages"]}
    night = stages["sleep_cg"]
    assert night["cutscene"] == "mo_treasure_rest" and night["cutscene_actor"] == "beloong:mo"
    assert "environment" not in night
    assert stages["bed_rest"]["environment"]["time"]["value"] == 15000
    cues = night["cg_time_cues"]
    assert all(cue["cg"] == night["cutscene"] for cue in cues)
    assert [(c["tick"], c["time"]["value"], c["time"]["transition"]) for c in cues] == [
        (60, 18000, 52), (180, 22500, 80), (260, 1000, 40)]
    for key, limit in (("wake", 1500), ("breakfast", 1500), ("morning_hold", 2500)):
        assert stages[key]["environment"]["time"]["value"] == limit
    hint, = stages["breakfast"]["hints"]
    assert hint["chatbox"] == "beloong:prologue/breakfast" and hint["required"] and not hint.get("enter")
    payment, = hint["page_actions"]
    scene = load("data/beloong/chatbox/dialogues/prologue/breakfast.json")["dialogues"]
    page = scene[payment["group"]][payment["index"]]
    assert "actor_morning_gentle" in scene["start"][0]["portrait"]
    assert "actor_morning_gentle" in page["portrait"]
    assert load("assets/beloong/lang/zh_cn.json")[page["dialogBox"]["text"]] == "一日之计在于晨，来吃早饭了。"
    gifts = payment["actions"]
    assert len(gifts) == len({g["once"] for g in gifts if g["once"] and g["type"] == "give_item"}) == 2
    assert {g["value"]: g["count"] for g in gifts} == {
        "dragonsurvival:elder_dragon_bone": 64, "dragonsurvival:heart_element": 50}
    print("N16/N17: overnight time cues and one-time breakfast page OK")


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--jar", type=Path, required=True)
    parser.add_argument("--instance", type=Path, required=True)
    args = parser.parse_args()
    with zipfile.ZipFile(args.jar) as archive:
        check_animations(archive, args.instance)
        check_portrait(archive)
    check_script(args.instance)
