package star;

import java.util.*;
import java.util.function.Consumer;
import static star.Table.*;

/** A player's spell companion is a controlled NPC, never a new player identity or a DM grant. */
final class Summons {
    static final String[] FORMS={"靈狼","狐狸","靈兔","蝙蝠"};
    static boolean owned(Actor a,String id){return a!=null&&a.companion&&a.npc&&a.owner.equals(id);}
    static boolean controls(Actor a,String id,boolean gm){return a!=null&&a.npc&&(gm||owned(a,id));}
    static Actor find(Collection<Actor> actors,String id){
        for(Actor a:actors)if(owned(a,id))return a;
        return null;
    }
    static boolean recognizes(Action f){
        if(f.kind!=5||!"spell".equals(CharBuilder.section(f)))return false;
        String s=f.name.strip().toLowerCase(Locale.ROOT);
        return f.note.contains("[召喚]")||s.contains("召喚")||s.contains("召唤")||s.contains("魔寵")||
            s.contains("魔宠")||s.startsWith("summon ")||s.startsWith("conjure ")||
            s.startsWith("find familiar")||s.startsWith("find steed")||s.startsWith("find greater steed");
    }
    static Actor template(int form,Actor caster){
        check(form>=0&&form<FORMS.length,"請重選召喚物外形");
        Actor ally=Adventure.blank(FORMS[form],caster.owner);
        ally.npc=ally.companion=true;ally.team=caster.team;
        ally.hp=ally.max=8;ally.ac=12;ally.speed=form==3?1:6;ally.fly=form==3?6:0;
        ally.intro="通用召喚物範例，能力、持續時間與行動依團內約定。";
        Action f=Catalog.act("撲擊",0,0,1,1,"1d4",12,0,-1);
        f.hit=3;f.strike=1;ally.actions.add(f);
        return ally;
    }
    static Actor cast(Table t,User u,Cmd q,Consumer<Actor> place){
        check("companion".equals(q.op())&&q.rev()==t.rev&&t.pending==null,"請先完成結算或重新選擇法術");
        if(t.party!=null)t.party.guard(t,u,q);
        Actor a=t.actors.get(q.actor());
        check(a!=null&&!a.npc&&u.id().equals(a.owner)&&a==t.role(u.id(),u.gm()),"請先扮演自己的角色");
        check(q.index()>=0&&q.index()<a.actions.size(),"請重新選擇法術");
        Action f=a.actions.get(q.index());
        check(f.name.equals(q.text())&&recognizes(f)&&q.arg()!=null,"請選擇有 [召喚] 備註的敘事法術");
        int level=Casting.parse(f,q.arg());
        check(!a.dead&&!a.has("昏迷")&&Casting.ready(a,f)&&(level==0||a.slots[level]>0),"角色無法行動、法術尚未準備或資源不足");
        boolean combat=t.order.contains(a.id);
        if(combat)check(a.conscious()&&(t.current().equals(a.id)||f.cost==2)&&!a.spent(f.cost),"請等待自己的回合或可用動作");
        else check(t.order.isEmpty(),"請用本場參戰的角色召喚");
        Actor old=find(t.actors.values(),u.id());
        check(old==null||old.body.isEmpty()&&!old.enrolled&&!t.secret(old)&&!t.order.contains(old.id)&&!Fights.elsewhere(t,old.id),
            "請先讓原夥伴退出先攻並收回");
        Actor ally=template(q.x(),a);
        t.issuing=u.id();
        var lines=new ArrayList<>(t.log);
        var fresh=new ArrayList<>(t.fresh);
        t.fresh.clear();
        try {
            if(old==null)t.add(ally,0,0);
            else {
                ally.id=old.id;ally.x=old.x;ally.z=old.z;
                ally.validate();t.actors.put(ally.id,ally);
            }
            check(t.snapshot().getBytes(java.nio.charset.StandardCharsets.UTF_8).length<359600,"角色資料已滿，請先精簡內容");
            // The world checks space, dimension and the raycast before spawning.
            place.accept(ally);
            check(!ally.body.isEmpty(),"無法放置召喚物");
        }catch(RuntimeException ex){
            if(old==null)t.actors.remove(ally.id);
            else t.actors.put(old.id,old);
            t.log.clear();t.log.addAll(lines);t.fresh.clear();t.fresh.addAll(fresh);
            throw ex;
        }
        if(level>0)a.slots[level]--;
        if(f.left>0)f.left--;
        if(combat)a.spend(f.cost);
        if(f.focus){t.pruneEffects(a.id);a.states.add("專注");a.concentrating=f.name;}
        t.info(a.title()+" 使用 "+f.name+(level==0?"":" · "+level+" 環")+"，召喚 "+ally.name);
        t.history.clear();t.rev++;
        return ally;
    }
}
