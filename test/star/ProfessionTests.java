package star;

import java.util.*;
import com.google.gson.*;
import static star.Table.*;
import static star.Profession.*;
import static star.Verify.ok;
import static star.Verify.fails;

final class ProfessionTests extends CampaignTest {
    static void run(){
        new ProfessionTests().workflow();
        progression();
        builder();
    }
    private void edit(String key,int i,String value){
        t.apply(user("a"),c("inline",hero,i,value,key,0,0));
    }
    private void workflow(){
        t.apply(user("a"),c("hero","",0,"莉莉","",0,0));hero=t.actors.firstEntry().getKey();
        ok(hero().profession.isEmpty()&&hero().level==0,"blank sheet has no assumed class");
        fails(()->t.apply(user("b"),c("inline",hero,0,"A24|wizard:3","profession",0,0)),"other player cannot change class");
        dm("admission");fails(()->edit("profession",0,"A24|wizard:3"),"respect character approval");
        dm("admission");edit("profession",0,"A24|wizard:3");
        ok(hero().level==3&&hero().casting==3&&hero().cap[1]==4&&hero().slots[2]==2,"wizard 3 on an existing blank card");
        ok(see("b").get(hero).profession.isEmpty(),"class choices not leaked in public copy");
        edit("slot",1,"2 4");edit("level",0,"20");
        ok(hero().profession.equals("A24|wizard:20")&&Arrays.equals(hero().cap,new int[]{0,4,3,3,3,3,2,2,1,1})
            &&hero().slots[1]==2&&hero().slots[9]==1,"wizard 3 to 20 retains two first-level expenditures and opens ninth-level slots");
        var read=Storage.parse(G.toJson(t)).actors.get(hero);
        ok(read.profession.equals(hero().profession)&&Arrays.equals(read.slots,hero().slots),"save and reload preserve profession and remaining slots");
        t.apply(user("dm"),c("sheetLevel",hero,3,"5","",0,0));
        ok(hero().level==5&&hero().slots[1]==2&&hero().slots[3]==2&&hero().cap[4]==0,"DM sheet level recalculates single class");
        edit("profession",0,"A24|wizard:3,fighter:2");
        ok(hero().level==5&&hero().cap[2]==2&&hero().slots[1]==2&&hero().cap[3]==0,"fighter multiclass uses wizard slots");
        fails(()->edit("level",0,"8"),"ambiguous multiclass level update refused");
        edit("profession",0,"A24|wizard:3,cleric:2");
        ok(hero().slots[1]==2&&hero().slots[3]==2&&hero().casting==3,"second full caster adds to slots without changing chosen ability");
        edit("slot",2,"1 8");edit("profession",0,"M24|wizard:7,cleric:2");
        ok(hero().cap[2]==8&&hero().slots[2]==1,"manual slot cap and uses survive multiclass change");
        edit("profession",0,"A24|wizard:3");
        ok(hero().cap[2]==2&&hero().slots[2]==0,"downgrade clamps remaining slots to zero");
        edit("slot",2,"1 7");edit("level",0,"10");
        ok(hero().profession.equals("M24|wizard:10")&&hero().cap[2]==7&&hero().slots[2]==1,"manual cap disables subsequent auto progression");
        edit("profession",0,"none:10");edit("level",0,"16");
        ok(hero().level==16&&hero().profession.isEmpty()&&hero().cap[2]==7&&hero().slots[2]==1,"unassigning keeps current slot data");
        String old=G.toJson(hero());
        for(String bad:List.of("A24|wizard:21","A24|wizard:19,ranger:2","A24|wizard:3,wizard:2","M14|fighter:1,knight:3",
            "A24|warlock:4","A24|other:2","A24|unknown:1","A24|fighter:0","A24|trickster:2","A24|wizard:03","A24|wizard:3,","none:21","x".repeat(201)))
            fails(()->edit("profession",0,bad),"reject invalid class data "+bad.substring(0,Math.min(30,bad.length())));
        ok(old.equals(G.toJson(hero())),"invalid proposals never partially apply");
        hero().profession="A24|wizard:16";
        fails(()->Storage.parse(G.toJson(t)),"reject inconsistent auto capacity in storage");
        var legacy=G.fromJson("{\"name\":\"舊卡\",\"level\":3,\"bio\":\"Wizard Lv.3\"}",Actor.class);
        int[] oldCap=legacy.cap.clone();legacy.slots[1]=1;level(legacy,20);
        ok(Arrays.equals(oldCap,legacy.cap)&&legacy.slots[1]==1&&legacy.profession.isEmpty(),"unassigned legacy biography never triggers automatic overwrite");
    }
    private static void progression(){
        for(Job j:List.of(Job.BARD,Job.CLERIC,Job.DRUID,Job.SORCERER,Job.WIZARD)){
            int[] prior=new int[10];
            for(int lv=1;lv<=20;lv++){
                var p=decode("A14|"+j.id()+":"+lv);int[] cap=p.capacity();
                if(!decode(p.encode()).equals(p)||p.total()!=lv||p.casterLevel()!=lv)throw new AssertionError(j);
                for(int slot=1;slot<=9;slot++)if(cap[slot]<prior[slot]||cap[slot]>4)throw new AssertionError(j);
                prior=cap;
            }
        }
        ok(true,"five full casters across levels 1 to 20");
        ok(decode("A14|ranger:1").casterLevel()==0&&decode("A24|ranger:1").casterLevel()==1,"edition-specific first level half casting");
        ok(decode("A14|paladin:5,fighter:2").casterLevel()==3,"single casting class keeps its own progression");
        ok(decode("A14|ranger:3,wizard:2").casterLevel()==3&&decode("A24|ranger:3,wizard:2").casterLevel()==4,"edition-specific multiclass rounding");
        ok(decode("A14|knight:4").casterLevel()==2&&decode("A24|trickster:4,wizard:1").casterLevel()==2,"third caster solo and multiclass");
        ok(decode("A14|artificer:3,cleric:1").casterLevel()==3,"artificer rounds up in multiclass");
        ok(!decode("M24|warlock:5").automatic(),"pact magic remains manual");
    }
    private static void builder(){
        CharBuilder b=new CharBuilder();b.configure("3");
        b.toggle(new SourceBook.Row("class","Wizard","XPHB","","",new JsonObject()));
        Actor a=b.build();
        ok(a.profession.equals("A24|wizard:3")&&a.cap[2]==2,"5etools class alone drives automatic progression");
        var custom=JsonParser.parseString("{\"classTableGroups\":[{\"rowsSpellProgression\":[[1],[2],[7,2]]}]}").getAsJsonObject();
        b.toggle(new SourceBook.Row("class","Wizard","PHB","","",custom));
        a=b.build();
        ok(a.profession.equals("M14|wizard:3")&&a.cap[1]==7,"preserve nonstandard explicit class progression");
        b.toggle(new SourceBook.Row("class","星使","自訂","","",custom));
        a=b.build();
        ok(a.profession.equals("M14|other:3")&&a.cap[1]==7&&a.bio.contains("星使"),"unknown class retains custom table and original name");
        b.toggle(new SourceBook.Row("class","Fighter","PHB","","",new JsonObject()));
        b.toggle(new SourceBook.Row("subclass","Eldritch Knight","PHB","","",new JsonObject()));
        a=b.build();
        ok(a.profession.equals("A14|knight:3")&&a.cap[1]==2,"book subclass uses third caster progression");
    }
}
