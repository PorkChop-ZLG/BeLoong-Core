"""Run the isolated functional suite after building the A/B jars and observer."""
import subprocess
import sys
import time
from pathlib import Path

lab = Path('build/structure-lab').resolve()
server = Path(__file__).with_name('server.py')
source, frostfire = sys.argv[1:3]

def run(name, modes, seed=None):
    job = lab / name
    if job.exists():
        raise FileExistsError(job)
    command = [sys.executable, str(server), source, name, 'count', frostfire]
    if seed:
        command.append(seed)
    process = subprocess.Popen(command)
    console = job / 'console0.log'

    def wait(marker):
        until = time.monotonic() + 360
        while time.monotonic() < until and process.poll() is None:
            log = console.read_bytes() if console.exists() else b''
            if b'STRUCT ABORT' in log:
                break
            if marker.encode() in log:
                return log
            time.sleep(.5)
        raise RuntimeError(f'{name}: {marker} missing, see {console}')

    try:
        wait('Done (')
        time.sleep(15)
        for mode in modes:
            (job/'mode').write_text(mode, encoding='ascii')
            (job/'run').touch()
            marker = 'STRUCT END ' + mode + ' failures='
            log = wait(marker)
            line = log.split(marker.encode())[-1].splitlines()[0].decode()
            print(name, mode, line, flush=True)
            if name.startswith('B') and line.strip() != '[]':
                raise AssertionError(f'{name}: {mode}')
            if name.startswith('A') and mode == 'cases':
                if b'cme=true' not in log or b'ring600 scans=1200 lookups=51600' not in log:
                    raise AssertionError('Baseline reproduction missing')
    finally:
        if job.is_dir() and process.poll() is None:
            (job/'command').write_text('stop', encoding='ascii')
        if process.wait(timeout=180):
            raise RuntimeError(f'{name} exited with an error')

run('Bseed', ['seed'])
run('Afinal', ['cases','extra','cold'], 'Bseed')
run('Bfinal', ['cases','extra','edges','cold','scale','stress'], 'Bseed')
