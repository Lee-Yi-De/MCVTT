package star;

import java.util.List;
import java.util.Map;
import java.util.Set;
import static star.Handbook.Suggestion.*;

/** DM shortcuts and confirmation guards, without opening a client window. */
public final class HandbookCheck {
    private final Table.View v=new Table.View();
    private final Table.Actor pc=Adventure.blank("A","alice"),wolf=Catalog.npc("Wolf");
    private int checks;
    public static void run(){new HandbookCheck().exercise();}
    private void check(boolean ok,String message){
        if(!ok)throw new AssertionError(message);
        checks++;
    }
    private void expect(Handbook.Suggestion next,long enrolled,long summoned){
        var actual=Handbook.Flow.suggestion(v);
        check(actual.equals(new Handbook.Next(next,enrolled,summoned)),"Expected "+next+", got "+actual);
    }
    private void exercise(){
        v.gm=true;v.me="host";v.order=List.of();v.turn="";
        v.players=Map.of("host","Host");
        Table.Actor foreign=Catalog.npc("Wolf");
        foreign.body="elsewhere";foreign.enrolled=true;
        v.actors=List.of(pc,foreign);
        var t=new Table();t.actors.put(pc.id,pc);t.actors.put(wolf.id,wolf);
        wolf.keeper=v.me;
        Party p=new Party();t.party=p;p.books.add(v.me);
        v.party=p.panel(t,v.me,true);
        expect(PRACTICE,0,0);
        v.players=Map.of("host","Host","alice","Alice","other","Other");
        expect(INVITE,0,0);
        p.bans.put(v.me,Set.of("alice","other"));v.party=p.panel(t,v.me,true);
        expect(PRACTICE,0,0);
        p.bans.clear();
        p.dm.put("alice",v.me);v.party=p.panel(t,v.me,true);
        expect(ROSTER,0,0);
        v.actors=List.of(pc,wolf,foreign);
        expect(PLACE,0,0);
        wolf.body="here";
        expect(ROSTER,0,1);
        pc.enrolled=true;
        expect(BEGIN,1,1);
        wolf.enrolled=true;
        expect(BEGIN,2,1);
        v.busy=true;
        expect(ROSTER,2,1);
        v.busy=false;pc.enrolled=false;wolf.enrolled=false;
        p.lead=v.me;v.party=p.panel(t,v.me,true);
        v.order=List.of(wolf.id,pc.id);v.turn=wolf.id;v.round=1;
        expect(CURRENT,0,1);
        v.pending=new Table.Pending();v.busy=true;
        expect(REVIEW,0,1);
        v.pending=null;v.busy=false;
        var before=Handbook.Flow.context(v,"stop","");
        v.rev++;pc.hp++;
        check(before.equals(Handbook.Flow.context(v,"stop","")),"HP or log update cancelled a confirmation");
        v.turn=pc.id;
        check(!before.equals(Handbook.Flow.context(v,"stop","")),"Old turn still accepted");
        p.lead="other";v.party=p.panel(t,v.me,true);
        expect(ROSTER,0,1);
        v.me="alice";v.gm=false;p.lead="host";v.party=p.panel(t,v.me,false);
        v.playing=Map.of(v.me,pc.id);
        var exit=Handbook.Flow.context(v,"exitHold",pc.id);
        p.books.remove("host");v.party=p.panel(t,v.me,false);
        check(!exit.equals(Handbook.Flow.context(v,"exitHold",pc.id)),"Lost handbook failed to invalidate exit");
        p.books.add("other");p.invites.put("alice",Set.of("other"));v.party=p.panel(t,v.me,false);
        var trust=Handbook.Flow.context(v,"trustDM","other");
        v.rev++;v.round++;wolf.hp++;
        check(trust.equals(Handbook.Flow.context(v,"trustDM","other")),"Unrelated combat cancelled consent");
        p.books.remove("other");v.party=p.panel(t,v.me,false);
        check(!trust.equals(Handbook.Flow.context(v,"trustDM","other")),"Former holder still accepted");
        p.books.add("other");p.bans.put("alice",Set.of("other"));v.party=p.panel(t,v.me,false);
        check(!trust.equals(Handbook.Flow.context(v,"trustDM","other")),"Blocked DM still accepted");
        p.bans.clear();p.dm.remove("alice");v.party=p.panel(t,v.me,false);
        check(!trust.equals(Handbook.Flow.context(v,"trustDM","other")),"Changed director still accepted");
        System.out.println("QA "+checks+" DM handbook suggestions and confirmation guards passed");
    }
}
