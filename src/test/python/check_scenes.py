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
    assert settings["promptAt"] == 10500
    assert [c["start"] for c in captions] == [600,3200,3200,7000]
    assert captions[0]["end"] == 2800 and captions[0]["scale"] == 1.3
    for c in captions:
        assert c["fadeIn"] > 0
        assert c["start"] + c["fadeIn"] <= (c["end"] or settings["promptAt"]) - c["fadeOut"]
        assert 0.5 <= c["scale"] <= 2
    for when in range(0,settings["promptAt"] + 1,10):
        visible = [c for c in captions if c["start"] <= when and (not c["end"] or when < c["end"])]
        assert len({c["row"] for c in visible}) == len(visible), (when,visible)
    print("N00: both locales, four captions, no overlapping active rows")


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
