package star;

import com.google.gson.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.regex.Pattern;
import java.util.zip.*;
import static star.Table.*;
import static star.Catalog.*;

/** A client-only index. ZIP members are never extracted, and no scripts or remote links in the data are followed. */
final class SourceBook {
    static final String RELEASE="https://github.com/TheGiddyLimit/plutonium-next/releases/download/v2.20.7/plutonium-foundry13.zip";
    static final String DIGEST="36054d74063b06f453d37a7def5bd17721877a56f7a7ecad9641f41f0503ef05";
    static final int M=1024*1024,MAX=25000;
    static final Map<String,String> TYPES5=new LinkedHashMap<>();
    static {
        String[] keys={"spell","class","subclass","race","subrace","background","feat","item","baseitem","classFeature","subclassFeature","optionalfeature","monster","reward","action","charoption","psionic","language","itemMastery"};
        String[] labels={"法術","職業","子職","種族","亞種","背景","專長","物品","裝備","職業特性","子職特性","可選特性","怪物","獎勵","動作","角色選項","靈能","語言","武器精通"};
        for(int i=0;i<keys.length;i++)TYPES5.put(keys[i],labels[i]);
    }
    static final Pattern MEMBER=Pattern.compile("(?:(?:[^/]+/)*data/)?(?:(?:spells/)?spells-[^/]+|(?:bestiary/)?bestiary-[^/]+|(?:class/)?class-[^/]+|items|items-base|feats|backgrounds|optionalfeatures|races|rewards|actions|charcreationoptions|languages|psionics)\\.json");
    record Row(String kind,String name,String book,String suffix,String search,JsonObject json){
        String label(){return TYPES5.get(kind)+" · "+name+suffix+"  ["+book+"]";}
        String source(){return book+(json.has("page")?" p."+shortText(str(json,"page",""),12):"");}
    }
    final List<Row> rows=new ArrayList<>();
    final Set<String> hashes=new HashSet<>();
    int skipped,duplicates;
    long bytes;
    static boolean supported(JsonObject obj){
        return TYPES5.keySet().stream().anyMatch(k->obj.has(k)&&obj.get(k).isJsonArray());
    }
    void add(String kind,JsonObject o){
        String name=shortText(str(o,"name",""),120),book=shortText(str(o,"source","自訂"),32);
        if(!TYPES5.containsKey(kind)||name.isBlank()||o.has("_copy")||o.has("_versionsOnly")){skipped++;return;}
        String key=kind+":"+hash(o);
        if(!hashes.add(key)){duplicates++;return;}
        bytes+=o.toString().getBytes(StandardCharsets.UTF_8).length+kind.length()+2;
        check(rows.size()<MAX&&bytes<64L*M,"資料庫超過 25,000 筆或 64 MiB");
        String suffix="";
        for(String k:List.of("className","subclassShortName","raceName"))if(o.has(k))suffix+=" · "+shortText(str(o,k,""),48);
        if(o.has("level"))suffix+=" · "+num(o,"level",0)+(kind.equals("spell")?"環":"級");
        String search=(name+" "+kind+" "+TYPES5.get(kind)+" "+book+suffix+" "+shortText(str(o,"classSource",""),32)).toLowerCase(Locale.ROOT);
        rows.add(new Row(kind,name,book,suffix,search,o));
    }
    void parse(JsonObject root){
        for(String kind:TYPES5.keySet())if(root.has(kind)&&root.get(kind).isJsonArray()){
            for(var r:root.getAsJsonArray(kind))if(r.isJsonObject())add(kind,r.getAsJsonObject());else skipped++;
        }
    }
    static void bounded(JsonElement e,int depth){
        check(depth<=48,"JSON 結構過深");
        if(e.isJsonObject())for(var p:e.getAsJsonObject().entrySet())bounded(p.getValue(),depth+1);
        if(e.isJsonArray())for(var p:e.getAsJsonArray())bounded(p,depth+1);
    }
    static JsonObject readJson(byte[] raw){
        var json=JsonParser.parseString(new String(raw,StandardCharsets.UTF_8));
        bounded(json,0);return json.getAsJsonObject();
    }
    static SourceBook read(Path file)throws IOException{
        check(Files.isRegularFile(file)&&Files.size(file)<=128L*M,"需為 128 MiB 內的 ZIP 或 JSON");
        SourceBook out=new SourceBook();
        if(file.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".json")){
            check(Files.size(file)<=12L*M,"單一 JSON 上限 12 MiB");
            out.parse(readJson(Files.readAllBytes(file)));
        }else try(ZipFile z=new ZipFile(file.toFile())){
            check(z.size()<=12000,"ZIP 檔案數過多");
            long total=0;int count=0;
            for(var it=z.entries();it.hasMoreElements();){
                var e=it.nextElement();String k=e.getName();
                if(e.isDirectory()||k.length()>220||k.contains("..")||k.contains("\\")||k.startsWith("/")||!MEMBER.matcher(k).matches())continue;
                check(++count<=1500&&e.getSize()>=0&&e.getSize()<=12L*M,"資料過大");
                try(var in=z.getInputStream(e)){
                    var raw=in.readNBytes(12*M+1);
                    check(raw.length==e.getSize()&&(total+=raw.length)<=64L*M,"ZIP 內容超過上限");
                    out.parse(readJson(raw));
                }
            }
        }
        check(!out.rows.isEmpty(),"找不到完整的 5etools 資料，請選 Plutonium 發行 ZIP 或含資料陣列的 JSON");
        return out;
    }
    static SourceBook unpack(Ranges.Part part,byte[] raw)throws Exception{
        check(raw.length==part.length()&&part.hash().equals(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(raw))),"片段校驗失敗，未修改書庫");
        var out=new SourceBook();
        try(var in=new ZipInputStream(new ByteArrayInputStream(raw))){
            ZipEntry e;long total=0;
            while((e=in.getNextEntry())!=null){
                check(MEMBER.matcher(e.getName()).matches(),"索引與上游版本不符");
                byte[] b=in.readNBytes(12*M+1);
                check(b.length<=12*M&&(total+=b.length)<=64*M,"資料過大");
                out.parse(readJson(b));
            }
        }
        check(!out.rows.isEmpty(),"分類沒有可使用項目");return out;
    }
    static SourceBook fetch(Ranges.Part part)throws Exception{
        URI url=URI.create(RELEASE);
        for(int tries=0;tries<4;tries++){
            check("https".equals(url.getScheme())&&Set.of("github.com","release-assets.githubusercontent.com","objects.githubusercontent.com").contains(url.getHost()),"下載位置已變更，請改用本機 ZIP");
            var c=(HttpURLConnection)url.toURL().openConnection();
            c.setInstanceFollowRedirects(false);c.setConnectTimeout(15000);c.setReadTimeout(45000);
            c.setRequestProperty("Range",part.header());c.setRequestProperty("Accept-Encoding","identity");
            try{
                int code=c.getResponseCode();
                if(code/100==3){url=url.resolve(c.getHeaderField("Location"));continue;}
                check(code==206&&("bytes "+part.start()+"-"+part.end()+"/33215143").equals(c.getHeaderField("Content-Range")),"無法分段下載 ("+code+")，可改拖入 ZIP");
                try(var in=c.getInputStream()){return unpack(part,in.readNBytes(part.length()+1));}
            }finally{c.disconnect();}
        }
        throw new IOException("redirect");
    }
    SourceBook merge(SourceBook next){
        var result=new SourceBook();result.rows.addAll(rows);result.hashes.addAll(hashes);result.bytes=bytes;
        result.skipped=next.skipped;result.duplicates=next.duplicates;
        for(Row row:next.rows)result.add(row.kind,row.json);
        return result;
    }
    void save(Path dest)throws IOException{
        Files.createDirectories(dest.getParent());
        Path temp=Files.createTempFile(dest.getParent(),"index-",".gz");
        try{
            try(var out=new DataOutputStream(new BufferedOutputStream(new GZIPOutputStream(Files.newOutputStream(temp))))){
                out.writeInt(rows.size());
                for(var r:rows){
                    out.writeUTF(r.kind);
                    byte[] b=r.json.toString().getBytes(StandardCharsets.UTF_8);out.writeInt(b.length);out.write(b);
                }
            }
            try{Files.move(temp,dest,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);}
            catch(AtomicMoveNotSupportedException ex){Files.move(temp,dest,StandardCopyOption.REPLACE_EXISTING);}
        }finally{Files.deleteIfExists(temp);}
    }
    static SourceBook load(Path dest)throws IOException{
        var book=new SourceBook();if(!Files.exists(dest))return book;
        try(var in=new DataInputStream(new BufferedInputStream(new GZIPInputStream(Files.newInputStream(dest))))){
            int count=in.readInt();check(count>=0&&count<=MAX,"索引損毀");
            long total=0;
            for(int i=0;i<count;i++){
                String kind=in.readUTF();int len=in.readInt();
                check(len>0&&len<=12*M&&(total+=len)<=64L*M&&TYPES5.containsKey(kind),"索引損毀");
                byte[] raw=new byte[len];in.readFully(raw);
                book.add(kind,readJson(raw));
            }
        }return book;
    }
    List<Row> find(String group,String query){
        String[] terms=query.strip().toLowerCase(Locale.ROOT).split("\\s+");
        return rows.stream().filter(r->(group.isEmpty()||group.equals(r.kind))&&Arrays.stream(terms).allMatch(r.search::contains)).toList();
    }
}
