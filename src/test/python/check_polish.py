"""Cross-check the live prologue data, packaged UI, guide bindings and notification entry points."""
import argparse
import json
from pathlib import Path
from zipfile import ZipFile


def load(path):
    return json.loads(path.read_text(encoding="utf-8-sig"))


def verify(instance, jar):
    data = instance / "kubejs/data/beloong"
    root = data / "beloong"
    assets = instance / "kubejs/assets/beloong"
    stages = load(root / "npc_script/prologue.json")["stories"]["beloong:prologue"]["stages"]
    index = {row["id"]: row for row in stages}
    assert len(stages) == len(index) == 56
    limits = [(0,18000,2), (0,20000,3), (0,21000,2), (0,23000,1), (0,23900,2),
              (1,500,1), (1,1500,3), (1,2000,1), (1,3000,3), (1,4000,1),
              (1,6000,1), (1,7000,2), (1,8000,2), (1,9000,3), (1,9500,1),
              (1,10500,1), (1,11700,2), (1,12300,3), (1,12800,3), (1,13500,2),
              (1,15000,3), (2,1500,2), (2,2500,1), (2,3500,2), (2,4500,2),
              (2,5000,1), (2,5500,5)]
    targets = [(day, value) for day, value, count in limits for _ in range(count)]
    assert "environment" not in index["sleep_cg"]
    for row, target in zip((r for r in stages if r["id"] != "sleep_cg"), targets, strict=True):
        time = row["environment"]["time"]
        assert (time["day"], time["value"]) == target, row["id"]
        assert time["rate"] == 4 and not time.get("transition"), row["id"]

    lessons = {f.stem: load(f) for f in (root / "tutorial/prologue").glob("*.json")}
    assert [s["id"] for s in stages if s.get("route_after_flight")] == ["arena"]
    for name in ("flight","glide"):
        first, second = lessons[name]["steps"][:2]
        assert first["keys"] == ["dragonsurvival.keybind.toggle_flight"]
        assert second["keys"] == ["key.jump"] and second["target"] == "takeoff"
    for name, done in (("shop_buy","shop_done"), ("shop_sell","sell_done")):
        steps = lessons[name]["steps"]
        assert [s["target"] for s in steps if s["keys"] == ["key.keyboard.escape"]] == [done]
    assert lessons["wake"]["goal"]["type"] == "treasure_wake"
    growth = lessons["growth"]
    assert growth["timeout"] == 3600 and growth["goal"] == {
        "type":"growth", "advancement":"beloong:beloong/young_dragon"}
    assert (data / "advancement/beloong/young_dragon.json").is_file()
    assert [s["id"] for s in growth["steps"]] == ["growth","growth_rest"]
    nodes = load(root / "npc_script/mo.json")["roles"][0]["nodes"]
    for stage in ("dusk","trial_intro"):
        assert not (data / f"chatbox/dialogues/prologue/{stage}.json").exists()
        assert not index[stage].get("hints") and index[stage]["result"]
        assert nodes[stage]["reply_first"] and not nodes[stage]["pages"]
    direct = [(choice["trial_phase"], choice["next"]) for choice in nodes["start"]["choices"]
              if choice.get("stage") == "golem_trial" and choice["direct"]]
    assert sorted(direct) == [("ready", "trial_ready"), ("retry", "trial_retry")]
    yes, no = nodes["trial_ready"]["choices"]
    assert yes["result"] == index["golem_trial"]["trial"]["ready_result"] == "ready_trial"
    assert no["icon"] == "decline" and not {"next","result","actions"}.intersection(no)
    assert nodes["try_again"]["choices"][0]["result"] == "retry_trial"
    timeline = load(assets / "opening/epilogue.json")
    captions = timeline["captions"]
    assert [c["key"] for c in captions] == [f"beloong.prologue.n22.line{i}" for i in range(14,19)]
    for cur, nxt in zip(captions[:3],captions[1:4]):
        assert cur["start"] + cur["fadeIn"] < cur["end"] - cur["fadeOut"] < cur["end"] <= nxt["start"]
    body, mark = captions[-2:]
    assert body["end"] == mark["end"] == 0 and mark["centerY"] == .72 and mark["scale"] < body["scale"]
    assert body["start"] + body["fadeIn"] < mark["start"]
    assert timeline["promptAt"] >= mark["start"] + mark["fadeIn"] and not timeline["prompt"]

    with ZipFile(jar) as release:
        mixins = json.loads(release.read("beloong.mixins.json"))
        for name in ("ClientAdvancementsMixin","ToastComponentMixin","ToastInstanceAccessor"):
            assert "minecraft." + name in mixins["client"]
            assert f"com/zonlong/beloong/mixin/minecraft/{name}.class" in release.namelist()
        assert not any("prologuelab" in path.lower() for path in release.namelist())
        for locale in ("zh_cn","en_us"):
            lang = json.loads(release.read(f"assets/beloong/lang/{locale}.json"))
            lang.update(load(assets / f"lang/{locale}.json"))
            for key in ("takeoff","flight","shop_done","sell_done","growth"):
                assert lang["beloong.tutorial."+key].count("%s") == 1
            line = lambda ident: lang["beloong.prologue.n22.line"+str(ident)]
            assert line(14).count(chr(10)) == 1 and line(18)
            if locale == "zh_cn":
                assert line(12) == "快跳！" and line(18) == "【序章 龙宫化龙 完】"
                assert line(14).splitlines() == ["母亲、龙宫、龙王、末","预言、龙血、化龙"]
                assert lang[nodes["trial_ready"]["pages"][0]] == "我要召唤铁傀儡了，你准备好了吗？"
                assert [lang[c["text"]].removeprefix("§e") for c in (yes,no)] == ["我准备好了","还没准备好"]
    print("POLISH_PASS 56 stages, 4x clock, adaptive guides, talk, trial, 4 pages, packaged notification hooks")


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--instance", required=True, type=Path)
    parser.add_argument("--jar", required=True, type=Path)
    args = parser.parse_args()
    verify(args.instance, args.jar)
