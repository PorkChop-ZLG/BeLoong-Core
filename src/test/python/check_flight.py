"""Validate P4 assets and template clearances. Run from the core root with Python 3 + nbtlib."""

import argparse
from functools import lru_cache
import io
import json
import math
from pathlib import Path
import struct
import zlib

import nbtlib


def load(path):
    return json.loads(path.read_text(encoding="utf-8-sig"))


class Palace:
    def __init__(self, instance):
        self.regions = instance / 'template/dimensions/beloong/loong_palace/region'

    @lru_cache(None)
    def sections(self, cx, cz):
        path = self.regions / f'r.{cx // 32}.{cz // 32}.mca'
        with path.open('rb') as region:
            region.seek(4 * (cx % 32 + 32 * (cz % 32)))
            offset = int.from_bytes(region.read(3), 'big')
            assert offset, f'Chunk missing {cx}, {cz}'
            region.seek(offset * 4096)
            length, compression = struct.unpack('>IB', region.read(5))
            assert compression == 2, f'Unsupported compression {compression}'
            chunk = nbtlib.File.parse(io.BytesIO(zlib.decompress(region.read(length - 1))))
        return {int(s['Y']): s['block_states'] for s in chunk['sections'] if 'block_states' in s}

    @lru_cache(None)
    def block(self, x, y, z):
        section = self.sections(x // 16, z // 16).get(y // 16)
        if section is None:
            return 'minecraft:air'
        palette = section['palette']
        data = section.get('data')
        index = (y % 16) * 256 + (z % 16) * 16 + x % 16
        bits = max(4, (len(palette) - 1).bit_length())
        word, part = divmod(index, 64 // bits)
        state = 0 if data is None else (int(data[word]) >> (part * bits)) & ((1 << bits) - 1)
        return str(palette[state]['Name'])

    def check_path(self, path):
        for a, b in zip(path, path[1:]):
            length = math.dist(a, b)
            assert 0 < length <= 12.01, (a, b)
            steps = math.ceil(length * 10)
            for i in range(steps + 1):
                x, y, z = (s + (e - s) * i / steps for s, e in zip(a, b))
                for xx in range(math.floor(x - .31), math.floor(x + .31) + 1):
                    for zz in range(math.floor(z - .31), math.floor(z + .31) + 1):
                        for yy in range(math.floor(y), math.floor(y + 1.81) + 1):
                            block = self.block(xx, yy, zz)
                            if yy == 112 and block == 'twilightforest:coronation_carpet':
                                continue
                            assert block in ('minecraft:air', 'minecraft:cave_air'), (a, b, xx, yy, zz, block)


def check_routes(instance):
    template = Palace(instance)
    assert template.block(0, 64, 150) == 'waystones:waystone'
    assert template.block(0, 78, -57) == 'waystones:prismarine_waystone'
    start = [-2.5, 78, -270.5]
    for number in (4, 5, 6):
        route = load(instance / f'kubejs/data/beloong/beloong/npc_route/mo_route_{number}.json')
        assert route['dimension'] == 'beloong:loong_palace'
        assert route['movement'] == ('ground' if number == 5 else 'fly')
        path = route['waypoints']
        assert path and all(len(pos) == 3 and all(map(math.isfinite, pos)) for pos in path)
        if number == 4:
            locs = [path.index(p) for p in [[0,110,-250], [0,110,-205], [0,116,-168], [-1,112,-149]]]
            assert sorted(locs) == locs and locs[-1] == len(path) - 1
        if number == 6:
            assert path[-1] == [-2.5,64,148.5]
            speed = route['flight_speed']
            assert 0 < speed['from'] < speed['until'] < len(path)
            assert speed['multiplier'] == 1.5
            assert path[speed['from'] - 1] == [0,115,-64]
            assert path[speed['until'] - 1] == [0,78,118]
        else:
            assert 'flight_speed' not in route
        template.check_path([start, *path])
        start = path[-1]
        print(f'R{number}: {len(path)} points checked, end {start}')


def check_animations():
    assets = Path('src/main/resources/assets/beloong')
    names = {g['name'] for g in load(assets / 'geo/mo.geo.json')['minecraft:geometry'][0]['bones']}
    clips = load(assets / 'animations/mo.animation.json')['animations']
    assert {'idle', 'walk', 'run', 'sit', 'fly', 'attack'} <= clips.keys()
    for key, seconds in [('glide', 4.0), ('glide_flap', 2.5333)]:
        clip = clips[key]
        bones = clip['bones']
        assert len(bones) == 202 and bones.keys() <= names
        assert 'timeline' not in clip and clip['loop'] and clip['animation_length'] == seconds
        assert bones['Weapen']['scale'] == 0
        for channels in bones.values():
            for track in channels.values():
                if isinstance(track, dict):
                    timestamps = list(map(float, track))
                    assert timestamps == sorted(timestamps) and 0 <= timestamps[0] <= timestamps[-1] <= seconds
                    vectors = track.values()
                else:
                    vectors = [track]
                for vector in vectors:
                    if isinstance(vector, list):
                        assert len(vector) == 3 and all(map(math.isfinite, vector))
                    else:
                        assert math.isfinite(vector)
        print(f'{key}: {len(bones)} tracks match NPC bones')


if __name__ == '__main__':
    parser = argparse.ArgumentParser()
    parser.add_argument('--instance', required=True, type=Path)
    args = parser.parse_args()
    check_animations()
    check_routes(args.instance)
