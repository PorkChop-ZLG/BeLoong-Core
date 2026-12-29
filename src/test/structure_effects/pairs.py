"""Run from Core. One pair of independent servers at a time, with disjoint measurement windows."""
import pathlib, sys, subprocess, time
P=pathlib.Path
lab=P('build/structure-lab').resolve()
py=P(__file__).parent
def wait_for(job, marker, limit=300):
    console=job/'console0.log'
    start=time.monotonic()
    while time.monotonic()-start<limit:
        if console.exists():
            txt=console.read_bytes()
            if b'STRUCT ABORT' in txt or b'Failed to start the minecraft server' in txt:break
            if marker.encode() in txt:return
        time.sleep(.5)
    raise RuntimeError(f'{job}: missing {marker}')
for pair in sys.argv[3:]:
    live={}
    try:
        for key in pair.split(','):
            job=lab/key
            if job.exists():raise RuntimeError(f'Use new job id: {key}')
            live[job]=subprocess.Popen([sys.executable,str(py/'server.py'),sys.argv[1],key,'time',sys.argv[2]])
            print(time.ctime(),key,'boot',flush=True)
        for job in live: wait_for(job,'Done (')
        time.sleep(10)
        for job in live:
            for mode in ['bench','frames']:
                (job/'mode').write_text(mode,encoding='ascii')
                (job/'run').touch()
                wait_for(job,'STRUCT END '+mode+' failures=[]')
                print(time.ctime(),job.name,mode,'complete',flush=True)
                time.sleep(2)
    finally:
        for job,proc in live.items():
            if proc.poll() is None and job.is_dir():(job/'command').write_text('stop',encoding='ascii')
        for proc in live.values():proc.wait(timeout=170)
