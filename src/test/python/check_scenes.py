"""Offline checks for the opening, white dragon anchor and chained ChatBox scenes."""
import argparse
from pathlib import Path
import io
import math
import struct
import zlib

import nbtlib

from check_flight import Palace, load

ROOT = Path("src/main/resources")


def check_opening(instance):
    settings = load(instance / 'kubejs/assets/beloong/opening/narration.json')
    captions = settings["captions"]
    for locale in ("zh_cn", "en_us"):
        values = load(ROOT / f"assets/beloong/lang/{locale}.json")
        values.update(load(instance / f"kubejs/assets/beloong/lang/{locale}.json"))
        for key in [settings["prompt"], *(c["key"] for c in captions)]:
            assert values[key].strip(), key
    assert settings["promptAt"] == 15500
    assert [c["key"] for c in captions] == ["beloong.opening." + key for key in
        ("cry", "cry", "cry", "dream", "nightmare", "echo")]
    assert [c["start"] for c in captions] == [600, 2000, 3400, 6000, 9300, 12300]
    assert [c["end"] for c in captions] == [1800, 3200, 5400, 9000, 12000, 0]
    assert [c["scale"] for c in captions] == [1, 1.5, 2, 1, 1, 1]
    for c in captions:
        assert c["row"] == 0
        assert c["fadeIn"] > 0
        assert c["start"] + c["fadeIn"] <= (c["end"] or settings["promptAt"]) - c["fadeOut"]
        assert 0.5 <= c["scale"] <= 2
    assert all(0 < a["end"] < b["start"] for a, b in zip(captions, captions[1:]))
    aliases = load(instance / "kubejs/assets/beloong/sounds.json")
    sounds = settings["sounds"]
    expected = ["wind", "heartbeat", "wings", "heartbeat", "rumble", "heartbeat",
                "inhale", *["heartbeat"] * 5, "echo"]
    assert [s["id"] for s in sounds] == ["beloong:opening." + name for name in expected]
    assert [s["start"] for s in sounds] == [0, 600, 1620, 2000, 2180, 3400, 5970,
                                          6220, 7320, 8550, 9930, 11450, 12360]
    # In-game mix approved on 2026-12-26, including the final rumble adjustment.
    assert [s["volume"] for s in sounds] == [1, .416, .116, .612, .25, .854, .746,
                                           .346, .271, .219, .143, .0864, .5]
    for s in sounds:
        assert 0 < s["volume"] <= 1 and .5 <= s["pitch"] <= 2
        assert len(aliases[s["id"].split(":")[1]]["sounds"]) == 1
    assert sounds[0]["end"] == sounds[4]["end"] == 5400
    assert aliases["opening.echo"]["sounds"][0]["name"] == "iceandfire:mobs/dragon/ice/adult_die_0"
    assert sounds[-1]["fadeIn"] == 570 and sounds[-1]["fadeOut"] == 840
    print("N00: both locales, six separate captions, 13 sound cues, rumble 25%, single ending cry 50%")


def check_white(instance):
    palace = Palace(instance)
    with (palace.regions.parent / "entities/r.0.-1.mca").open("rb") as file:
        file.seek(4 * ((-80 // 16) % 32 * 32))
        offset = int.from_bytes(file.read(3), "big")
        assert offset
        file.seek(offset * 4096)
        length, compression = struct.unpack(">IB", file.read(5))
        assert compression == 2
        chunk = nbtlib.File.parse(io.BytesIO(zlib.decompress(file.read(length - 1))))
    actors = [e for e in chunk["Entities"] if e["id"] == "beloong:white_dragon"]
    assert len(actors) == 1
    x,y,z = map(float, actors[0]["Pos"])
    assert (x,y,z) == (.5,113.1875,-79.5)
    # First camera faces north at the counter. Check a superset of projected face rays.
    # Ignore the space below the face, where the counter is intentionally visible.
    for degree in range(-16,-3):
        theta = math.radians(degree)
        for distance in range(215,361,5):
            for sample in range(101):
                t = sample / 100
                d = t * distance / 100
                xx = x - math.sin(theta) * d
                zz = z - math.cos(theta) * d
                yy = y + .98 + (1.64 - .98) * t
                block = palace.block(math.floor(xx), math.floor(yy), math.floor(zz))
                if block == "minecraft:spruce_trapdoor":
                    assert yy > 114.1875
                elif block == "minecraft:flower_pot":
                    assert yy > 114.375
                else:
                    assert block == "minecraft:air", (xx, yy, zz, block)
    print("N10: one anchor in counter chunk, sampled shot 1 face rays clear")


def check_dialogues(instance):
    data = instance / "kubejs/data/beloong"
    story = load(data / "beloong/npc_script/prologue.json")["stories"]["beloong:prologue"]
    stages = {s["id"]:s for s in story["stages"]}
    assert stages["white_cg"]["cutscene_actor"] == "beloong:white_dragon"
    assert stages["white_cg"]["cutscene"] == "white_dragon_entrance"
    assert stages["walk_treasury"]["area"] == stages["white_cg"]["area"]
    for stage in ("shop_dialogue","sale_dialogues"):
        hints = stages[stage]["hints"]
        assert len(hints) == 2
        for hint, actor in zip(hints, ("white_dragon","mo")):
            assert hint["required"] and not hint.get("delay")
            path = hint["chatbox"].split(":")[1]
            script = load(data / f"chatbox/dialogues/{path}.json")
            assert script["theme"] == "beloong:gal/" + actor
            theme = load(ROOT / f"data/beloong/chatbox/theme/gal/{actor}.json")
            plate = theme["dialogBox"]["attachment"][0]["value"].split(":")[1]
            assert (ROOT / "assets/beloong" / plate).is_file()
            for group in script["dialogues"].values():
                for page in group:
                    assert actor in page["dialogBox"]["name"]["translate"]
                    assert set(page["portrait"]).issubset(theme["portrait"])
    print("N10/N13: both chains immediate and mandatory, names and plates match themes")


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--instance", required=True, type=Path)
    pack = parser.parse_args().instance
    check_opening(pack)
    check_white(pack)
    check_dialogues(pack)
