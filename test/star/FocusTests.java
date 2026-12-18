package star;
import static star.Table.*;
import static star.Verify.ok;
import static star.Verify.fails;
import java.nio.file.*;
import java.util.*;
import com.google.gson.*;

class FocusTests extends CampaignTest {
    String first,second;
    Actor target(){return t.actors.get(first);}
    Actor other(){return t.actors.get(second);}
    Action action(){return hero().actions.getFirst();}
    Actor focused(String owner,int x,int bonus){
        var b=Catalog.hero(owner,owner);
        b.saves[1]=-30;b.saves[2]=bonus;b.states.add("專注");b.concentrating="星河";b.hp=b.max=100;
        t.add(b,x,0);return b;
    }
    void setup(int kind,int damage){
        t=new Table();
        Actor a=new Actor();a.owner="a";hero=a.id;a.name="守夜人";
        Action f=Catalog.act("曙光",kind,1,15,2,""+damage,5,1,2);
        f.dc=18;f.save=1;f.section="spell";a.actions.add(f);
        t.add(a,-6,0);first=focused("b",0,40).id;
    }
    void cast(){t.apply(user("a"),c("use",hero,0,"","2",0,0));}
    Cmd answer(String target){return c("saveAnswer",target,0,"",t.pending.token,0,0);}
    void proxy(){t.apply(user("dm"),c("saveAll",hero,0,"",t.pending.token,0,0));}
    void prep(String who,String flag){t.apply(user(who),c("prepareSpell",hero,0,flag,action().name,0,0));}
    void run()throws Exception{
        ok(focusDC(1)==10&&focusDC(21)==10&&focusDC(23)==11&&focusDC(400)==30,"5R concentration DC floor rounding and cap");
        setup(1,50);
        target().temp=30;target().states.add("受束縛");target().states.add("優勢");
        second=focused("c",1,-30).id;
        var cache=new Delta.Cache();var old=G.fromJson(cache.packet(see("b"),List.of(),true).substring(1),View.class);
        cast();
        SaveAsk primary=see("b").ask;
        ok(primary.focusDamage()==0&&primary.ability()==1&&primary.mode(0)==0,"ordinary save cancels disadvantage from restraint with advantage");
        var a=answer(first);var b=answer(second);
        t.apply(user("b"),a);t.apply(user("c"),b);
        ok(t.pending.focusStage&&see("b").waitingSaves==2&&see("a").ask==null,"two damage saves followed by concentration only for affected owners");
        var patch=cache.packet(see("b"),t.fresh,false);
        var v=Delta.merge(old,G.fromJson(patch.substring(1),Delta.Patch.class));
        ok(v.ask.focusDamage()==50&&v.ask.dc()==25&&v.ask.ability()==2&&v.ask.spell().equals("星河")&&!v.ask.token().equals(primary.token()),"new token, correct spell and damage before temp HP");
        ok(v.ask.mode(0)==1&&v.ask.mode(-1)==0&&!v.ask.restrained()&&v.pending==null,"CON is not DEX, preview does not reveal other outcomes");
        fails(()->t.apply(user("b"),a),"previous save cannot answer concentration");
        var q=answer(first);var r=answer(second);
        fails(()->t.apply(user("c"),q),"cannot answer another owner's concentration");
        t.apply(user("b"),q);
        fails(()->t.apply(user("b"),q),"reject repeated focus roll");
        ok(see("b").ask==null&&see("c").ask!=null&&hero().slots[2]==3&&action().left==2&&target().hp==100&&target().temp==30,"no early damage or payment");
        String result=t.pending.outcomes.getFirst().focusRoll.desc();
        var corrupted=G.toJsonTree(t).getAsJsonObject();
        corrupted.getAsJsonObject("pending").getAsJsonArray("outcomes").get(0).getAsJsonObject().addProperty("waiting",true);
        fails(()->Storage.parse(corrupted.toString()),"corrupt answered and pending state refused");
        t=Storage.parse(G.toJson(t));
        ok(t.pending.outcomes.getFirst().focusRoll.desc().equals(result)&&see("c").ask!=null,"focus roll preserved on restart");
        t.apply(user("c"),r);
        ok(t.pending==null&&hero().slots[2]==2&&hero().slots[1]==4&&action().left==1,"exactly one upcast payment");
        ok(target().hp==80&&target().temp==0&&target().has("專注")&&other().hp==50&&!other().has("專注")&&other().concentrating.isEmpty(),"individual pass and failure applied with damage");
        ok(t.fresh.stream().anyMatch(e->e.body().contains(result)),"log reuses roll without rerolling");
        dm("undo");
        ok(t.pending==null&&target().temp==30&&other().has("專注")&&hero().slots[2]==3&&action().left==2,"post-restart undo restores whole action");
        setup(4,96);target().res.add("光耀");dm("review");cast();
        ok(!t.pending.waiting()&&!t.pending.focusStage,"DM review before concentration");
        dm("decide");dm("commit");
        ok(see("b").ask.dc()==12&&see("b").ask.focusDamage()==24,"resistance then DM half determine DC");
        fails(()->dm("decide"),"freeze damage during focus");
        dm("reject");ok(t.pending==null&&target().hp==100&&target().has("專注")&&hero().slots[2]==3,"cancellation leaves concentration and payment untouched");
        cast();dm("decide");dm("decide");dm("commit");
        ok(t.pending==null&&target().hp==100&&target().has("專注"),"zero damage avoids check");
        cast();dm("commit");proxy();
        ok(t.pending==null&&target().hp==52&&t.fresh.stream().anyMatch(e->e.body().contains("主持人代擲")),"proxy completes without second DM approval");
        setup(4,100);cast();
        ok(t.pending==null&&target().hp==0&&!target().has("專注")&&target().has("昏迷"),"lethal damage breaks concentration without asking");
        setup(4,2);target().immune.add("光耀");cast();
        ok(t.pending==null&&target().hp==100&&target().has("專注"),"immune target skips prompt");
        setup(4,8);target().owner="offline";target().saves[2]=-30;cast();
        ok(t.pending==null&&!target().has("專注"),"offline actor automatically rolls");
        setup(4,8);target().npc=true;cast();ok(t.pending==null&&target().has("專注"),"NPC automatically rolls");
        setup(4,8);target().temp=12;cast();ok(see("b").ask.focusDamage()==8,"temp HP can absorb all damage and still prompt");
        proxy();ok(target().temp==4&&target().hp==100,"shield deducted once");
        setup(4,8);dm("autoSave");cast();ok(t.pending==null&&target().hp==92,"fast mode never queues focus");
        setup(3,5);target().hp=50;cast();ok(t.pending==null&&target().hp==55&&target().has("專注"),"heal bypasses focus phase");
        setup(4,4);action().focus=true;
        t.apply(user("a"),c("use",hero,0,"","1",-6,0));
        ok(see("a").ask.spell().equals("曙光")&&!hero().has("專注"),"self hit asks about new focus without applying it early");
        dm("reject");
        fails(()->t.apply(user("c"),c("dropFocus",first,0,"","",0,0)),"only controller or GM can end focus");
        t.apply(user("b"),c("dropFocus",first,0,"","",0,0));
        ok(!target().has("專注")&&target().concentrating.isEmpty(),"voluntary end clears linked name");
        dm("undo");
        t.apply(user("dm"),c("status",first,3,"","",0,0));
        ok(!target().has("專注")&&target().concentrating.isEmpty(),"DM unconscious status interrupts");
        fails(()->t.apply(user("dm"),c("status",first,7,"","",0,0)),"no concentration when unconscious");
        dm("undo");
        t.apply(user("dm"),c("group",hero,1,first,"45 3 0",0,0));
        ok(target().has("昏迷")&&!target().has("專注"),"group status also interrupts concentration");
        dm("undo");
        t.apply(user("dm"),c("hp",first,0,"-5","",0,0));
        ok(t.fresh.stream().anyMatch(e->e.body().contains("專注 DC10")),"manual HP adjustment logs automatic focus save");
        preparation();
        training();
    }
    void training()throws Exception{
        var cards=new ArrayList<Catalog.Card>();
        Catalog.parse(JsonParser.parseString(Files.readString(Path.of("examples/focus-training.json"))),cards);
        t=new Table();
        t.apply(user("dm"),c("myImport","",0,cards.getFirst().data(),"",0,0));
        hero=t.actors.firstEntry().getKey();
        ok(hero().actions.size()==3&&hero().actions.get(2).unprepared(),"offline demo starts with one unprepared spell");
        t.apply(user("dm"),c("use",hero,0,"","1",0,0));
        ok(hero().has("專注")&&hero().slots[1]==3,"offline demo puts caster in concentration");
        t.apply(user("dm"),c("use",hero,1,"","",0,0));
        ok(see("dm").ask.ability()==1,"demo prompts DM as PC for DEX");
        t.apply(user("dm"),answer(hero));
        ok(see("dm").ask.ability()==2&&see("dm").ask.dc()==10,"demo always proceeds to CON");
        t.apply(user("dm"),answer(hero));
        ok(t.pending==null&&(hero().hp==22||hero().hp==24)&&hero().slots[1]==3,"demo resolves without any additional slot payment");
    }
    void preparation()throws Exception{
        setup(4,4);action().left=1;hero().slots[1]=0;
        ok(Casting.ready(hero(),action()),"legacy spells remain prepared");
        fails(()->prep("c","off"),"stranger cannot change loadout");
        prep("a","off");
        ok(!Casting.ready(hero(),action())&&action().left==1&&hero().slots[1]==0,"unpreparing never restores resources");
        ok(Delta.lines(t.fresh,"c",false).isEmpty()&&Delta.lines(t.fresh,"dm",true).size()==1,"preparation log private to owner and GM");
        fails(this::cast,"server blocks unprepared spell using a higher slot");
        t=Storage.parse(G.toJson(t));ok(action().unprepared(),"unprepared status persisted");
        t.order.add(hero);t.round=1;
        fails(()->prep("a","on"),"combat restricts changes to DM");
        prep("dm","on");ok(Casting.ready(hero(),action())&&action().left==1,"DM can restore readiness in combat");
        t.order.clear();t.round=0;
        action().preparation="always";fails(()->prep("a","off"),"always prepared is fixed");
        action().preparation=null;action().slot=0;fails(()->prep("a","off"),"cantrip cannot be unprepared");
        JsonObject item=JsonParser.parseString("""
            {"type":"spell","name":"燈影","system":{"level":2,"preparation":{"mode":"prepared","prepared":false},"properties":["concentration"],"activation":{"type":"bonus"},"activities":{}}}
            """).getAsJsonObject();
        var spell=Catalog.item(item);
        ok(spell.focus&&spell.unprepared()&&spell.kind==5&&spell.slot==2&&spell.cost==1,"narrative fallback retains spell cost, focus and boolean readiness");
        var s=item.getAsJsonObject("system");s.getAsJsonObject("preparation").addProperty("mode","always");
        ok(Catalog.item(item).fixed(),"always preparation imported");
        s.getAsJsonObject("preparation").addProperty("mode","innate");
        ok(Catalog.item(item).slot==0&&Catalog.item(item).note.contains("另判"),"innate costs not treated as ordinary slots");
        s.remove("preparation");s.addProperty("prepared",false);
        ok(Catalog.item(item).unprepared(),"boolean shorthand recognized");
        s.addProperty("prepared",1);ok(!Catalog.item(item).unprepared(),"numeric states not guessed");
        s.add("activities",JsonParser.parseString("{\"a\":{\"consumption\":{\"spellSlot\":false}}}"));
        ok(Catalog.item(item).slot==0,"explicit slot exemption retained");
        setup(4,4);target().states.add("昏迷");
        var legacy=G.toJsonTree(t).getAsJsonObject();legacy.addProperty("schema",4);
        Path dir=Files.createTempDirectory("mcvtt-v4");
        try{
            Files.writeString(dir.resolve("campaign.json"),legacy.toString());t=Storage.load(dir);
            ok(t.schema==10&&!target().has("專注")&&target().concentrating.isEmpty(),"migrate old contradictory state");
            ok(Files.readString(dir.resolve("campaign-schema4.original.json")).equals(legacy.toString()),"schema 4 backup exactly preserved");
        }finally{
            try(var files=Files.list(dir)){for(var p:files.toList())Files.delete(p);}
            Files.delete(dir);
        }
    }
}
