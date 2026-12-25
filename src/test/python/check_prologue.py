"""Check an assembled Core jar against the actual pack. No client or world edits."""
import argparse
import json
import re
import struct
import zipfile
from pathlib import Path

parser = argparse.ArgumentParser()
parser.add_argument("--instance", type=Path, required=True)
parser.add_argument("--jar", type=Path, required=True)
args = parser.parse_args()
jar = zipfile.ZipFile(args.jar)
data = args.instance / "kubejs/data/beloong"
scripts = data / "beloong/npc_script"


def read(path):
    return json.loads(path.read_text(encoding="utf-8-sig"))


def resource(path):
    return json.loads(jar.read(path))


def lookup(key):
    if isinstance(key, dict):
        key = key["translate"]
    for lang in langs:
        assert lang.get(key), key
    used.add(key)


assert not any("Lab.class" in n or "TutorialLayoutTest" in n for n in jar.namelist())
assert "dragonsurvival.ShieldRejectionMixin" in resource("beloong.mixins.json")["mixins"]
langs = []
for locale in ("zh_cn", "en_us"):
    core = resource(f"assets/beloong/lang/{locale}.json")
    lang = read(args.instance / f"kubejs/assets/beloong/lang/{locale}.json")
    langs.append(core | lang)
used = set()
story = read(scripts / "prologue.json")["stories"]["beloong:prologue"]
assert story["environment"]["time"]["value"] == "midnight"
stages = {s["id"]: s for s in story["stages"]}
assert len(stages) == len(story["stages"]) == 56
assert list(stages)[45] == "morning_hold" and not any(s.get("hold") for s in stages.values())
assert list(stages)[-1] == "evacuation" and stages["evacuation"]["evacuate"]
assert stages["arena_hold"]["result"] == "try_breath"
assert "farewell" not in stages
assert [s["waystone"] for s in stages.values() if "waystone" in s] == [[0,78,-57], [0,64,150]]
assert stages["newborn"]["delay"] == 20
assert stages["arena"]["arrival"] and stages["arena"]["tutorial"].endswith("/glide")
assert len(stages["shop_dialogue"]["hints"]) == len(stages["sale_dialogues"]["hints"]) == 2
assert stages["shop_dialogue"]["hints"][1]["enter"] == [dict(type="coins", once="coins")]
assert set(stages["meet"]["hints"][0]["endings"]) == {"identity","place"}
for tutorial in (data / "beloong/tutorial/prologue").glob("*.json"):
    config = read(tutorial)
    assert config["mode"] in {"strict","guide","hint"}
    seen_steps = set()
    for step in config["steps"]:
        assert step["target"] not in seen_steps
        seen_steps.add(step["target"])
        lookup(step["text"])
        for language in langs:
            if step["target"] != "counts":
                assert language[step["text"]].count("%s") == len(step["keys"]), step
    assert config["guide"] in seen_steps
scenes = 0
for stage in stages.values():
    if "tutorial" in stage:
        t = read(data / "beloong/tutorial" / (stage["tutorial"].split(":")[1]+".json"))
        lookup("beloong.tutorial."+t["guide"])
        if t["guide"] == "craft_shield":
            assert t["timeout"] == 2400
    hints = list(stage.get("hints", []))
    if "tutorial" in stage and t["goal"].get("retry_scene"):
        hints.append({"chatbox":t["goal"]["retry_scene"]})
    for hint in hints:
        scenes += 1
        scene = read(data / "chatbox/dialogues" / (hint["chatbox"].split(":")[1]+".json"))
        assert scene["hideGui"] and scene["isScreen"] and not any(scene[k] for k in ("isEsc","isPause","isHistoricalSkip"))
        theme = resource("data/beloong/chatbox/theme/"+scene["theme"].split(":")[1]+".json")
        for texture in re.findall(r'beloong:(textures/[^"]+\.png)',json.dumps(theme)):
            assert "assets/beloong/"+texture in jar.namelist(), texture
        groups = scene["dialogues"]
        pending = ["start"]
        endings = set()
        seen = set()
        while pending:
            group = pending.pop()
            assert group not in seen
            seen.add(group)
            pages = groups[group]
            for index, page in enumerate(pages):
                if page["dialogBox"]["text"]:
                    lookup(page["dialogBox"]["text"])
                    lookup(page["dialogBox"]["name"])
                else:
                    assert (stage["id"] == "dusk" and index == 0 and len(page["options"]) == 2
                            or stage["id"] == "trial_intro" and index in (6, 7) and len(page["options"]) == 1)
                for actor in page["portrait"]:
                    path = theme["portrait"][actor]["texture"].replace("beloong:", "assets/beloong/")
                    image = jar.read(path)
                    if actor.startswith("actor_"):
                        assert struct.unpack(">II",image[16:24]) == (1024,1024), path
                assert not page.get("command")
                if "options" in page:
                    for option in page["options"]:
                        lookup(option["text"])
                        if option["next"] == "finish":
                            endings.add("finish")
                        elif not option["next"]:
                            assert index + 1 < len(pages)
                        else:
                            pending.append(option["next"])
            if "options" not in pages[-1]:
                assert group == "start" or group.startswith("end_")
                endings.add("finish" if group == "start" else group[4:])
        assert seen == set(groups) and endings == set(hint.get("endings", ["finish"]))
results = set()
for script in scripts.glob("*.json"):
    for role in read(script).get("roles", []):
        nodes = role["nodes"]
        for root in nodes["start"]["choices"]:
            if not root.get("direct") or root.get("story") != "beloong:prologue":
                continue
            stage = stages[root["stage"]]
            if "next" not in root:
                assert stage["id"] in ("shop_buy", "shop_sell") and root["actions"][0]["type"] == "shop"
                continue
            pending = [(root["next"], set())]
            while pending:
                key, path = pending.pop()
                assert key not in path
                node = nodes[key]
                for line in node["pages"]:
                    lookup(line)
                assert node["choices"]
                for choice in node["choices"]:
                    lookup(choice["text"])
                    if choice.get("automatic"):
                        assert len(node["choices"]) == 1
                    if "next" in choice:
                        pending.append((choice["next"], path | {key}))
                    else:
                        assert choice["stage"] == stage["id"] and choice["result"] == stage["result"]
                        results.add(stage["id"])
assert results == {key for key,s in stages.items() if "result" in s}
for key in used:
    assert re.findall(r"§.|%[0-9$]*s",langs[0][key]) == re.findall(r"§.|%[0-9$]*s",langs[1][key]),key
for part in ("alarm","epilogue"):
    path = args.instance / f"kubejs/assets/beloong/opening/{part}.json"
    for caption in read(path)["captions"]:
        lookup(caption["key"])
assert not {k for k in langs[0] if k.startswith("beloong.prologue.n")} - used
print(f"PROLOGUE_PASS {len(stages)} stages, {scenes} scenes, {len(results)} talk outcomes, {len(used)} bilingual keys")
