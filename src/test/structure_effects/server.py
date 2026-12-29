"""Isolated Windows NeoForge test server. Run from the Core repository root."""
import sys,pathlib,shutil,time,subprocess,hashlib
P=pathlib.Path
root=P('build/structure-lab').resolve()
src=P(sys.argv[1]).resolve()
group=sys.argv[2]
job=root/group
game=job/'server'
mode=sys.argv[3]
if not group.isalnum() or group[0] not in 'ABV' or mode not in ('count','time'):raise ValueError(group)
if not game.exists():
    game.mkdir(parents=True)
    for folder in ['libraries','config','kubejs','ldlib2','template']:
        shutil.copytree((root/'frozen'/folder if (root/'frozen').exists() else src/folder),game/folder)
    shutil.copy2(src/'eula.txt',game/'eula.txt')
    shutil.copytree(root/'frozen/mods' if (root/'frozen').exists() else src/'mods',game/'mods')
    if group[0]!='V':
        mod,=(game/'mods').glob('*frostfire_dragon-*.jar')
        ff=P(sys.argv[4])
        assert hashlib.sha256(ff.read_bytes()).hexdigest()=='48680bb3168ad5794dd295281d6aa09a0073eb6af656ae23912d0a2c8b34d419'
        shutil.copyfile(ff,mod)
        if mod.name != ff.name:
            mod.rename(game/'mods'/ff.name)
    if len(sys.argv)>5:
        seed=sys.argv[5]
        if not seed.isalnum() or seed==group: raise ValueError(seed)
        shutil.copytree(root/seed/'server/world',game/'world')
    (game/'server.properties').write_text('server-ip=127.0.0.1\nserver-port=0\nlevel-seed=1412712\nlevel-type=flat\nspawn-protection=0\nenable-rcon=false\nenable-query=false\nview-distance=4\nsimulation-distance=4\nmax-tick-time=180000\n',encoding='ascii')
core,=(game/'mods').glob('beloong-*.jar')
shutil.copyfile(root/('B' if group.startswith('B') else 'A')/'core.jar',core)
idx=len(list(job.glob('console*.log')))
with (job/f'console{idx}.log').open('wb') as out:
    proc=subprocess.Popen(['java','-Xms1G','-Xmx5G','-XX:ActiveProcessorCount=6','-XX:+UseG1GC',f'-Xlog:gc:file=../gc{idx}.log','--add-exports','java.base/jdk.internal.org.objectweb.asm=ALL-UNNAMED','-javaagent:../../agent.jar='+mode,'@libraries/net/neoforged/neoforge/21.1.268/win_args.txt','nogui'],cwd=game,stdin=subprocess.PIPE,stdout=out,stderr=subprocess.STDOUT)
    cmd=job/'command'
    start=time.monotonic()
    while proc.poll() is None:
        time.sleep(.25)
        if cmd.exists() or time.monotonic()-start>3600:
            line=cmd.read_text(encoding='utf-8-sig').strip() if cmd.exists() else 'stop'
            cmd.unlink(missing_ok=True)
            proc.stdin.write((line+'\n').encode('ascii'))
            proc.stdin.flush()
            if line=='stop': break
    sys.exit(proc.wait(timeout=150))
