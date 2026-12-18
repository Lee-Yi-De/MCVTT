"""Rebuild the range table from the pinned upstream archive. Only hashes and offsets ship."""
import zipfile,hashlib,pathlib,sys
p=pathlib.Path(sys.argv[1])
raw=p.read_bytes()
assert hashlib.sha256(raw).hexdigest()=='36054d74063b06f453d37a7def5bd17721877a56f7a7ecad9641f41f0503ef05'
z=zipfile.ZipFile(p)
items=sorted(z.infolist(),key=lambda i:i.header_offset)
out=[]
for label,key in [('法術','spells/spells-'),('職業與子職','class/class-'),('種族','races.json'),('背景','backgrounds.json'),('專長','feats.json'),('物品與裝備','items'),('怪物','bestiary/bestiary-'),('可選特性','optionalfeatures.json'),('動作','actions.json'),('獎勵','rewards.json'),('角色選項','charcreationoptions.json'),('語言','languages.json'),('靈能','psionics.json')]:
 ids=[i for i,j in enumerate(items) if j.filename.startswith('plutonium/data/'+key) and j.filename.endswith('.json')]
 assert ids==list(range(min(ids),max(ids)+1))
 a,b=items[ids[0]].header_offset,items[ids[-1]+1].header_offset
 digest=hashlib.sha256(raw[a:b]).hexdigest()
 out.append(f'        new Part("{label}",{a},{b-a},"{digest}")')
 print(label,len(ids),a,b-1,b-a,digest[:10])
pathlib.Path('src/star/Ranges.java').write_text("""package star;

// Pinned Plutonium v2.20.7 for Foundry 13. Metadata only. Regenerate via ranges.py.
final class Ranges {
    record Part(String label,int start,int length,String hash){
        int end(){return start+length-1;}
        String header(){return "bytes="+start+"-"+end();}
    }
    static final Part[] PARTS={
"""+',\n'.join(out)+'\n    };\n}\n')
