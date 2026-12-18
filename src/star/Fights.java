package star;

import java.util.*;
import static star.Table.*;

/**
 * Only the server thread enters a fight. Reuse the existing rules with a scoped
 * order, pending action and clock. Actors and the world revision remain shared.
 * The first active fight can still be read in the original Table fields.
 */
final class Fights implements AutoCloseable {
    static final class Seat {
        List<String> order=new ArrayList<>();
        int round;
        Pending pending;
        transient int remaining;
        transient String missing="";
        String lead="";
        Seat(){}
        Seat(Table t){
            order=t.order;round=t.round;pending=t.pending;lead=t.party.lead;
            remaining=t.party.remaining;missing=t.party.missing;
        }
        void mount(Table t){
            t.order=order;t.round=round;t.pending=pending;t.party.lead=lead;
            t.party.remaining=remaining;t.party.missing=missing;
        }
        boolean contains(String id){
            return order.contains(id)||pending!=null&&(id.equals(pending.source)
                ||pending.outcomes.stream().anyMatch(r->id.equals(r.target)));
        }
    }
    static String key(Table t){
        if(t.party==null)return "";
        if(!t.party.lead.isEmpty())return t.party.lead;
        if(t.pending==null)return "";
        if(!t.pending.room.isEmpty())return t.pending.room;
        if(!t.pending.judge.isEmpty())return t.pending.judge;
        return t.party.group(t.actors.get(t.pending.source));
    }
    static Set<String> keys(Table t){
        var keys=new LinkedHashSet<>(t.others.keySet());
        String active=key(t);if(!active.isEmpty())keys.add(active);
        return keys;
    }
    static boolean elsewhere(Table t,String id){
        if(id==null||id.isEmpty())return false;
        for(Seat s:t.others.values())if(s.contains(id))return true;
        return false;
    }
    static String channel(Table t,String user){
        if(t.party==null)return "";
        if(t.others.containsKey(user)||user.equals(key(t)))return user;
        String dm=t.party.dm.getOrDefault(user,user);
        if(!t.party.lead.isEmpty()&&member(t,t.order,user))return t.party.lead;
        for(var s:t.others.values())if(member(t,s.order,user))return s.lead;
        return dm;
    }
    static boolean member(Table t,List<String> ids,String user){
        for(String id:ids){
            Actor a=t.actors.get(id);
            if(a!=null&&(user.equals(a.pilot)||user.equals(a.owner)))return true;
        }
        return false;
    }
    static Fights user(Table t,String user){return new Fights(t,channel(t,user));}
    static void eligible(Table t,Actor a,String dm){
        check(!elsewhere(t,a.id),"該角色已在其他場次");
        for(String id:List.of(a.owner,a.pilot)){
            if(id.isEmpty()||id.equals(dm))continue;
            check(!t.others.containsKey(id)&&t.others.values().stream().noneMatch(s->member(t,s.order,id)),"這位玩家正在另一場戰鬥");
        }
    }
    final Table table;
    final String previous;
    final boolean changed;
    Fights(Table t,String desired){
        table=t;previous=key(t);t.fightDepth++;
        changed=t.party!=null&&!previous.equals(desired)&&(!previous.isEmpty()||t.others.containsKey(desired));
        if(changed)select(desired);
    }
    private void select(String id){
        String k=key(table);
        if(!k.isEmpty())table.others.put(k,new Seat(table));
        var next=table.others.remove(id);
        (next==null?new Seat():next).mount(table);
    }
    public void close(){
        table.fightDepth--;
        if(changed&&previous.isEmpty()&&table.fightDepth>0)select("");
        else if(changed&&!previous.isEmpty()&&table.others.containsKey(previous))select(previous);
        else if(table.fightDepth==0&&key(table).isEmpty()&&!table.others.isEmpty())select(table.others.keySet().iterator().next());
    }
}
