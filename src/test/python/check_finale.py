"""Cross-check the packaged finale, story text and limited changes to the original FTB chapter."""
import argparse
import json
import re
import subprocess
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


def verify_release_quests(instance, revision):
    """For Core-only releases, compare the whole chapter and both translations with a pinned pack revision."""
    root = Path("config/ftbquests/quests")
    for name in ("chapters/loong_palace.snbt", "lang/zh_cn.snbt", "lang/vi_vn.snbt"):
        path = root / name
        expected = subprocess.check_output(["git", "-C", instance, "show", f"{revision}:{path.as_posix()}"])
        assert (instance / path).read_bytes().replace(b"\r\n", b"\n") == expected.replace(b"\r\n", b"\n"), name
    quests = {q["id"].strip('"'): q for q in chapter(instance / root / "chapters/loong_palace.snbt")["quests"]}
    for key in ("60304C9009AEC933", "3D74C6BF68CB4A92", "294DCB1F2F69927E"):
        reward, = quests[key]["rewards"]
        assert reward["type"] == '"xp"' and reward["xp"] == "100", key
    skip = quests["7F6793C865F7784D"]
    task, = skip["tasks"]
    assert not skip.get("rewards") and task["type"] == '"advancement"'
    assert task["advancement"] == '"beloong:beloong/skip_beginner_tutorial"' and task["criterion"] == '""'


def verify_talk(nodes):
    """Verify the two paths from dusk and the continuous one-reply-at-a-time trial intro."""
    dusk = nodes["dusk"]
    assert dusk["reply_first"] and dusk["pages"] == []
    assert dusk["choices"] == [dict(text=f"beloong.prologue.n16.line{i:02d}", next="dusk_tired") for i in (1,2)]
    tired = nodes["dusk_tired"]
    assert tired["pages"] == ["beloong.prologue.n16.line03", "beloong.prologue.n16.line04"]
    assert not tired.get("speaker")
    reply, = tired["choices"]
    assert reply["text"] == "beloong.prologue.n16.line05" and reply["result"] == "rest_after_battle"

    prefix = "beloong.prologue.n20."
    key = "trial_intro"
    sequence = []
    for _ in range(14):
        node = nodes[key]
        assert not node.get("speaker")
        assert node.get("reply_first",False) == (not node["pages"])
        sequence.extend(node["pages"])
        reply, = node["choices"]
        if reply.get("automatic"):
            assert reply["result"] == "walk_to_trial"
            break
        sequence.append(reply["text"])
        key = reply["next"]
    else:
        raise AssertionError("Missing R9 departure")
    assert sequence == [prefix + f"line{i:02d}" for i in range(1,14)] + [prefix+"walk"]
    ready = nodes["trial_ready"]
    assert ready["pages"] == [prefix+"line14"] and not ready.get("speaker")
    accept, decline = ready["choices"]
    assert accept["text"] == prefix+"line15" and accept["result"] == "ready_trial"
    assert accept["trial_phase"] == "ready"
    assert decline == dict(text=prefix+"not_ready", icon="decline")
    retry, = nodes["try_again"]["choices"]
    assert retry["result"] == "retry_trial" and retry["trial_phase"] == "retry"


def verify(instance, jar, before, release_revision=None):
    data = instance / "kubejs/data/beloong"
    story = data / "beloong"
    assets = instance / "kubejs/assets/beloong"
    stages = load(story / "npc_script/prologue.json")["stories"]["beloong:prologue"]["stages"]
    assert [s["id"] for s in stages[45:]] == (
        "morning_hold curse_talk curse_lesson trial_intro walk_trial golem_trial soul_gift "
        "soul_use soul_change alarm evacuation").split()
    assert [s["environment"]["time"]["value"] for s in stages[45:]] == [
        2500, 3500, 3500, 4500, 4500, 5000, 5500, 5500, 5500, 5500, 5500]
    assert stages[47]["enter"] == [dict(type="command", value="experience add @s 30 levels", once="prologue_curse_levels")]
    assert stages[49]["arrival"] and stages[49]["route"] == "beloong:mo_route_9"
    assert not any(s.get("hold") for s in stages)
    growth = load(story / "tutorial/prologue/growth.json")
    assert growth["timeout"] == 3600 and growth["goal"] == {
        "type": "growth", "advancement": "beloong:beloong/young_dragon"}
    assert [step["target"] for step in growth["steps"]] == ["growth","growth_rest"]
    curse = load(story / "tutorial/prologue/curse_lesson.json")
    assert curse["goal"] == dict(type="curse", ability="dragonsurvival:qi_concentration",
                                 advancement="beloong:beloong/dragon_curse")
    trial = stages[50]["trial"]
    assert trial["ready_result"] == "ready_trial"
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
    verify_talk(nodes)
    spoken = []
    for name, node in nodes.items():
        if name == "start":
            continue
        player = node.get("speaker") == "beloong.prologue.you"
        spoken.extend((key, player) for key in node.get("pages", []))
        spoken.extend((choice["text"], True) for choice in node.get("choices", []) if not choice.get("automatic"))
    for name in ("growth_rest", "soul_change", "evacuation"):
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
    # Keep the original script as baseline and enumerate every approved wording change.
    replacements = {
        "beloong.prologue.n20.line14": "我要召唤铁傀儡了，你准备好了吗？",
        "beloong.prologue.n20.line15": "我准备好了",
        "beloong.prologue.n22.line12": "快跳！",
        "beloong.prologue.n22.line14": "母亲、龙宫、龙王、末\n预言、龙血、化龙",
    }
    for number, role, line in rows:
        i = int(number)
        stage = 18 + sum(i >= start for start in (429,459,491,511))
        counter[stage] = counter.get(stage,0)+1
        key = f"beloong.prologue.n{stage}.line{counter[stage]:02d}"
        if raw:
            # The published script incorporated the approved evacuation line in da5229ea.
            script_line = replacements[key] if release_revision and key == "beloong.prologue.n22.line12" else line
            assert raw[i-1].split(chr(96))[1] == script_line, (i, key)
        assert zh[key] == ("§e" if role == "玩家" else "") + replacements.get(key,line) and en[key], key
        if role != "字幕":
            expected.add((key, role == "玩家"))
    for key, line in (("beloong.prologue.n20.walk","走吧，跟我去演武场。"),
                      ("beloong.prologue.n20.not_ready","§e还没准备好")):
        assert zh[key] == line and en[key] and en[key].startswith("§e") == line.startswith("§e")
        expected.add((key,line.startswith("§e")))
    assert zh["beloong.prologue.n22.line18"] == "【序章 龙宫化龙 完】" and en["beloong.prologue.n22.line18"]
    assert en["beloong.prologue.n22.line14"].count("\n") == 1
    actual = [v for v in spoken if re.match(r"beloong[.]prologue[.]n(18|19|2[012])[.]", v[0])]
    assert len(actual) == len(expected) == 67 and set(actual) == expected, set(actual) ^ expected
    for part, seq in (("alarm",range(1,4)), ("epilogue",range(14,19))):
        timeline = load(assets / f"opening/{part}.json")
        assert timeline["prompt"] == ""
        assert [row["key"] for row in timeline["captions"]] == [f"beloong.prologue.n22.line{i:02d}" for i in seq]
        assert all(row["start"] + row["fadeIn"] <= timeline["promptAt"] for row in timeline["captions"])
        if part == "epilogue":
            pages = timeline["captions"]
            for current, following in zip(pages[:3], pages[1:4]):
                assert current["start"] + current["fadeIn"] <= current["end"] - current["fadeOut"]
                assert current["fadeOut"] > 0 and current["end"] <= following["start"]
            last, marker = pages[3:]
            assert last["end"] == marker["end"] == 0
            assert last["start"] + last["fadeIn"] < marker["start"]
            assert marker["centerY"] == .72 and 0 < marker["scale"] < last["scale"]
    if release_revision:
        verify_release_quests(instance,release_revision)
    else:
        verify_quests(before,instance / "config/ftbquests/quests")
    with ZipFile(jar) as release:
        for name in ("PrologueExit","FinalePayload","FinalePayload$AlarmRead","FinalePayload$EpilogueClosed",
                     "GolemTrial","TrialSummon"):
            assert "com/zonlong/beloong/npcstory/"+name+".class" in release.namelist()
        assert "com/zonlong/beloong/npcstory/FinalePayload$Read.class" not in release.namelist()
        assert not any("prologuelab" in name.lower() for name in release.namelist())
    print("FINALE_PASS 56 stages, 67 lines/options, 8 captions, FTB chapter verified", release_revision or "historical delta")


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    for arg in ("instance","jar"):
        parser.add_argument("--"+arg, required=True, type=Path)
    baseline = parser.add_mutually_exclusive_group(required=True)
    baseline.add_argument("--quests-before", type=Path, help="Original pre-finale quest directory")
    baseline.add_argument("--quests-release", help="Pinned pack commit for a Core-only change")
    args = parser.parse_args()
    verify(args.instance,args.jar,args.quests_before,args.quests_release)
