"""MCVTT build. Python 3.10+, Java 21 JDK. Run python build.py [--test-only]."""
import concurrent.futures, hashlib, json, os, pathlib, shutil, subprocess, sys, zipfile
P=pathlib.Path
os.chdir(P(__file__).resolve().parent)
cache=P('build/deps')
cache.mkdir(parents=True,exist_ok=True)
deps=json.loads(P('dependencies.json').read_text())
testonly='--test-only' in sys.argv
def get(name):
    url,sha=deps[name]
    path=cache/name
    path.parent.mkdir(parents=True,exist_ok=True)
    if not path.is_file() or hashlib.sha256(path.read_bytes()).hexdigest()!=sha:
        print('Download',name,flush=True)
        subprocess.run(['curl','-fsSL','--retry','3','--max-time','180',url,'-o',str(path)],check=True)
        if hashlib.sha256(path.read_bytes()).hexdigest()!=sha:
            raise ValueError('Checksum mismatch: '+name)
    return path
def java(*args):
    subprocess.run(['java',*map(str,args)],check=True)
def compile_java(folder,cp,src):
    if folder.exists():shutil.rmtree(folder)
    folder.mkdir(parents=True)
    java('-m','jdk.compiler/com.sun.tools.javac.Main','-proc:none','-source','21','-target','21','-encoding','UTF-8','-cp',os.pathsep.join(map(str,cp)),'-d',folder,*src)
def archive(path,entries):
    with zipfile.ZipFile(path,'w',compression=zipfile.ZIP_DEFLATED) as z:
        for name,content in sorted(entries.items()):
            h=zipfile.ZipInfo(name,(2025,1,1,0,0,0))
            z.writestr(h,content,compress_type=zipfile.ZIP_DEFLATED)
def package():
    v=json.loads(P('resources/fabric.mod.json').read_text(encoding='utf8'))['version']
    release=P('dist');release.mkdir(exist_ok=True)
    name='MCVTT-'+v
    for jar,label in [('inter','inter'),('yarn','yarn')]:
        with zipfile.ZipFile(cache/(jar+'.jar')) as z:(cache/(label+'.tiny')).write_bytes(z.read('mappings/mappings.tiny'))
    def remap(src,dst,mapping,fr,to,cp=()):
        tmp=dst.with_suffix('.tmp.jar')
        if tmp.exists():tmp.unlink()
        java('-Xmx2G','-jar',cache/'remap.jar',src,tmp,cache/(mapping+'.tiny'),fr,to,*cp,*(['--ignoreConflicts'] if to!='intermediary' or fr=='official' else []))
        tmp.replace(dst)
    inter=cache/'intermediary.jar';named=cache/'named.jar'
    if not inter.exists():remap(cache/'client.jar',inter,'inter','official','intermediary')
    if not named.exists():remap(inter,named,'yarn','intermediary','named')
    modules=[]
    with zipfile.ZipFile(cache/'api.jar') as z:
        for base in ['api-base','key-binding-api-v1','lifecycle-events-v1','entity-events-v1','networking-api-v1','rendering-v1','events-interaction-v0','screen-api-v1','item-group-api-v1']:
            entry='META-INF/jars/fabric-'+base+'-0.116.1.jar'
            f=cache/('mapped-'+base+'.jar');modules.append(f)
            if not f.exists():
                orig=cache/P(entry).name;orig.write_bytes(z.read(entry))
                remap(orig,f,'yarn','intermediary','named',[inter])
    cls=P('build/classes')
    compile_java(cls,[named,cache/'mixin.jar',cache/'fabric.jar',*sorted((cache/'lib').glob('*.jar')),*modules],sorted(P('src').rglob('*.java')))
    temp=P('build/dev.jar')
    archive(temp,{f.relative_to(d).as_posix():f.read_bytes() for d in (cls,P('resources')) for f in d.rglob('*') if f.is_file()})
    prod=release/(name+'.jar')
    remap(temp,prod,'yarn','named','intermediary',[named,*modules])
    with zipfile.ZipFile(prod) as z:
        assert z.testzip()==None and 'star/Client.class' in z.namelist() and 'star/Host.class' in z.namelist()
        fixed={k:z.read(k) for k in z.namelist() if not k.endswith('/')}
    archive(prod,fixed)
    api=(cache/'api.jar').read_bytes()
    index={'formatVersion':1,'game':'minecraft','versionId':v,'name':'MCVTT '+v,
        'summary':'Traditional Chinese tabletop roleplaying with turn tracking and spell templates.',
        'dependencies':{'minecraft':'1.21.1','fabric-loader':'0.16.14'},
        'files':[{'path':'mods/fabric-api-0.116.1+1.21.1.jar','hashes':{'sha1':hashlib.sha1(api).hexdigest(),'sha512':hashlib.sha512(api).hexdigest()},
        'downloads':['https://cdn.modrinth.com/data/P7dR8mSH/versions/vtBTVr1F/fabric-api-0.116.1%2B1.21.1.jar'],
        'fileSize':len(api),'env':{'client':'required','server':'required'}}]}
    pack={'modrinth.index.json':json.dumps(index,indent=2),'overrides/mods/'+prod.name:prod.read_bytes()}
    for f in P('examples').glob('*.json'):pack['overrides/startable/examples/'+f.name]=f.read_bytes()
    for guide in ('README.md','IMPORT.md','FROST.md','PLAYER.md','DM.md','CARDS.md','DICE.md'):
        pack['overrides/startable/'+guide]=P(guide).read_bytes()
    archive(release/(name+'.mrpack'),pack)
    print('Built',prod,hashlib.sha256(prod.read_bytes()).hexdigest())
if __name__=='__main__':
    with concurrent.futures.ThreadPoolExecutor(6) as pool:
        list(pool.map(get,[k for k in deps if not testonly or '/gson-' in k or '/joml-' in k]))
    out=P('build/test')
    gson=next((cache/'lib').glob('gson-*.jar'))
    joml=next((cache/'lib').glob('joml-*.jar'))
    compile_java(out,[gson,joml],[P('src/star/Summons.java'),P('src/star/Profession.java'),P('src/star/ActionForm.java'),P('src/star/Opportunity.java'),P('src/star/Intent.java'),P('src/star/Fights.java'),P('src/star/Zones.java'),P('src/star/MonsterStyle.java'),P('src/star/Route.java'),P('src/star/Party.java'),P('src/star/Adventure.java'),P('src/star/ChatRoute.java'),P('src/star/Casting.java'),P('src/star/Formula.java'),P('src/star/Tumble.java'),P('src/star/Table.java'),P('src/star/Artwork.java'),P('src/star/Catalog.java'),P('src/star/SourceBook.java'),P('src/star/Ranges.java'),P('src/star/CharBuilder.java'),P('src/star/Frost.java'),P('src/star/Terrain.java'),P('src/star/Journal.java'),P('src/star/Delta.java'),P('src/star/Storage.java'),*sorted(P('test').rglob('*.java'))])
    java('-ea','-cp',os.pathsep.join(map(str,[gson,joml,out])),'star.Verify')
    if not testonly:package()
