package star;
import static star.Table.*;
import static star.Verify.*;
import java.util.*;
import java.util.function.Consumer;

final class SummonTests extends CampaignTest{
    static void run(){new SummonTests().verify();}
    Cmd spell(int form,String slot){return c("companion",hero,0,"Find Familiar",slot,form,0);}
    void verify(){
        t.enableParty();
        Actor actor=Adventure.blank("光羽","a");actor.hp=actor.max=24;
        actor.slots[1]=actor.cap[1]=2;actor.slots[2]=actor.cap[2]=1;
        Action f=Catalog.act("Find Familiar",5,5,0,1,"1d4",0,1,3);
        f.section="spell";actor.actions.add(f);
        t.add(actor,0,0);hero=actor.id;
        var a=user("a");var b=user("b");
        Consumer<Actor> spawn=v->v.body=UUID.randomUUID().toString();
        fails(()->Summons.cast(t,a,spell(0,"1"),spawn),"requires active role");
        t.play(a,hero,hero);
        fails(()->Summons.cast(t,b,spell(0,"1"),spawn),"other PC cannot cast as owner");
        fails(()->Summons.cast(t,a,spell(-1,"1"),spawn),"unknown form");
        fails(()->Summons.cast(t,a,spell(0,"3"),spawn),"cannot pick absent slot");
        f.preparation="off";
        fails(()->Summons.cast(t,a,spell(0,"1"),spawn),"unprepared");
        f.preparation=null;
        int log=t.log.size();
        fails(()->Summons.cast(t,a,spell(0,"1"),v->{throw new IllegalArgumentException("blocked");}),"blocked placement");
        ok(t.log.size()==log&&t.actors.size()==1&&actor.slots[1]==2&&f.left==3,"placement failure preserves slots, uses, log and actor count");
        Cmd first=spell(0,"1");
        Actor wolf=Summons.cast(t,a,first,spawn);
        ok(wolf.npc&&wolf.companion&&actor.slots[1]==1&&f.left==2&&t.actors.size()==2,"summon spends once");
        fails(()->Summons.cast(t,a,first,spawn),"stale packet");
        fails(()->Summons.cast(t,a,spell(1,"1"),spawn),"must recall first");
        ok(Summons.controls(wolf,"a",false)&&!Summons.controls(wolf,"b",false)&&see("a").can(wolf)&&!see("b").can(wolf),"only own NPC");
        ok(!Summons.controls(new Actor(),"a",false)&&t.bindable(a,wolf.id).equals(wolf.id),"can issue own linked card");
        var spot=new Adventure.Spot(a.dim(),1,64,1);
        var path=List.of(spot,spot.offset(0,0,1));
        Route.validate(t,a,wolf,path,spot);
        fails(()->Route.validate(t,b,wolf,path,spot),"a stranger cannot move the companion");
        Table saved=Storage.parse(G.toJson(t));
        Actor loaded=Summons.find(saved.actors.values(),"a");
        ok(loaded!=null&&loaded.id.equals(wolf.id)&&loaded.body.equals(wolf.body),"companion identity survives reload");
        ok(saved.actors.get(hero).slots[1]==1&&saved.actors.get(hero).actions.getFirst().left==2,"reload retains spell costs");
        wolf.body="";
        fails(()->t.play(a,wolf.id,wolf.id),"no playing recalled companion as self");
        fails(()->Summons.cast(t,a,spell(3,"2"),v->{}),"missing body rejected");
        ok(t.actors.get(wolf.id)==wolf&&actor.slots[2]==1,"failed recast keeps existing link");
        t.order.add(actor.id);
        fails(()->t.apply(a,c("rest",hero,0,"","",0,0)),"no rest in combat");
        // Failed commands restore a snapshot. Always reacquire the current actor.
        actor=hero();f=actor.actions.getFirst();
        actor.used=1;
        fails(()->Summons.cast(t,a,spell(3,"2"),spawn),"cannot bypass action");
        actor.used=0;
        Actor bat=Summons.cast(t,a,spell(3,"2"),spawn);
        ok(actor.used==1&&bat.fly==6&&bat.id.equals(wolf.id)&&t.actors.size()==2&&actor.slots[2]==0&&f.left==1,"upcast and reuse stable card");
        t.order.clear();
        Storage.validate(t.frame());
        fails(()->t.apply(b,c("rest",hero,0,"","",0,0)),"cannot rest other PC");
        Actor live=hero();live.hp=3;live.temp=4;live.states.add("專注");live.concentrating="霧";
        t.apply(a,c("rest",hero,0,"","",0,0));
        live=hero();
        ok(live.hp==24&&live.temp==0&&live.states.isEmpty()&&live.concentrating.isEmpty()&&live.slots[1]==2&&live.slots[2]==1&&live.actions.getFirst().left==3,"owner can long rest");
        live.dead=true;
        fails(()->t.apply(a,c("rest",hero,0,"","",0,0)),"rest cannot revive a dead role");
        Action custom=Catalog.act("旅伴",5,5,0,1,"1d4",0,0,-1);
        custom.section="spell";custom.note="[召喚]";
        ok(Summons.recognizes(custom),"explicit custom summon");
        custom.kind=0;ok(!Summons.recognizes(custom),"numerical action not hijacked");
        custom.kind=5;custom.section="gear";ok(!Summons.recognizes(custom),"no gear as summon");
    }
}
