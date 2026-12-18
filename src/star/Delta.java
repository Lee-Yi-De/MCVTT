package star;

import java.util.*;
import java.nio.charset.StandardCharsets;
import static star.Table.*;

/** A baseline is private to one connection, after permission filtering. */
final class Delta {
    record Patch(long base,View fields,List<String> ids,List<Entry> append){}
    static final class Cache {
        long rev=-1;
        boolean gm;
        String me="",scene="",map="",pages="",inbox="";
        Map<String,String> actors=new HashMap<>();
        final Set<String> skins=new HashSet<>();
        void reset(){rev=-1;actors.clear();skins.clear();}
        String packet(View v,List<Entry> events,boolean force){
            boolean full=force||rev<0||!v.me.equals(me)||gm!=v.gm||!scene.equals(v.scene)||v.rev<=rev;
            Map<String,String> next=new LinkedHashMap<>();
            ArrayList<Actor> changes=new ArrayList<>();
            for(Actor a:v.actors){
                String json=G.toJson(a);next.put(a.id,json);
                if(!json.equals(actors.get(a.id)))changes.add(a);
            }
            String terrain=G.toJson(v.terrain),notes=G.toJson(v.pages),cards=G.toJson(v.inbox);
            long base=rev;
            String data;
            if(full)data="V"+G.toJson(v);
            else{
                View meta=new View();
                meta.prompts=v.prompts;meta.notice=v.notice;meta.party=v.party;meta.me=v.me;meta.gm=v.gm;meta.players=v.players;meta.dim=v.dim;meta.scene=v.scene;meta.scenes=v.scenes;
                meta.rev=v.rev;meta.strict=v.strict;meta.requireApproval=v.requireApproval;meta.ox=v.ox;meta.oy=v.oy;meta.oz=v.oz;meta.round=v.round;
                meta.playing=v.playing;meta.walking=v.walking;meta.autoSave=v.autoSave;meta.ask=v.ask;meta.waitingSaves=v.waitingSaves;meta.order=v.order;meta.turn=v.turn;meta.busy=v.busy;meta.pending=v.pending;meta.review=v.review;
                if(!terrain.equals(map))meta.terrain=v.terrain;
                if(!cards.equals(inbox))meta.inbox=v.inbox;
                if(!notes.equals(pages))meta.pages=v.pages;
                meta.actors=changes;
                data="D"+G.toJson(new Patch(base,meta,List.copyOf(next.keySet()),lines(events,v.me,v.gm)));
                if(data.getBytes(StandardCharsets.UTF_8).length>800000)data="V"+G.toJson(v);
            }
            actors=next;rev=v.rev;gm=v.gm;me=v.me;scene=v.scene;map=terrain;pages=notes;inbox=cards;
            return data;
        }
    }
    static List<Entry> lines(List<Entry> events,String id,boolean gm){
        return events.stream().filter(e->e.visible(id,gm)).toList();
    }
    static void append(View v,List<Entry> lines){
        if(lines.isEmpty())return;
        v.log=new ArrayList<>(v.log);v.log.addAll(lines);
        if(v.log.size()>120)v.log.subList(0,v.log.size()-120).clear();
    }
    static View merge(View old,Patch d){
        View v=d.fields;
        check(old!=null&&old.rev==d.base&&v.rev>old.rev&&v.me.equals(old.me)&&v.gm==old.gm,"重新同步棋局");
        var actors=new HashMap<String,Actor>();
        for(Actor a:old.actors)actors.put(a.id,a);
        for(Actor a:v.actors)actors.put(a.id,a);
        v.actors=new ArrayList<>();
        for(String id:d.ids){Actor a=actors.get(id);check(a!=null,"缺少棋子");v.actors.add(a);}
        if(v.terrain==null)v.terrain=old.terrain;
        if(v.inbox==null)v.inbox=old.inbox;
        if(v.pages==null)v.pages=old.pages;
        v.log=old.log;append(v,d.append);
        return v;
    }
}
