package star;
import java.util.*;
import static star.Table.*;
import static star.Adventure.*;
import static star.Verify.*;

final class OpportunityTests {
    FightTests f;
    Table t;
    Spot away;
    Actor mover,pc;
    Action blade(int reach){
        var a=new Action();a.name="刀"+reach;a.range=reach;a.dice="1";a.hit=1;return a;
    }
    void setup(){
        f=new FightTests();f.prepare();t=f.t;away=f.start.offset(-1,0,0);
        mover=t.actors.get(f.first);pc=t.actors.get(f.pc);pc.actions.add(blade(2));
        f.op("dm","promptMode","");
    }
    boolean step(){return Opportunity.step(t,mover,f.start,away);}
    void pass(String token){t.apply(f.user("a"),f.c("passReaction",f.pc,0,"",token,0,0));}
    void attack(String token,int index){
        t.apply(f.user("a"),f.c("opportunity",f.pc,index,G.toJson(new Cast(f.start,List.of(f.first),"1d4","1")),token,0,0));
    }
    void run(){
        setup();
        ok(f.see("a").prompts&&!f.see("c").prompts,"per-DM prompt opt in");
        fails(()->t.apply(f.user("a"),f.c("promptMode","",0,"","",0,0)),"players cannot change DM reaction mode");
        f.op("dm","promptMode","");
        ok(!step()&&t.windows.isEmpty(),"manual by default leaves movement alone");
        f.op("dm","promptMode","");
        ok(!Opportunity.step(t,mover,f.start,f.end),"approaching does not provoke");
        ok(!Opportunity.step(t,mover,f.start,f.start.offset(4,0,0))&&!Opportunity.step(t,mover,f.start,new Spot("other",5,70,-5)),"exclude long and cross-dimension jumps");
        ok(!Opportunity.step(t,pc,f.end,f.end.offset(1,0,0)),"off-turn and forced mover ignored");
        mover.disengaged=true;ok(!step(),"disengaged mover ignored");mover.disengaged=false;
        pc.reaction=true;ok(!step(),"spent reaction ignored");pc.reaction=false;
        pc.states.add("失明");ok(!step(),"blind actor ignored by departure");pc.states.clear();
        pc.actions.getFirst().left=0;ok(!step(),"empty charges and still-in-range polearm ignored");pc.actions.getFirst().left=2;
        t.party.books.remove("dm");ok(!step(),"disconnected DM never starts window");t.party.books.add("dm");
        var v=f.see("a");var cache=new Delta.Cache();cache.packet(v,List.of(),true);
        ok(step()&&Opportunity.waiting(t)&&mover.travel==0,"offer before travel charge");
        var n=f.see("a").notice;
        ok(n!=null&&n.responder().equals(pc.id)&&n.actions().equals(List.of(0))&&n.from().equals(f.start),"offer lists only crossed reach");
        ok(f.see("dm").notice.responder().isEmpty()&&f.see("d").notice==null&&f.see("c").notice==null,"only responder receives selectable prompt");
        var packet=cache.packet(f.see("a"),List.of(),false);
        var merged=Delta.merge(v,G.fromJson(packet.substring(1),Delta.Patch.class));
        ok(merged.notice.equals(n)&&merged.prompts,"reaction notice survives delta packet");
        fails(()->f.op("dm","next",""),"cannot move to next turn while prompted");
        fails(()->f.op("dm","march",mover.id),"cannot start new march during prompt");
        fails(()->pass("expired"),"expired pass denied");
        fails(()->attack("expired",0),"stale attack token denied");
        fails(()->attack(n.token(),1),"cannot choose untriggered reach");
        fails(()->t.apply(f.host("dm"),f.c("passReaction",pc.id,0,"",n.token(),0,0)),"DM cannot decline for player");
        var copy=Storage.parse(G.toJson(t));
        ok(copy.windows.isEmpty()&&copy.party.prompts.contains("dm"),"restart preserves setting without stale locks");
        f.op("b","next","");
        ok(f.see("c").turn.equals(f.other)&&f.see("a").notice.token().equals(n.token()),"unrelated party can proceed");
        pass(n.token());
        ok(!Opportunity.waiting(t)&&!pc.reaction&&!step(),"passing releases same step and keeps reaction");
        fails(()->pass(n.token()),"cannot pass twice");
        setup();step();
        for(int i=0;i<239;i++)Opportunity.pulse(t);
        ok(Opportunity.waiting(t)&&f.see("a").notice.ticks()==1,"still held on tick 239");
        ok(Opportunity.pulse(t)&&!Opportunity.waiting(t)&&!step()&&!pc.reaction,"auto-pass tick 240 without repeated pause");
        setup();step();
        t.party.books.remove("dm");
        ok(Opportunity.pulse(t)&&!Opportunity.waiting(t)&&t.party.held(),"DM disconnect hands off to reconnect lock");
        setup();step();f.op("dm","promptMode","");
        ok(!Opportunity.waiting(t)&&!step(),"turning prompts off immediately unlocks");
        setup();step();String token=f.see("a").notice.token();
        t.live.put(pc.id,f.start.offset(3,0,0));
        fails(()->attack(token,0),"recheck reach on response");
        ok(Opportunity.pulse(t)&&!Opportunity.waiting(t),"invalidated responder removed");
        setup();step();f.t.party.review.add("dm");
        attack(f.see("a").notice.token(),0);
        ok(!Opportunity.waiting(t)&&t.pending.opportunity&&!pc.reaction,"prompt converts to pending DM review");
        f.op("dm","reject","");
        ok(!step()&&!pc.reaction,"rejected action cannot re-open same step");
        setup();step();attack(f.see("a").notice.token(),0);
        ok(pc.reaction&&pc.used==1&&pc.actions.getFirst().left==1&&!step(),"resolving consumes reaction and resumes path");
        setup();step();f.op("dm","stop","");
        ok(t.windows.isEmpty()&&f.see("a").notice==null,"stopping encounter clears prompt");
        setup();
        mover.actions.clear();mover.actions.add(blade(1));f.op("dm","next","");
        ok(Opportunity.step(t,pc,f.end,f.end.offset(1,0,0))&&f.see("dm").notice.responder().equals(f.first)&&f.see("a").notice.responder().isEmpty(),"NPC response offered to DM on player departure");
        var npc=f.see("dm").notice;
        t.apply(f.host("dm"),f.c("passReaction",f.first,0,"",npc.token(),0,0));
        ok(!Opportunity.waiting(t)&&!mover.reaction,"DM declines for own monster");
        setup();step();f.op("b","promptMode","");
        try(var seat=Fights.user(t,"b")){
            var other=t.actors.get(f.other);other.actions.clear();other.actions.add(blade(1));
            ok(Opportunity.step(t,t.actors.get(f.second),f.start,away)&&t.windows.size()==2,"two parallel opportunities");
            var ticket=f.see("c").notice;
            t.apply(f.user("c"),f.c("passReaction",other.id,0,"",ticket.token(),0,0));
            ok(!Opportunity.waiting(t)&&f.see("a").notice!=null,"secondary pass does not release first");
        }
        setup();
        var origin=f.see("a");var aim=new Intent(origin,pc.id,List.of());
        var roll=new Intent(origin,pc.id,List.of(mover.id));
        f.op("b","next","");
        ok(aim.current(f.see("a"))&&roll.current(f.see("a"))&&origin.rev<t.rev,"unrelated turn retains aim and typed roll");
        mover.hp--;
        ok(!roll.current(f.see("a"))&&aim.current(f.see("a")),"changed target invalidates confirmation only");
        pc.actions.getFirst().dice="1d12";
        ok(!aim.current(f.see("a")),"edited action invalidates old aim");
        var next=new Intent(f.see("a"),pc.id,List.of());f.op("dm","next","");
        ok(!next.current(f.see("a")),"own turn change invalidates stale choice");
        var current=new Intent(f.see("a"),pc.id,List.of());
        t.party.change(t,f.user("a"),"revokeDM","dm");
        ok(!current.current(f.see("a")),"change in trust invalidates old command");
    }
    void reach(){
        setup();
        var blade=pc.actions.getFirst();
        blade.strike=2;ok(!melee(blade)&&!step(),"short ranged attack excluded explicitly");
        blade.strike=1;blade.range=3;
        t.live.put(pc.id,f.start.offset(3,0,0));
        ok(melee(blade)&&step()&&f.see("a").notice.actions().equals(List.of(0)),"15-foot reach provokes on 3-to-4 step");
        attack(f.see("a").notice.token(),0);
        ok(pc.reaction,"long reach resolved with normal damage workflow");
        var a=blade(1);a.strike=3;
        fails(a::validate,"invalid attack style rejected");
        a.strike=1;a.section="spell";ok(!melee(a),"melee spell still excluded");
        a=blade(1);
        CharBuilder.simpleAttack(a,"{@atk mw} {@hit 6}, reach 15 ft. {@h} 5 ({@damage 1d6 + 2}) Cold damage.");
        ok(a.strike==1&&a.range==3&&melee(a),"5etools melee reach preserved");
        CharBuilder.simpleAttack(a,"{@atkr r} {@hit 6}, range 10/30 ft. {@h} 5 ({@damage 1d6 + 2}) Cold damage.");
        ok(a.strike==2&&!melee(a),"short ranged 5etools weapon cannot react");
        setup();
        var extra=Catalog.npc("衛士");extra.team=pc.team;extra.keeper="dm";
        extra.actions.clear();extra.actions.add(blade(1));
        t.issuing="dm";t.add(extra,2,2);t.live.put(extra.id,f.end);t.order.add(extra.id);
        ok(step()&&Opportunity.get(t).choices.size()==2,"two eligible responders share step window");
        var prompt=f.see("a").notice;
        pass(prompt.token());
        ok(Opportunity.waiting(t)&&f.see("dm").notice.responder().equals(extra.id),"declining does not suppress another defender");
        t.apply(f.host("dm"),f.c("passReaction",extra.id,0,"",prompt.token(),0,0));
        ok(!Opportunity.waiting(t)&&!step(),"last pass releases mover once");
    }
}
