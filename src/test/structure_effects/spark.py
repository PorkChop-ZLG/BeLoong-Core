"""Read local 1.10.124 SparkSamplerProtos data. Never upload captured metadata."""
import collections
import gzip
import struct
import sys
from pathlib import Path

def number(stream):
    n = 0
    for shift in range(0, 70, 7):
        v = next(stream)
        n |= (v & 127) << shift
        if v < 128:
            return n
    raise ValueError('bad field')

def message(buf):
    stream = iter(buf)
    values = collections.defaultdict(list)
    while True:
        try:
            tag = number(stream)
        except StopIteration:
            return values
        kind = tag & 7
        if kind == 0:
            value = number(stream)
        else:
            length = number(stream) if kind == 2 else {1:8,5:4}[kind]
            value = bytes(next(stream) for _ in range(length))
        values[tag >> 3].append(value)

def duration(blocks):
    return sum(v for block in blocks for v, in struct.iter_unpack('<d',block))

for arg in sys.argv[1:]:
    raw = Path(arg).read_bytes()
    if raw[:2] == b'\x1f\x8b':
        raw = gzip.decompress(raw)
    for data in message(raw)[2]:
        thread = message(data)
        print(Path(arg).name, thread[1][0], duration(thread[4]))
        counts = collections.Counter()
        for child in thread[3]:
            node = message(child)
            name = node[3][0].decode() + '.' + node[4][0].decode()
            if any(s in name for s in ('beloong.structure.', 'lab.Probe.profile','VisibilityRing.curioTick')):
                counts[name] += duration(node[8])
        for name, ms in counts.most_common(25):
            print(f'{name},{ms:g}')
