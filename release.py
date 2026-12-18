from build import P,archive,json,zipfile
import hashlib
v=json.loads(P('resources/fabric.mod.json').read_text(encoding='utf8'))['version']
name='MCVTT-'+v
jar=P('dist',name+'.jar');pack=P('dist',name+'.mrpack')
with zipfile.ZipFile(pack) as z:
    assert z.testzip() is None and z.read('overrides/mods/'+jar.name)==jar.read_bytes()
    assert json.loads(z.read('modrinth.index.json'))['versionId']==v
with zipfile.ZipFile(jar) as z:
    assert z.testzip() is None and json.loads(z.read('fabric.mod.json'))['version']==v
    assert not any(n.startswith(('smoke/','net/minecraft/','net/fabricmc/')) for n in z.namelist())
files=[jar,pack,P('ranges.py'),P('prism.py'),P('prism-lock.json'),*P('.').glob('*.md'),P('dependencies.json'),P('build.py'),P('release.py')]
for folder in ('src','resources','test','examples','qa'):
    files.extend(f for f in P(folder).rglob('*') if f.is_file())
files.extend(P("screenshots").glob(name+"-*.png"))
entries={f.as_posix():f.read_bytes() for f in files}
entries['SHA256SUMS.txt']=''.join(hashlib.sha256(d).hexdigest()+'  '+k+'\n' for k,d in sorted(entries.items()))
dst=P('dist',name+'-project.zip')
archive(dst,entries)
with zipfile.ZipFile(dst) as z:assert z.testzip() is None
print(dst,len(entries),'files OK')
