package star;

import java.util.*;
import static star.Table.*;

/** Persistent, player-controlled relationships. Never restored from a combat undo. */
final class Party {
    Map<String,String> dm=new HashMap<>(),names=new HashMap<>();
    Map<String,Set<String>> bans=new HashMap<>(),invites=new HashMap<>();
    Map<String,Journal> notes=new HashMap<>();
    Set<String> prompts=new HashSet<>(),review=new HashSet<>(),auto=new HashSet<>(),approval=new HashSet<>();
    String lead="";
    transient Set<String> admins=new HashSet<>(),books=new HashSet<>();
    record Panel(String director,String lead,Set<String> blocked,Set<String> invitations,Set<String> members,
                 Set<String> controlled,Set<String> books,Map<String,String> names,Map<String,Set<String>> targets){}
    boolean blocked(String a,String b){return bans.getOrDefault(a,Set.of()).contains(b);}
    boolean apart(String a,String b){return blocked(a,b)||blocked(b,a);}
    boolean trusts(String player,String master){
        return !master.isEmpty()&&(player.equals(master)||master.equals(dm.get(player))&&!apart(player,master));
    }
    String owner(Actor a){return a.owner.isEmpty()?a.keeper:a.owner;}
    boolean controls(String id,Actor a){
        if(a==null)return false;
        if(a.owner.isEmpty())return a.keeper.isEmpty()?admins.contains(id):a.keeper.equals(id);
        return trusts(a.owner,id);
    }
    String group(Actor a){
        if(a.owner.isEmpty())return a.keeper.isEmpty()?"legacy":a.keeper;
        return dm.getOrDefault(a.owner,a.owner);
    }
    boolean target(Table t,Actor a,Actor b){
        if(a==null||b==null||Fights.elsewhere(t,a.id)||Fights.elsewhere(t,b.id)||apart(owner(a),owner(b)))return false;
        if(a==b)return true;
        if(t.order.contains(a.id)&&t.order.contains(b.id))return controls(lead,a)&&controls(lead,b);
        // Waiting for initiative: a player choosing someone as DM does not gain
        // the reciprocal power to damage that DM or another unrelated PC.
        if(!b.owner.isEmpty()&&!trusts(b.owner,owner(a)))return false;
        return group(a).equals(group(b));
    }
    Panel panel(Table t,String who,boolean gm){
        var members=new HashSet<String>();var control=new HashSet<String>();
        var targets=new HashMap<String,Set<String>>();
        var label=new LinkedHashMap<String,String>();
        var blocked=bans.getOrDefault(who,Set.of());
        var incoming=invites.getOrDefault(who,Set.of());
        if(gm)dm.forEach((k,v)->{if(trusts(k,who))members.add(k);});
        for(String k:blocked)label.put(k,names.getOrDefault(k,k));
        for(String k:incoming)label.put(k,names.getOrDefault(k,k));
        for(String k:members)label.put(k,names.getOrDefault(k,k));
        String d=dm.getOrDefault(who,"");
        if(!d.isEmpty())label.put(d,names.getOrDefault(d,d));
        for(var a:t.actors.values()){
            boolean own=!Fights.elsewhere(t,a.id)&&(who.equals(a.owner)||gm&&controls(who,a));
            if(own)control.add(a.id);
            if(own){
                var allowed=new HashSet<String>();
                for(var b:t.actors.values())if(!t.secret(b)&&target(t,a,b)&&!apart(who,owner(b)))allowed.add(b.id);
                targets.put(a.id,allowed);
            }
        }
        return new Panel(d,lead,blocked,incoming,members,control,books,label,targets);
    }
    boolean judge(Table t,String id){
        return t.pending!=null&&id.equals(t.pending.judge);
    }
    boolean visible(Entry e,String who,boolean gm){
        if(apart(who,e.from()))return false;
        if(e.readers()!=null&&(!e.readers().contains(who)||!trusts(who,e.audience())))return false;
        boolean allowed=gm&&(e.audience()!=null?who.equals(e.audience())&&trusts(e.from(),who):admins.contains(who));
        return e.visible(who,allowed);
    }
    List<Entry> lines(List<Entry> lines,String id,boolean gm){
        return lines.stream().filter(e->visible(e,id,gm)).map(e->e.readers()==null?e:
            new Entry(e.time(),e.channel(),e.from(),e.to(),e.body())).toList();
    }
    void sever(Table t,String player,String host){
        if(!host.equals(dm.get(player)))return;
        try(var fight=new Fights(t,host)){severHere(t,player,host);}
    }
    void severHere(Table t,String player,String host){
        if(!dm.remove(player,host))return;
        t.inbox.remove(player);
        if(t.pending!=null&&
          (player.equals(owner(t.actors.get(t.pending.source)))||t.pending.outcomes.stream().anyMatch(r->player.equals(owner(t.actors.get(r.target)))))){
            t.pending=null;t.info("主持授權已變更，取消未結算動作");
        }
        for(Actor a:t.actors.values())if(a.owner.equals(player)){
            if(Fights.elsewhere(t,a.id))continue;
            a.enrolled=false;
            if(lead.equals(host)&&t.order.contains(a.id))t.withdraw(a);
        }
        if(t.order.isEmpty())lead="";
        t.pruneEffects("");
    }
    void change(Table t,User u,String op,String other){
        try(var fight=Fights.user(t,u.id())){changeHere(t,u,op,other);}
    }
    void changeHere(Table t,User u,String op,String other){
        String id=u.id();
        check(!id.equals(other)&&!other.isBlank(),"請選其他玩家");
        t.issuing=id;t.fresh.clear();t.effect=null;
        switch(op){
            case "inviteDM" -> {
                check(u.gm()&&u.online().containsKey(other)&&!apart(id,other),"無法邀請這位玩家");
                var list=invites.computeIfAbsent(other,k->new HashSet<>());
                check(list.size()<40&&!trusts(other,id)&&list.add(id),"已邀請或已加入");
            }
            case "trustDM" -> {
                check(books.contains(other)&&u.online().containsKey(other)&&!apart(id,other),"對方需在線並攜帶 DM 手冊，且雙方未封鎖");
                if(t.pending!=null&&lead.isEmpty()&&Fights.key(t).equals(id))
                    check(false,"請先結算自己的動作再選擇 DM");
                String prev=dm.get(id);
                if(prev!=null&&!prev.equals(other))sever(t,id,prev);
                dm.put(id,other);invites.remove(id);
            }
            case "declineDM" -> check(invites.containsKey(id)&&invites.get(id).remove(other),"邀請已失效");
            case "revokeDM" -> {check(other.equals(dm.get(id)),"授權已變更");sever(t,id,other);}
            case "blockDM" -> {
                check(u.online().containsKey(other)||other.equals(dm.get(id))||trusts(other,id)||invites.getOrDefault(id,Set.of()).contains(other),"找不到玩家");
                bans.computeIfAbsent(id,k->new HashSet<>()).add(other);
                sever(t,id,other);sever(t,other,id);
                if(invites.containsKey(id))invites.get(id).remove(other);
                if(invites.containsKey(other))invites.get(other).remove(id);
                for(Actor a:t.actors.values())if(apart(a.owner,a.requester))a.requester="";
                if(t.pending!=null){
                    String source=owner(t.actors.get(t.pending.source));
                    if(t.pending.outcomes.stream().anyMatch(r->apart(source,owner(t.actors.get(r.target)))))t.pending=null;
                }
            }
            case "unblockDM" -> check(bans.containsKey(id)&&bans.get(id).remove(other),"未封鎖");
            default -> throw new IllegalArgumentException("關係操作錯誤");
        }
        names.put(id,u.name());if(u.online().containsKey(other))names.put(other,u.online().get(other));
        t.history.clear();t.rev++;
    }
    // Session-only countdown. Party leadership, order, pilots and pending work persist in Table.
    static final int GRACE=90;
    transient int remaining;
    transient String missing="";
    boolean held(){return !lead.isEmpty()&&!books.contains(lead);}
    int seconds(){return held()?(lead.equals(missing)?remaining:GRACE):0;}
    boolean holdingAction(Table t){
        return held()&&t.pending!=null&&(lead.equals(t.pending.judge)||t.order.contains(t.pending.source));
    }
    void resetClock(){missing="";remaining=0;}
    // Called once per 20 server ticks. Losing the book suspends privileges immediately.
    boolean presence(Table t){
        if(lead.isEmpty()){resetClock();return false;}
        if(!held()){
            boolean resumed=lead.equals(missing);
            resetClock();
            if(!resumed)return false;
            event(t,"DM 已回來，從原回合繼續");return true;
        }
        if(!lead.equals(missing)){
            missing=lead;remaining=GRACE;
            event(t,"等待原 DM 攜帶手冊返回 · 保留先攻 90 秒");return true;
        }
        if(--remaining>0)return false;
        String old=lead;
        var pending=holdingAction(t)?null:t.pending;
        t.issuing=old;t.fresh.clear();t.info("等待 DM 逾時，解除先攻");
        stopped(t);t.pending=pending;return true;
    }
    private void event(Table t,String body){
        t.fresh.clear();t.issuing=lead;t.info(body);t.rev++;
    }
    void exitHold(Table t,User user,Cmd q){
        try(var fight=Fights.user(t,user.id())){exitHere(t,user,q);}
    }
    void exitHere(Table t,User user,Cmd q){
        check(held()&&q.rev()==t.rev,"保留狀態已更新，請重新確認");
        Actor a=t.actors.get(q.actor());
        check(a!=null&&t.order.contains(a.id)&&!a.npc&&a.owner.equals(user.id())&&a.pilot.equals(user.id()),"只能退出本人正在扮演的角色");
        t.fresh.clear();t.issuing=user.id();
        if(t.pending!=null&&(a.id.equals(t.pending.source)||t.pending.outcomes.stream().anyMatch(r->a.id.equals(r.target)))){
            t.pending=null;t.info("退出者涉及待裁定動作，已取消該次動作");
        }
        t.withdraw(a);t.pruneEffects("");t.history.clear();t.rev++;
        t.info(a.title()+" 自行退出先攻，保留 DM 授權");
        if(t.order.isEmpty()){lead="";resetClock();}
    }
    void guardHold(Table t,Cmd q){
        if(!held())return;
        String op=q.op();
        if(Set.of("roll","check","chat","throw","dieGive","cardPrint","cardIssue","playPack","play").contains(op))return;
        boolean locked=t.order.contains(q.actor())||Set.of("start","beginLive","joinCombat","release","group","undo","stop","next","scene","newScene","demo","adventure").contains(op);
        boolean ruling=holdingAction(t)&&Set.of("commit","reject","decide","saveAll","saveAnswer").contains(op);
        check(!locked&&!ruling,"等待原 DM 返回，先攻暫停");
    }
    void guard(Table t,User u,Cmd q){
        guardHold(t,q);Opportunity.guard(t,u,q);
        String id=u.id(),op=q.op();Actor a=t.actors.get(q.actor());
        if(!t.others.isEmpty()){
            check(!Set.of("undo","paint","anchor","demo","adventure","newScene","scene","strict","start","move","use").contains(op),"其他團仍在戰鬥，無法使用全世界工具");
            check(!Fights.elsewhere(t,q.actor())||Set.of("chat","roll","dieGive","throw","cardIssue","cardPrint","cardClear","unplay","hero","cardCreate","template","cardImport","myImport","submit","withdraw","beginLive","next","stop","saveAll","commit","reject","decide").contains(op),"這名角色正在另一場戰鬥");
        }
        if(op.equals("beginLive"))check(t.others.values().stream().noneMatch(s->Fights.member(t,s.order,id)),"你已在另一場戰鬥中");
        switch(op){
            case "chat" -> {if(q.index()==3)check(!apart(id,q.arg()),"無法私訊");}
            case "cardAsk","cardWithdraw" -> check(a!=null&&!apart(id,a.owner),"無法申請");
            case "cardAccept","cardDecline" -> check(a!=null&&id.equals(a.owner)&&!apart(id,q.arg()),"由角色本人處理交接");
            case "approve","decline" -> check(t.inbox.values().stream().anyMatch(s->s.key().equals(q.arg())&&trusts(s.sender(),id)),"玩家尚未授權");
            case "group" -> {for(String key:q.text().strip().split(",",-1))check(!Fights.elsewhere(t,key)&&controls(id,t.actors.get(key)),"名單中有未授權的角色");}
            case "stop","joinCombat","release" -> {
                check(lead.equals(id)||op.equals("release")&&lead.isEmpty(),"由本場 DM 操作");
                if(!op.equals("stop"))check(controls(id,a),"尚未授權");
            }
            case "next" -> check(lead.equals(id)||!t.order.isEmpty()&&id.equals(t.actors.get(t.current()).owner),"請由當前玩家或本場 DM 操作");
            case "saveAll","commit","decide","reject" -> check(judge(t,id),"由本次裁定的 DM 操作");
            case "saveAnswer" -> check(a!=null&&(id.equals(a.owner)||judge(t,id)),"無權代擲");
            case "hide" -> check(controls(id,a)&&a.npc,"僅可隱藏自己的怪物");
            case "owner","remove" -> {
                check(a!=null&&controls(id,a)&&(a.owner.isEmpty()||id.equals(a.owner)),"無法移除或轉交他人角色");
                if(op.equals("owner"))check(!a.npc&&(q.arg().isEmpty()||trusts(q.arg(),id)),"接收者尚未授權或為怪物卡");
            }
            case "undo" -> {
                check(u.gm()&&!t.history.isEmpty(),"沒有可復原的操作");
                Snapshot before=G.fromJson(t.history.getLast(),Snapshot.class);
                check((lead.isEmpty()||lead.equals(id))&&(before.leader()==null||before.leader().isEmpty()||before.leader().equals(id))
                    &&t.actors.values().stream().allMatch(b->controls(id,b))
                    &&before.frame().actors().values().stream().allMatch(b->controls(id,b))
                    &&t.inbox.keySet().stream().allMatch(k->trusts(k,id))
                    &&before.inbox().keySet().stream().allMatch(k->trusts(k,id)),"復原會影響未授權角色，已取消");
            }
            case "paint","anchor","demo","adventure","newScene","scene","strict","start","move","use" ->
                check(admins.contains(id)&&t.actors.values().stream().allMatch(b->controls(id,b))&&
                    t.inbox.keySet().stream().allMatch(k->trusts(k,id)),"舊版全世界工具需要管理員及所有角色授權");
            case "promptMode","passReaction","hero","cardCreate","cardImport","myImport","submit","withdraw","roll","beginLive","newPage","pageTitle","pageBody","pageSecret","publish","dropPage","review","autoSave","admission","import","template","stage","npc","cardIssue","dieGive","throw","paintItem","cardClear","unplay" -> {}
            default -> {
                check(a!=null&&controls(id,a),"請先取得這位玩家的 DM 授權，或選自己的角色與怪物");
                if(op.equals("play")||op.equals("playPack"))check(id.equals(a.owner),"請選自己的玩家角色");
            }
        }
    }
    void validate(Table t){
        check(dm!=null&&names!=null&&bans!=null&&invites!=null&&notes!=null&&lead!=null&&prompts!=null&&review!=null&&auto!=null&&approval!=null,"團務資料缺漏");
        for(var e:dm.entrySet())check(e.getValue()!=null&&!e.getKey().equals(e.getValue())&&!apart(e.getKey(),e.getValue()),"授權資料錯誤");
        check(t.order.isEmpty()==lead.isEmpty(),"主持回合資料錯誤");
        for(Actor a:t.actors.values())check(a.keeper!=null,"怪物控制者資料缺漏");
        for(var j:notes.values())check(j!=null&&j.pages!=null&&j.pages.size()<=40,"手札資料錯誤");
    }
    void stopped(Table t){
        Opportunity.clear(t);
        resetClock();
        for(String key:t.order){
            Actor a=t.actors.get(key);
            a.enrolled=false;a.pilot="";a.resetTurn();
        }
        t.order.clear();t.round=0;
        t.pending=null;t.pruneEffects("");lead="";t.history.clear();t.rev++;
    }
}
