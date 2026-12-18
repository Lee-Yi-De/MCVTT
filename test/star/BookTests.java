package star;
import static star.Table.*;
import static star.Verify.*;
import java.util.*;
import java.util.zip.*;
import java.nio.file.*;
class BookTests extends CampaignTest{
    void run()throws Exception{
        var file=Path.of("examples/sky-sample.json");var b=SourceBook.read(file);
        ok(b.rows.size()==5&&b.find("spell","StarTable 2環").size()==1,"search source, type and level");
        var x=b.merge(b);ok(x.rows.size()==5&&x.duplicates==5,"repeat source merge is idempotent");
        var cache=Files.createTempFile("star-cache",".bin");var z=Files.createTempFile("star-fixture",".zip");
        try{
            b.save(cache);ok(b.hashes.equals(SourceBook.load(cache).hashes),"offline reload of compressed index");
            try(var out=new ZipOutputStream(Files.newOutputStream(z))){
                for(String key:List.of("plutonium/data/spells/spells-test.json","plutonium/scripts/main.js","../data/items.json","plutonium/data/book/book-a.json")){
                    out.putNextEntry(new ZipEntry(key));out.write(key.contains("spells-")?Files.readAllBytes(file):new byte[]{0,1});out.closeEntry();
                }
            }
            ok(SourceBook.read(z).hashes.equals(b.hashes),"ZIP ignores scripts, traversals and books");
        }finally{Files.deleteIfExists(cache);Files.deleteIfExists(z);}
        try{SourceBook.unpack(Ranges.PARTS[0],new byte[Ranges.PARTS[0].length()]);throw new AssertionError("digest");}
        catch(IllegalArgumentException expected){ok(true,"wrong digest blocked before ZIP parsing");}
        CharBuilder d=new CharBuilder();d.configure("5 10 14 14 16 12 8");
        for(var r:b.rows)d.toggle(r);
        d.name="月舟";Actor pc=d.build();
        ok(pc.max==38&&pc.ac==12&&pc.stature==-1&&pc.speed==5,"new PC hit die, unarmored AC and race");
        ok(pc.cap[3]==2&&pc.saves[3]==6&&pc.skills[4]==6&&pc.skills[12]==4,"class slots and saves, background skills");
        var f=pc.actions.stream().filter(a->a.kind==1).findFirst().orElseThrow();
        ok(f.shape==2&&f.size==4&&f.save==2&&f.dc==14&&f.slot==2&&f.type==2&&f.dice.equals("4d6"),"cone values from imported entries and PC");
        ok(pc.actions.stream().anyMatch(a->a.kind==5&&a.note.contains("晴夜")),"manual fallback keeps note");
        fails(()->d.configure("2 1 0 10 11 11 15"),"invalid ability rejected");
        ok(d.level==5,"invalid edit leaves draft unchanged");
        var source=G.toJson(pc);
        fails(()->t.apply(user("a"),c("myImport","",0,source,"",0,0)),"player cannot bypass DM by direct import");
        t.apply(user("a"),c("submit","",0,source,"",0,0));
        t.apply(user("dm"),c("approve","",0,"",t.inbox.get("a").key(),0,0));
        hero=t.actors.keySet().iterator().next();
        ok(hero().owner.equals("a")&&hero().name.equals("月舟"),"approved PC belongs to submitter");
        String action=G.toJson(f);
        fails(()->t.apply(user("b"),c("requestAction",hero,0,action,"",0,0)),"stranger cannot upgrade a PC");
        t.apply(user("a"),c("requestAction",hero,0,action,"",0,0));
        ok(see("b").inbox.isEmpty()&&see("dm").inbox.getFirst().addition(),"private DM action queue");
        t=Storage.parse(G.toJson(t));var ticket=t.inbox.get("a").key();int count=hero().actions.size();
        fails(()->t.apply(user("a"),c("approve","",0,"",ticket,0,0)),"no self approval");
        hero().owner="b";
        fails(()->t.apply(user("dm"),c("approve","",0,"",ticket,0,0)),"check permission again after transfer");
        hero().owner="a";hero().hp=4;hero().slots[1]=0;
        t.apply(user("dm"),c("approve","",0,"",ticket,0,0));
        ok(hero().actions.size()==count+1&&t.actors.size()==1&&hero().hp==4&&hero().slots[1]==0,"approval appends one action without resetting resources");
        fails(()->t.apply(user("dm"),c("approve","",0,"",ticket,0,0)),"no duplicate approval");
        var list=new ArrayList<Catalog.Card>();Catalog.parse(com.google.gson.JsonParser.parseString(Files.readString(Path.of("examples/foundry-fixture.json"))),list);
        var base=G.fromJson(list.getFirst().data(),Actor.class);base.npc=false;
        d.setBase(base);d.toggle(b.rows.getFirst());Actor extended=d.build();
        ok(extended.actions.size()==base.actions.size()+1&&extended.hp==base.hp&&extended.ac==base.ac&&Arrays.equals(extended.cap,base.cap),"Foundry template + book keeps original stats");
    }
}
