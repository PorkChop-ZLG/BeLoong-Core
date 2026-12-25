"""Cross-check the packaged finale, story text and limited changes to the original FTB chapter."""
import argparse
import json
import re
from pathlib import Path
from zipfile import ZipFile


def load(path):
    return json.loads(path.read_text(encoding="utf-8-sig"))


def chapter(path):
    # A strict subset of FTB SNBT used in loong_palace. Preserve typed numbers and order.
    text = path.read_text(encoding="utf-8-sig")
    tokens = iter(re.findall(r'"(?:\\.|[^"\\])*"|[{}:\[\]]|[^\s,{}\[\]:"]+', text))

    def parse(first):
        if first == "{":
            result = {}
            while (key := next(tokens)) != "}":
                assert next(tokens) == ":" and key not in result, key
                result[key] = parse(next(tokens))
            return result
        if first == "[":
            items = []
            while (item := next(tokens)) != "]":
                items.append(parse(item))
            return items
        assert first not in ("]", "}", ":")
        return first

    obj = parse(next(tokens))
    assert not list(tokens)
    return obj


def verify_quests(before, after):
    file = "chapters/loong_palace.snbt"
    original = chapter(before / file)
    edits = {
        "60304C9009AEC933": "27E39DE988D34A56",
        "3D74C6BF68CB4A92": "03E5068875A3B85C",
        "294DCB1F2F69927E": "29DF8A62E564F2EE",
        "7F6793C865F7784D": "345C4E204B91CACF",
    }
    for quest in original["quests"]:
        name = quest["id"].strip('"')
        if name not in edits:
            continue
        key = edits.pop(name)
        removed, = [r for r in quest["rewards"] if r["id"] == json.dumps(key)]
        quest["rewards"].remove(removed)
        if name == "7F6793C865F7784D":
            assert not quest.pop("rewards")
            task, = quest["tasks"]
            assert task.pop("dimension") == '"minecraft:overworld"'
            task.update(type='"advancement"', advancement='"beloong:beloong/skip_beginner_tutorial"', criterion='""')
    assert not edits and original == chapter(after / file)
    for lang in ("zh_cn", "vi_vn"):
        path = f"lang/{lang}.snbt"
        def unrelated(folder):
            source = (folder / path).read_text(encoding="utf-8-sig")
            return re.sub(r"(?ms)^\s*quest\.(?:3D74C6BF68CB4A92|294DCB1F2F69927E)\.quest_desc: \[.*?^\s*\]$", "", source)
        assert unrelated(before) == unrelated(after)


def verify(instance, jar, before):
    data = instance / "kubejs/data/beloong"
    story = data / "beloong"
    assets = instance / "kubejs/assets/beloong"
    stages = load(story / "npc_script/prologue.json")["stories"]["beloong:prologue"]["stages"]
    assert [s["id"] for s in stages[45:]] == (
        "morning_hold curse_talk curse_lesson trial_intro walk_trial golem_trial soul_gift "
        "soul_use soul_change alarm evacuation").split()
    assert all(s["environment"]["time"]["value"] == 1000 for s in stages[45:])
    assert stages[47]["enter"] == [dict(type="command", value="experience add @s 30 levels", once="prologue_curse_levels")]
    assert stages[49]["arrival"] and stages[49]["route"] == "beloong:mo_route_9"
    assert not any(s.get("hold") for s in stages)
    growth = load(story / "tutorial/prologue/growth.json")
    assert growth["timeout"] == 3600 and growth["goal"] == {
        "type": "growth", "items": ["dragonsurvival:elder_dragon_bone", "dragonsurvival:heart_element"]}
    curse = load(story / "tutorial/prologue/curse_lesson.json")
    assert curse["goal"] == dict(type="curse", ability="dragonsurvival:qi_concentration",
                                 advancement="beloong:beloong/dragon_curse")
    trial = stages[50]["trial"]
    assert stages[50]["result"] == "retry_trial" and stages[49]["area"] == trial["bounds"]
    for point in ("spawn", "watch", "landing"):
        assert len(trial[point]) == 3
        assert all(trial["bounds"][k] <= v <= trial["bounds"][k+3] for k,v in enumerate(trial[point]))
    assert trial["ticks"] == 2400 and trial["entity"] == "minecraft:iron_golem"
    assert trial["advancement"] == "beloong:beloong/combat_training"
    assert load(story / "npc_route/mo_route_9.json")["waypoints"][-1] == trial["landing"]
    assert stages[52]["soul_use"] and stages[54]["narration"] and stages[55]["evacuate"]
    assert stages[54]["enter"] == [dict(type="sound", value="minecraft:item.goat_horn.sound.0")]
    assert not load(story / "npc_story/mo.json")["lease"]["keep_after_finish"]
    nodes = load(story / "npc_script/mo.json")["roles"][0]["nodes"]
    assert not nodes["soul_gift"].get("enter")
    assert nodes["receive_soul"]["enter"] == [dict(type="give_item", value="dragonsurvival:dragon_soul",
                                                  count=1, once="prologue_empty_soul")]
    content = (Path(__file__).resolve().parents[3] / "docs/plans/2026-12-25-npc-prologue-finale-design.md").read_text(encoding="utf8")
    rows = re.findall(r"^\| (\d+) \| (字幕|玩家|末) \| (.*?) \| ", content, re.M)
    assert len(rows) == 72
    source = instance / "docs/story/main/ch00_prologue/游戏实装剧本.md"
    raw = source.read_text(encoding="utf8").splitlines() if source.exists() else None
    for branch, target in (("origins","curse"), ("curse","concentrate")):
        choices = nodes[branch]["choices"]
        assert len(choices) == 2 and all(c["next"] == target for c in choices)
    assert nodes["try_again"]["choices"][0]["result"] == stages[50]["result"]
    spoken = []
    for name, node in nodes.items():
        if name == "start":
            continue
        player = node.get("speaker") == "beloong.prologue.you"
        spoken.extend((key, player) for key in node.get("pages", []))
        spoken.extend((choice["text"], True) for choice in node.get("choices", []) if not choice.get("automatic"))
    for name in ("growth_rest", "trial_intro", "soul_change", "evacuation"):
        scene = load(data / f"chatbox/dialogues/prologue/{name}.json")
        for pages in scene["dialogues"].values():
            for page in pages:
                box = page.get("dialogBox", {})
                if box.get("text"):
                    spoken.append((box["text"], box["name"]["translate"] == "beloong.prologue.you"))
                spoken.extend((option["text"], True) for option in page.get("options", []))
    expected = set()
    counter = {}
    zh, en = [load(assets / f"lang/{loc}.json") for loc in ("zh_cn","en_us")]
    for number, role, line in rows:
        i = int(number)
        if raw:
            assert raw[i-1].split(chr(96))[1] == line
        stage = 18 + sum(i >= start for start in (429,459,491,511))
        counter[stage] = counter.get(stage,0)+1
        key = f"beloong.prologue.n{stage}.line{counter[stage]:02d}"
        assert zh[key] == ("§e" if role == "玩家" else "") + line and en[key], key
        if role != "字幕":
            expected.add((key, role == "玩家"))
    actual = [v for v in spoken if re.fullmatch(r"beloong[.]prologue[.]n(18|19|2[012])[.]line[0-9]+", v[0])]
    assert len(actual) == len(expected) == 65 and set(actual) == expected, set(actual) ^ expected
    for part, seq in (("alarm",range(1,4)), ("epilogue",range(14,18))):
        timeline = load(assets / f"opening/{part}.json")
        assert timeline["prompt"] == ""
        assert [row["key"] for row in timeline["captions"]] == [f"beloong.prologue.n22.line{i:02d}" for i in seq]
        assert all(row["start"] + row["fadeIn"] <= timeline["promptAt"] for row in timeline["captions"])
    verify_quests(before,instance / "config/ftbquests/quests")
    with ZipFile(jar) as release:
        for name in ("PrologueExit","FinalePayload","GolemTrial"):
            assert "com/zonlong/beloong/npcstory/"+name+".class" in release.namelist()
        assert not any("prologuelab" in name.lower() for name in release.namelist())
    print("FINALE_PASS 56 stages, 65 lines/options, 7 captions, FTB chapter delta verified")


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    for arg in ("instance","jar","quests-before"):
        parser.add_argument("--"+arg, required=True, type=Path)
    args = parser.parse_args()
    verify(args.instance,args.jar,args.quests_before)
