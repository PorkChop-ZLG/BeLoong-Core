"""Summarize complete independent AB pairs from pairs.py. Times are nanoseconds."""
import csv
import json
import statistics as st
import sys
from pathlib import Path

root = Path('build/structure-lab')
pairs = int(sys.argv[1]) if len(sys.argv) > 1 else 5
samples = {}
for side in 'AB':
    for i in range(1, pairs + 1):
        job = root / f'{side}B{i}'
        log = (job / 'console0.log').read_text(encoding='utf-8', errors='replace')
        lines = [line.split('STRUCT ')[-1].strip().split(',')
                 for line in log.splitlines() if 'STRUCT ' in line]
        for mode, expected in [('bench', 18), ('frames', 16)]:
            assert [f'END {mode} failures=[]'] in lines, job
            seen = set()
            for row in (job / (mode + '.csv')).read_text().splitlines():
                name, size, place, src, values = row.split(',', 4)
                key = (name, int(size), place, src)
                assert key not in seen
                seen.add(key)
                x = sorted(json.loads(values))
                assert len(x) == 3600 and x[0] >= 0
                prefix = [name, size, place] + ([src] if mode == 'bench' else [])
                meta, = [line for line in lines if line[:len(prefix)] == prefix]
                assert int(meta[4 if mode == 'bench' else (3 if src == 'full' else 6)]) == (
                    int(st.mean(x)) if mode == 'bench' else x[1799])
                samples[side, i, key] = dict(
                    mean=round(st.mean(x), 3), p50=x[1799], p95=x[3419], p99=x[3563],
                    peak=x[-1], over50ms=sum(v>50_000_000 for v in x),
                    bytes=int(meta[-2]) if mode=='bench' else None, packets=int(meta[-1]))
            assert len(seen) == expected

with (root / 'measurements.csv').open('w', newline='') as f:
    w = csv.writer(f)
    w.writerow(['side','pair','mode','players','scenario','source',*next(iter(samples.values()))])
    for (side, i, key), metrics in samples.items():
        w.writerow([side, i, *key, *metrics.values()])

def stats(side, key, field):
    return [samples[side, i, key][field] for i in range(1, pairs + 1)]

def diff(a, b):
    return [x-y for x,y in zip(a,b,strict=True)]

def comparison(a, b):
    return [round(st.median(v), 3) for v in (a,b,diff(a,b))] + [sum(y>x for x,y in zip(a,b))]

with (root / 'comparisons.csv').open('w', newline='') as f:
    w = csv.writer(f)
    w.writerow(['mode','players','scenario','source','field','A','B','paired_A-B','B_larger','pair_deltas'])
    for _, i, key in samples:
        if i != 1 or _ != 'A':
            continue
        for field in samples['A',1,key]:
            a,b = [stats(side,key,field) for side in 'AB']
            if a[0] is None:
                continue
            w.writerow([*key, field, *comparison(a,b), diff(a,b)])
            if key[0]=='frame' and key[3]=='work' and key[2] in ('1','3') and field=='mean':
                base = (*key[:2], str(int(key[2])-1), 'work')
                a,b = [diff(stats(side,key,field), stats(side,base,field)) for side in 'AB']
                w.writerow([*key, 'increment', *comparison(a,b), diff(a,b)])
