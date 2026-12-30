"""Verify retained server, client and build evidence from the repository root."""
import hashlib
import json
import re
import zipfile
from pathlib import Path

lab = Path("build/essence-lab")


def read(tag, name):
    return (lab / tag / name).read_text(encoding="utf8", errors="replace")


def verify(log, *patterns):
    for pattern in patterns:
        if not re.search(pattern, log):
            raise AssertionError(pattern)


def results(tag):
    text = read(tag, "out.log")
    # Only the last complete probe run is eligible. Keep initial attempts in the raw log.
    batch = text[text.rindex("ESSENCE heart result="):]
    verify(batch, rf"ESSENCE DONE {tag} failures=\[\]", "ESSENCE limit uses=2 count=1")
    if batch.count(" result=") < 20:
        raise AssertionError("incomplete server batch")
    return batch


before = results("before")
after = results("after")
verify(before, r"plain result=PASS delta=0\.69444.*count=0.*known=false",
       r"learn result=PASS delta=0\.69444.*count=0.*known=false",
       r"stack result=SUCCESS delta=0\.69444.*known=true", "fire-plain .*toggle=true count=0")
verify(after, "plain result=CONSUME delta=0.0 uses=0 .*count=1 skill=beloong:execute",
       "learn result=SUCCESS delta=0.0 uses=0 .*count=1 skill=null known=true cd=true sync=1",
       "full .*skill=beloong:execute.*drops=1", "unready result=FAIL .*skill=beloong:execute",
       "cooldown tick=4 count=1 uses=0", "cooldown tick=8 count=1 uses=0", "cooldown tick=10 count=0 uses=1",
       "same element sealed=true other cooldown=false", "fire-plain .*toggle=false count=1")
verify(read("after", "out.log"), "matrix samples=40 unsupported=1 lever=true boat=true",
       "status main=1 beloong:dark_essence off=1 beloong:fire_essence sealed=false known=true growth=120.0 stopped=true",
       "status main=0 minecraft:air off=1 beloong:dark_essence sealed=false known=true growth=120.0")
print("PASS server growth, skill, inventory, cooldown and target interactions")

client = read("client", "latest.log")
client = client[client.rindex("ESSCLIENT name beloong:execute="):]
verify(client, "暗魔源（斩杀） foil=true", "暗魔源（灵愈） foil=true", "empty=暗魔源 foil=false", "anvil=MyName",
       "reload=暗魔源（example:gone）", "暗魔源（斩杀） / 火魔源 .*shift=false learned=false draws=0",
       "暗魔源 / 火魔源 .*shift=true learned=false draws=0", "暗魔源 / 火魔源 .*shift=false learned=false draws=[1-9]",
       "暗魔源（斩杀） / 火魔源 .*desired=130.0 .*draws=[1-9].*target=0.6",
       "暗魔源 / 火魔源 .*learned=true", "空气 / 暗魔源 .*learned=true")
packets = re.findall("ESSCLIENT PACKET ([A-Z_]+)", client)
if packets != ["MAIN_HAND", "MAIN_HAND", "OFF_HAND"]:
    raise AssertionError(packets)
print("PASS client names, HUD draw calls, skill sync and packets", packets)

for side in ("dev", "client"):
    verify(read(side, "debug.log"), "Mixing dragonsurvival.GrowthHUDMixin", "Mixing dragonsurvival.MixinDragonGrowthHandler")
verify(read("after", "debug.log"), "Mixing dragonsurvival.MixinDragonGrowthHandler")
jar = lab / "after/core.jar"
with zipfile.ZipFile(jar) as archive:
    if any(s.startswith(("lab/", "by/dragonsurvivalteam/")) for s in archive.namelist()):
        raise AssertionError("test or dependency classes packaged")
    for path in ("item/effect/EssenceItem", "mixin/dragonsurvival/MixinDragonGrowthHandler", "mixin/dragonsurvival/GrowthHUDMixin"):
        archive.getinfo("com/zonlong/beloong/" + path + ".class")
    for locale in ("zh_cn", "en_us"):
        strings = json.loads(archive.read("assets/beloong/lang/" + locale + ".json"))
        print(locale, strings["item.beloong.essence.sealed_name"])
print("PASS mixins and JAR", hashlib.sha256(jar.read_bytes()).hexdigest())
