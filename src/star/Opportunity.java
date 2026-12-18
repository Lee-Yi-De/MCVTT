package star;

import java.util.*;
import static star.Table.*;
import static star.Adventure.*;

/** One short-lived decision per departing step, owned by the current DM.
 * The caller checks physical collision and movement allowance before offering it.
 * Never stored as a long-lived lock in campaign.json. */
final class Opportunity {
    static final int LIMIT=240;
    final String token=UUID.randomUUID().toString();
    final String mover;
    final Spot from,to;
    final int round;
    int left=LIMIT;
    final Map<String,List<Integer>> choices=new LinkedHashMap<>();
    record Notice(String token,String mover,String responder,Spot from,List<Integer> actions,int ticks){}
    Opportunity(Table t,Actor b,Spot from,Spot to){
        mover=b.id;this.from=from;this.to=to;round=t.round;
    }
    static boolean enabled(Table t){
        return t.party!=null&&!t.party.lead.isEmpty()&&t.party.prompts.contains(t.party.lead);
    }
    static Opportunity get(Table t){
        if(!enabled(t))return null;
        var w=t.windows.get(t.party.lead);
        return w!=null&&t.round==w.round&&t.current().equals(w.mover)?w:null;
    }
    static boolean waiting(Table t){
        var w=get(t);return w!=null&&!w.choices.isEmpty();
    }
    static void clear(Table t){if(t.party!=null)t.windows.remove(t.party.lead);}
    boolean available(Table t,Actor a,Actor b){
        return a!=null&&a!=b&&a.team!=b.team&&a.conscious()&&!a.has("失明")&&!a.reaction
            &&t.order.contains(a.id)&&t.party.target(t,a,b)&&t.live.containsKey(a.id)
            &&(a.npc||!a.pilot.isEmpty()&&a.pilot.equals(a.owner));
    }
    boolean crosses(Table t,Actor a,int i){
        if(i<0||i>=a.actions.size())return false;
        Action f=a.actions.get(i);
        Spot pos=t.live.get(a.id);
        return melee(f)&&f.left!=0&&!f.unprepared()&&pos!=null&&
            pos.distance(from)<=f.range&&pos.distance(to)>f.range;
    }
    // A dismissed step stays dismissed until the mover changes block or direction.
    static boolean step(Table t,Actor b,Spot from,Spot to){
        if(!enabled(t)||t.pending!=null||t.party.held()||!t.current().equals(b.id)
            ||b.disengaged||!b.conscious()||from.equals(to)||from.distance(to)>1.733)return false;
        var last=get(t);
        if(last!=null){
            if(!last.choices.isEmpty())return true;
            if(last.from.equals(from)&&last.to.equals(to))return false;
            clear(t);
        }
        var w=new Opportunity(t,b,from,to);
        for(String id:t.order){
            Actor a=t.actors.get(id);
            if(!w.available(t,a,b))continue;
            var choices=new ArrayList<Integer>();
            for(int i=0;i<a.actions.size();i++)if(w.crosses(t,a,i))choices.add(i);
            if(!choices.isEmpty())w.choices.put(id,choices);
        }
        if(w.choices.isEmpty())return false;
        t.windows.put(t.party.lead,w);t.rev++;
        return true;
    }
    static boolean pulse(Table t){
        if(t.party==null)return false;
        var w=t.windows.get(t.party.lead);
        if(w==null)return false;
        Actor b=t.actors.get(w.mover);
        if(get(t)!=w||t.party.held()||b==null||!b.conscious()||b.disengaged||
            !w.from.equals(t.live.get(w.mover))){
            clear(t);if(!w.choices.isEmpty()){t.rev++;return true;}return false;
        }
        if(t.pending!=null||w.choices.isEmpty())return false;
        int n=w.choices.size();
        if(--w.left<=0)w.choices.clear();
        else w.choices.entrySet().removeIf(e->{
            Actor a=t.actors.get(e.getKey());
            return !w.available(t,a,b)||e.getValue().stream().noneMatch(i->w.crosses(t,a,i));
        });
        if(n==w.choices.size())return false;
        t.rev++;return true;
    }
    private static boolean handles(Table t,Actor a,String who,boolean gm){
        return a!=null&&(a.npc?gm&&who.equals(t.party.lead)&&t.party.controls(who,a):who.equals(a.owner));
    }
    static Notice notice(Table t,String who,boolean gm){
        var w=get(t);if(w==null||w.choices.isEmpty()||t.pending!=null||t.party.held())return null;
        for(var e:w.choices.entrySet())if(handles(t,t.actors.get(e.getKey()),who,gm))
            return new Notice(w.token,w.mover,e.getKey(),w.from,List.copyOf(e.getValue()),w.left);
        if(who.equals(t.party.lead)||who.equals(t.actors.get(w.mover).pilot))
            return new Notice(w.token,w.mover,"",w.from,List.of(),w.left);
        return null;
    }
    static void guard(Table t,User u,Cmd q){
        if(t.party==null)return;
        var w=get(t);
        boolean pass=q.op().equals("passReaction"),attack=q.op().equals("opportunity");
        if(pass||attack&&(enabled(t)||!q.arg().isEmpty())){
            Actor a=t.actors.get(q.actor());
            check(w!=null&&t.pending==null&&!t.party.held()&&w.token.equals(q.arg())
                &&w.choices.containsKey(q.actor())&&handles(t,a,u.id(),u.gm()),"反應已結束或不是你的機會");
            if(attack)check(w.choices.get(a.id).contains(q.index())&&w.available(t,a,t.actors.get(w.mover))
                &&w.crosses(t,a,q.index())&&w.from.equals(t.live.get(w.mover)),"借機攻擊的目標或武器已變更");
            return;
        }
        if(w==null||w.choices.isEmpty()||t.pending!=null)return;
        check(Set.of("roll","check","chat","throw","passReaction","promptMode","stop","release","cardPrint","cardIssue","dieGive").contains(q.op()),
            "等待借機攻擊，反應者可按 B 略過");
    }
    static void answered(Table t,String id){
        var w=get(t);if(w!=null)w.choices.remove(id);
    }
}
