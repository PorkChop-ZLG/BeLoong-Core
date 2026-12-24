"""Read-only ViScriptShop v7 and advancement checks, Python 3.11+ and nbtlib.

Run from BeLoong-Core:
python -X utf8 src/test/python/check_shop.py --instance <gameDir> --baseline eba87224
Omit --baseline to check a working copy without its git history.
"""

import argparse
import gzip
import io
import json
from pathlib import Path
import subprocess
import tomllib

import nbtlib as nbt


SHOP = Path("ldlib2/assets/viscript_shop/shop/beloong.shop")
BUY, SELL = "loong_palace_bug", "loong_palace_sell"
COMPLETE = "beloong_prologue_complete"
SELL_SHIELD = "beloong_prologue_sell_shield"
PLANKS = "bb47748e-c28d-46a0-8e75-2d288ed9e6fa"
IRON = "9c75fdef-955d-423b-a285-11b291fc52f9"
SHIELD = "9378804c-e4e4-4e43-a47f-8e56e2321314"
TRADES = {
    PLANKS: (BUY, "minecraft:oak_planks", "buy", 1, -1, 6),
    IRON: (BUY, "minecraft:iron_ingot", "buy", 4, -1, 1),
    SHIELD: (SELL, "minecraft:shield", "sell", 10, 1, 1),
}


def read(path):
    return json.loads(path.read_text(encoding="utf-8-sig"))


def snapshot(instance, baseline, path):
    return subprocess.check_output(["git", "-C", instance, "show",
                                    f"{baseline}:{path.relative_to(instance).as_posix()}"])


def check_access(merchant, flag, message):
    assert merchant["stageRestrictionEnabled"] == nbt.Byte(1)
    assert merchant["flagGroupMode"] == "viscript_shop.data.flag_group.group_mode.or"
    group, = merchant["flagGroups"]
    assert group["mode"] == "viscript_shop.data.flag_group.mode.and"
    assert list(group["flags"]) == [flag]
    assert list(merchant["lockMessages"]) == [message]


def check_shop(instance, baseline):
    path = instance / SHOP
    shop = nbt.load(path)
    assert shop.gzipped and shop["version_num"] == 7
    assert shop["lockedMerchantVisibility"] == "viscript_shop.data.shop.lockedItemVisibility.show_with_lock"
    if baseline:
        raw = gzip.decompress(snapshot(instance, baseline, path))
        original = nbt.File.parse(io.BytesIO(raw))

    changed = count = 0
    found = set()
    for i, category in enumerate(shop["categoryInfos"]):
        cid = str(category["id"])
        if cid in (BUY, SELL):
            assert not category["stageRestrictionEnabled"], cid
        for j, merchant in enumerate(category["merchants"]):
            count += 1
            mid = str(merchant["id"])
            if mid in TRADES:
                expected, item, direction, money, stock, _ = TRADES[mid]
                assert mid not in found and cid == expected, mid
                found.add(mid)
                assert merchant["itemResult"]["item"] == {"id": item, "count": 1}, mid
                assert merchant["tradeType"] == f"viscript_shop.data.merchant.tradeType.{direction}"
                assert merchant["money"] == money and merchant["stock"] == stock
            if cid == BUY and mid in (PLANKS, IRON):
                assert not merchant["stageRestrictionEnabled"] and not merchant["flagGroups"]
                continue
            if cid == BUY:
                check_access(merchant, COMPLETE, "完成序章或跳过新手教程后解锁")
            elif cid == SELL and mid == SHIELD:
                check_access(merchant, SELL_SHIELD, "仅在序章的盾牌出售教学期间开放")
            else:
                continue
            changed += 1
            if baseline:
                # Restore only the three approved fields in memory. The original
                # uncompressed NBT must then match byte-for-byte, including tags.
                old = original["categoryInfos"][i]["merchants"][j]
                assert old["id"] == mid and not old["stageRestrictionEnabled"]
                assert not old["flagGroups"] and not old["lockMessages"]
                for key in ("stageRestrictionEnabled", "flagGroups", "lockMessages"):
                    merchant[key] = old[key]
    assert found == TRADES.keys() and changed > 1
    if baseline:
        out = io.BytesIO()
        shop.write(out)
        assert out.getvalue() == raw, "unrelated shop data changed"
    print(f"Shop v7: {len(shop['categoryInfos'])} categories, {count} entries, "
          f"{changed - 1} prologue locks, 1 tutorial lock, {count - changed} other entries")


def check_rewards(instance, data, baseline):
    for action, xp in [("finish", 10), ("skip", 0)]:
        task = f"{action}_beginner_tutorial"
        path = data / f"advancement/beloong/{task}.json"
        advancement = read(path)
        assert advancement["criteria"][task]["trigger"] == "minecraft:impossible"
        assert advancement["rewards"] == {"experience": xp, "function": "beloong:prologue/unlock_shop"}
        if baseline:
            del advancement["rewards"]["function"]
            assert advancement == json.loads(snapshot(instance, baseline, path))
    unlock = data / "function/prologue/unlock_shop.mcfunction"
    assert unlock.read_text(encoding="utf-8").strip() == f"viscript_shop stage add {COMPLETE}"
    config = tomllib.loads((instance / "config/beloong-server.toml").read_text(encoding="utf-8-sig"))
    refresh, = [v for v in config.values() if isinstance(v, dict) and "reloadShops" in v]
    assert refresh["autoReloadOnWorldLoad"] is True and "beloong" in refresh["reloadShops"]
    assert refresh["resetStocksOnReload"] is False
    print("Both advancement rewards, unlock function and stock-preserving reload settings OK")


def check_tutorials(data):
    for name, mode, goal, ids in [("shop_buy", "strict", "purchase", (PLANKS, IRON)),
                                  ("shop_sell", "guide", "sell", (SHIELD,))]:
        lesson = read(data / f"beloong/tutorial/prologue/{name}.json")
        assert lesson["mode"] == mode and lesson["goal"]["type"] == goal
        assert [(row["category"], row["merchant"], row["count"]) for row in lesson["goal"]["trades"]] == [
            (TRADES[mid][0], mid, TRADES[mid][-1]) for mid in ids]
    print("Tutorial order and sale IDs, directions and quantities OK")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--instance", required=True, type=Path)
    parser.add_argument("--baseline", help="instance git commit before shop migration")
    parser.add_argument("--shop-only", action="store_true", help="check data before installing tutorials")
    args = parser.parse_args()
    folder = args.instance / "kubejs/data/beloong"
    check_shop(args.instance, args.baseline)
    check_rewards(args.instance, folder, args.baseline)
    if not args.shop_only:
        check_tutorials(folder)
