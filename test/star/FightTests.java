package star;

import java.util.*;
import static star.Table.*;
import static star.Adventure.*;
import static star.Verify.*;

final class FightTests extends CampaignTest {
    final Spot start=new Spot("overworld",5,70,-5),end=start.offset(1,0,0);
    String first,second,pc,other;
    User host(String id){return new User(id,names.get(id),true,"overworld",5,70,-5,names);}
    void op(String id,String name,String key){t.apply(host(id),c(name,key,0,"","",0,0));}
    String pair(String dm,String pl,String name){
        t.party.books.add(dm);t.party.dm.put(pl,dm);
        var p=Catalog.hero(name,pl);t.add(p,0,0);p.init=5;t.play(user(pl),p.id,p.id);
        var a=Catalog.npc("冬狼"+name);t.issuing=dm;t.add(a,0,0);a.init=20;
        a.actions.clear();var f=new Action();f.kind=1;f.dice="1";a.actions.add(f);
        p.enrolled=a.enrolled=true;t.live.put(a.id,start);t.live.put(p.id,end);
        return a.id;
    }
    void cast(String dm,String wolf,String target){
        t.apply(host(dm),c("castLive",wolf,0,G.toJson(new Cast(end,List.of(target),"","")),"",0,0));
    }
    void save(String player,String target,String token){
        t.apply(user(player),c("saveAnswer",target,0,"",token,0,0));
    }
    void setup(){
        t=new Table();t.enableParty();
        first=pair("dm","a","霜");second=pair("b","c","焰");
        pc=t.playing.get("a");other=t.playing.get("c");
        op("dm","beginLive","");op("b","beginLive","");
    }
    void run(){
        setup();
        ok(see("a").order.equals(List.of(first,pc))&&see("c").order.equals(List.of(second,other)),"simultaneous initiative at identical positions");
        ok(see("d").order.isEmpty()&&see("d").turn.isEmpty(),"bystander has no active turn");
        ok(see("d").log.stream().noneMatch(e->e.body().contains("開始戰鬥")),"bystander receives no combat reports");
        ok(see("a").log.stream().anyMatch(e->e.body().contains("開始戰鬥 · 冬狼霜"))&&see("a").log.stream().noneMatch(e->e.body().contains("開始戰鬥 · 冬狼焰")),"reports restricted to own fight");
        ok(see("c").log.stream().noneMatch(e->e.readers()!=null),"report packet strips audience list");
        fails(()->op("dm","release",other),"other DM cannot withdraw a fighter");
        fails(()->op("b","rest",pc),"other DM cannot rest a fighter");
        fails(()->op("dm","undo",""),"no shared undo in simultaneous fights");
        fails(()->cast("b",second,pc),"same voxel cannot override fight membership");
        t.actors.get(pc).timed.add(new Timed(first,"中毒",2,false));
        t.actors.get(first).travel=1.5;
        cast("dm",first,pc);
        ok(see("a").ask!=null&&!see("c").busy&&!see("d").busy,"pending save does not block another group");
        cast("b",second,other);
        String ta=see("a").ask.token(),tc=see("c").ask.token();
        ok(!ta.equals(tc)&&t.view("b",true,names).pending.token.equals(tc)&&see("dm").pending.token.equals(ta),"two independent save tokens and judges");
        fails(()->save("c",other,ta),"cannot replay other group token");
        var restored=Storage.parse(G.toJson(t));
        restored.party.books.addAll(t.party.books);
        ok(restored.view("a",false,names).ask.token().equals(ta)&&restored.view("c",false,names).ask.token().equals(tc),"both pending requests survive a save");
        var bad=G.toJsonTree(t).getAsJsonObject();
        bad.getAsJsonObject("others").getAsJsonObject("b").getAsJsonArray("order").add(pc);
        fails(()->Storage.parse(bad.toString()),"reject duplicate fighter on disk");
        t.party.books.remove("dm");
        for(String k:Fights.keys(t))try(var scope=new Fights(t,k)){t.party.presence(t);}
        ok(see("a").ask==null&&see("c").ask!=null,"one DM disconnect interrupts only their own group");
        save("c",other,tc);op("b","next","");
        ok(see("c").turn.equals(other)&&!see("c").busy&&see("a").busy,"other group resolves and moves during hold");
        ok(t.actors.get(pc).has("中毒")&&t.actors.get(first).travel==1.5,"unrelated action preserves timed state and travel");
        t.apply(user("c"),c("next","",0,"","",0,0));
        ok(see("c").round==2&&see("a").round==1,"round counters independent");
        for(int i=0;i<90;i++)for(String k:Fights.keys(t))try(var scope=new Fights(t,k)){t.party.presence(t);}
        ok(see("a").order.isEmpty()&&!see("a").busy&&see("c").turn.equals(second)&&see("c").round==2,"timeout promotes remaining encounter intact");
        op("b","stop","");
        ok(Fights.keys(t).isEmpty(),"all seats cleaned on stop");
        setup();cast("dm",first,pc);cast("b",second,other);
        t.party.change(t,user("c"),"blockDM","b");
        ok(!see("c").busy&&see("c").order.isEmpty()&&see("a").ask!=null&&t.view("b",true,names).pending==null,"block withdraws only affected player and cancels relevant job");
        t.party.books.remove("dm");
        t.party.exitHold(t,user("a"),c("exitHold",pc,0,"","",0,0));
        ok(t.actors.get(pc).pilot.isEmpty()&&t.view("b",true,names).order.equals(List.of(second)),"self exit leaves parallel encounter untouched");
        setup();op("b","stop","");
        ok(see("a").turn.equals(first)&&see("c").order.isEmpty()&&t.others.isEmpty(),"secondary stop restores primary seat");
        op("b","enroll",second);op("b","beginLive","");
        ok(see("c").turn.equals(second),"restart while other group continues");
        ok(t.fightDepth==0,"scope balance");
    }
    void reaction(String target){
        t.apply(user("a"),c("opportunity",pc,0,G.toJson(new Cast(start,List.of(target),"1d4","1")),"",0,0));
    }
    void prepare(){
        setup();
        var a=t.actors.get(pc);
        a.actions.clear();
        var blade=new Action();blade.name="測試短劍";blade.range=1;blade.dice="1";blade.uses=blade.left=2;
        a.actions.add(blade);a.used=1;
    }
    void reactions(){
        prepare();
        fails(()->reaction(second),"cannot react against unrelated monster in same block");
        t.party.review.add("dm");
        reaction(first);
        ok(t.pending!=null&&t.pending.opportunity&&!t.actors.get(pc).reaction&&t.actors.get(pc).actions.getFirst().left==2,"hold reaction and charges until judgement");
        ok(Storage.parse(G.toJson(t)).pending.opportunity,"saved pending reaction retains cost");
        op("dm","reject","");
        ok(!t.actors.get(pc).reaction&&t.actors.get(pc).actions.getFirst().left==2,"reject reaction without spending");
        reaction(first);op("dm","commit","");
        ok(t.actors.get(pc).reaction&&t.actors.get(pc).used==1&&t.actors.get(pc).actions.getFirst().left==1,"reaction consumes one charge without spending normal action");
        fails(()->reaction(first),"cannot react twice");
        op("dm","next","");
        ok(!t.actors.get(pc).reaction&&t.actors.get(pc).used==0,"own turn refreshes reaction");
        fails(()->reaction(first),"only the current mover can provoke");
        prepare();
        op("dm","disengage",first);
        ok(t.actors.get(first).used==1&&see("a").get(first).disengaged,"disengage consumes action and syncs");
        fails(()->reaction(first),"disengage prevents opportunity attack");
        fails(()->op("dm","dash",first),"cannot also dash using same action");
        op("dm","next","");
        ok(!t.actors.get(first).disengaged,"disengage expires on handoff");
        prepare();
        t.actors.get(pc).actions.getFirst().range=12;
        fails(()->reaction(first),"no long ranged opportunity attack");
        t.actors.get(pc).actions.getFirst().range=1;t.live.put(pc,start.offset(2,0,0));
        fails(()->reaction(first),"recheck reach on server");
        t.actors.get(pc).actions.getFirst().range=2;
        t.actors.get(pc).states.add("失明");fails(()->reaction(first),"blind actor cannot react");
        t.actors.get(pc).states.clear();t.actors.get(first).team=t.actors.get(pc).team;
        fails(()->reaction(first),"same team cannot provoke");
        t.actors.get(first).team=1;
        reaction(first);
        ok(t.actors.get(pc).reaction,"reach weapon can react two blocks away");
    }
    void nested()throws Exception{
        setup();
        var dir=java.nio.file.Files.createTempDirectory("mcvtt-seats");
        try(var scope=Fights.user(t,"d")){
            ok(t.order.isEmpty()&&t.others.size()==2,"observer scope parks both fights");
            ok(see("a").order.contains(pc)&&see("c").turn.equals(second)&&t.order.isEmpty(),"nested broadcasts restore observer scope");
            Storage.save(dir,t);
            var restored=Storage.load(dir);
            ok(restored.view("c",false,names).turn.equals(second)&&restored.view("a",false,names).turn.equals(first),"save from observer context keeps primary and secondary");
            ok(t.order.isEmpty()&&t.others.size()==2,"nested save restores observer context");
        }finally{java.nio.file.Files.deleteIfExists(dir.resolve("campaign.json"));java.nio.file.Files.deleteIfExists(dir);}
        ok(t.party.lead.equals("dm")&&t.others.containsKey("b"),"observer exit restores primary DM");
        try(var scope=Fights.user(t,"b")){
            t.party.guard(t,host("b"),c("next","",0,"","",0,0));
            op("b","next","");
            ok(see("a").turn.equals(first)&&t.current().equals(other),"server command and nested sync restore correct seat");
        }
        t.party.books.remove("b");
        for(int n=0;n<6;n++)for(String k:Fights.keys(t))try(var scope=new Fights(t,k)){t.party.presence(t);}
        try(var scope=Fights.user(t,"c")){
            ok(t.party.seconds()==85&&t.party.held(),"secondary DM timer persists across focus switches");
            t.party.exitHold(t,user("c"),c("exitHold",other,0,"","",0,0));
        }
        ok(see("a").turn.equals(first)&&!t.party.held()&&see("c").order.equals(List.of(second)),"secondary player exits during hold without freezing primary");
        t.party.books.add("b");
        try(var scope=Fights.user(t,"b")){ok(t.party.presence(t)&&t.party.seconds()==0,"secondary DM resumes own combat");}
    }
}
