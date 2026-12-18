"""Run after build.py to create an independent, ready-to-import Prism instance."""
from build import P,archive,hashlib,subprocess,json,zipfile
import io
v=json.loads(P('resources/fabric.mod.json').read_text())['version']
base='MCVTT-'+v
entries={}
name=base+'-Prism-JEI'
cfg="[General]\nConfigVersion=1.2\nInstanceType=OneSix\nname=MCVTT "+v+" - JEI\niconKey=default\nOverrideCommands=false\nOverrideJava=false\nOverrideMemory=false\n"
components=[{'uid':'net.minecraft','version':'1.21.1','important':True},
            {'uid':'net.fabricmc.intermediary','version':'1.21.1','dependencyOnly':True},
            {'uid':'net.fabricmc.fabric-loader','version':'0.16.14'}]
entries['instance.cfg']=cfg.encode()
entries['mmc-pack.json']=json.dumps({'formatVersion':1,'components':components},indent=2).encode()
# No custom commands, worlds, account data or absolute Java paths.
entries['.minecraft/options.txt']=b'version:3955\nlang:zh_tw\nguiScale:2\nrenderDistance:10\nsimulationDistance:6\n'
root='.minecraft/startable/'
for guide in ['README.md','TESTING.md','CARDS.md','FROST.md','PLAYER.md','DM.md','DICE.md','IMPORT.md','prism-lock.json']:
 entries[root+guide]=P(guide).read_bytes()
for path in P('examples').glob('*.json'):entries[root+path.as_posix()]=path.read_bytes()
for f in json.loads(P('prism-lock.json').read_text()):
 path=P('build',f['name'])
 if not path.exists():subprocess.run(['curl','-fsSL','--retry','2','--max-time','90',f['url'],'-o',str(path)],check=True)
 raw=path.read_bytes()
 assert hashlib.sha512(raw).hexdigest()==f['sha512']
 entries['.minecraft/mods/'+f['name']]=raw
entries['.minecraft/mods/'+base+'.jar']=P('dist',base+'.jar').read_bytes()
out=P('dist',name+'.zip')
archive(out,entries)
with zipfile.ZipFile(out) as z:
 assert z.testzip() is None and not any('smoke' in k.lower() for k in z.namelist())
 assert json.loads(z.read('mmc-pack.json'))['components']==components
 mods={}
 for k in z.namelist():
  if k.endswith('.jar'):
   with zipfile.ZipFile(io.BytesIO(z.read(k))) as jar:
    assert jar.testzip() is None
    data=json.loads(jar.read('fabric.mod.json'))
    mods[data['id']]=data['version']
 assert set(mods)=={'startable','jei','mezz_config','fabric-api'} and mods['startable']==v
 print(mods,out,out.stat().st_size)
