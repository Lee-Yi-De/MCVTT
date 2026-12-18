package star;
import com.google.gson.*;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import static star.Table.*;

/** Upgrade in memory only. Preserve the last pre-upgrade save separately. */
final class Storage {
    static void validate(Frame f){
        check(f!=null&&f.actors()!=null&&f.order()!=null&&f.terrain()!=null&&f.dim()!=null,"缺少棋局欄位");
        check(f.actors().size()<=40&&f.actors().keySet().containsAll(f.order())&&new HashSet<>(f.order()).size()==f.order().size(),"先攻順序錯誤");
        check(f.terrain().clouds().length()<=Terrain.N*Terrain.N&&f.terrain().walls().length()<=Terrain.N*Terrain.N,"地圖超出邊界");
        for(var item:f.actors().entrySet()){
            Actor a=item.getValue();
            check(item.getKey().equals(a.id)&&Terrain.valid(a.x,a.z)&&a.owner!=null&&a.skin!=null&&a.slots!=null&&a.slots.length==10,"棋子資料錯誤");
            check(a.requester!=null&&a.intro!=null&&a.portrait!=null&&(a.portrait.isEmpty()||Artwork.valid(a.portrait))&&a.layout>=0&&a.layout<=2,"角卡立繪欄位錯誤");
            check(!f.terrain().blocked(a.x,a.z),"角色在牆內");
            check(!f.order().contains(a.id)||!a.hidden&&!f.terrain().dark(a.x,a.z),"隱藏棋子在先攻順序中");
            if(!a.conscious())a.focusOff();
            Actor copy=G.fromJson(G.toJson(a),Actor.class);copy.validate();
            for(int i=1;i<=9;i++)check(a.slots[i]>=0&&a.slots[i]<=a.cap[i],"剩餘法術位超出範圍");
        }
    }
    static Table parse(String json){
        var root=JsonParser.parseString(json).getAsJsonObject();
        int schema=root.has("schema")?root.get("schema").getAsInt():1;
        check(schema>=1&&schema<=10,"無法讀取此版本的戰局");
        for(String name:List.of("actors","order","log","skins","dim","rev"))check(root.has(name),"缺少欄位 "+name);
        Table t=G.fromJson(root,Table.class);t.schema=10;
        check(t.zones!=null,"缺少RP 空間資料");t.zones.validate();
        check(t.cardRecipients!=null&&t.log!=null&&t.skins!=null&&t.scenes!=null&&t.scene!=null&&t.journal!=null&&t.inbox!=null,"缺少存檔資料");
        for(var item:t.inbox.entrySet()){
            Submission s=item.getValue();
            check(item.getKey().equals(s.sender())&&s.sheet().owner.equals(s.sender())&&!s.sheet().npc,"送審者資料錯誤");
            s.sheet().validate();
        }
        validate(t.frame());
        if(t.party!=null)t.party.validate(t);
        t.scenes.replaceAll((key,raw)->{
            Frame frame=G.fromJson(raw,Frame.class);validate(frame);
            return schema<8?G.toJson(frame):raw;
        });
        check(t.scenes.size()<=11&&!t.scenes.containsKey(t.scene),"場景索引錯誤");
        check(t.others!=null&&t.others.size()<=40,"多團場次資料錯誤");
        check(t.others.isEmpty()||t.party!=null&&!Fights.key(t).isEmpty()&&!t.others.containsKey(Fights.key(t)),"重複或缺少主持場次");
        pending(t,schema);
        var occupied=new HashSet<>(t.order);
        var pilots=new HashSet<String>();
        for(String id:t.order){String p=t.actors.get(id).pilot;if(!p.isEmpty())check(pilots.add(p),"操控者重複");}
        for(String k:List.copyOf(t.others.keySet())){
            Fights.Seat seat=t.others.get(k);
            check(!k.isBlank()&&seat!=null&&seat.order!=null&&seat.lead!=null&&
                (seat.order.isEmpty()?seat.pending!=null&&seat.lead.isEmpty():seat.round>0&&k.equals(seat.lead)),"分團主持錯誤");
            for(String id:seat.order){
                Actor a=t.actors.get(id);
                check(a!=null&&!t.secret(a)&&occupied.add(id),"跨團先攻重複或角色不存在");
                if(!a.pilot.isEmpty())check(pilots.add(a.pilot),"跨團操控者重複");
            }
            try(var scope=new Fights(t,k)){
                pending(t,schema);
                check(k.equals(Fights.key(t)),"場次與主持不符");
            }
        }
        for(var e:t.log)check(e.channel()>=0&&e.channel()<CHANNEL.length&&e.body()!=null&&e.to()!=null&&e.from()!=null,"日誌格式錯誤");
        return t;
    }
    static void pending(Table t,int schema){
        if(t.pending!=null){
            Actor src=t.actors.get(t.pending.source);
            check(src!=null&&t.pending.index>=0&&t.pending.index<src.actions.size(),"待裁定的動作不存在");
            Action spell=src.actions.get(t.pending.index);
            if(schema<4)t.pending.castSlot=spell.slot;
            int level=t.pending.castSlot;
            check(level==0&&spell.slot==0||spell.slot>0&&level>=spell.slot&&level<=9&&src.slots[level]>0,"待裁定的施法環位錯誤");
            Pending job=t.pending;
            if(t.party!=null&&job.room.isEmpty())job.room=Fights.key(t);
            if(job.opportunity)check(melee(spell)&&t.order.contains(src.id)&&job.outcomes.size()==1&&t.current().equals(job.outcomes.getFirst().target),"借機攻擊資料錯誤");
            check(job.token!=null&&!job.token.isBlank()&&!job.outcomes.isEmpty(),"待結算資料不完整");
            check(!job.focusStage||schema>=5&&job.waiting(),"專注豁免狀態錯誤");
            var seen=new HashSet<String>();
            for(Result r:job.outcomes){
                Actor target=t.actors.get(r.target);
                check(target!=null&&seen.add(r.target),"待裁定的目標不存在或重複");
                if(r.focusRoll!=null||job.focusStage&&r.waiting){
                    check(job.focusStage&&r.waiting==(r.focusRoll==null)&&needsFocus(job,spell,target,r),"專注請求無效");
                }
            }
            check(!Fights.elsewhere(t,src.id)&&job.outcomes.stream().noneMatch(r->Fights.elsewhere(t,r.target)),"跨場待裁定動作");
        }
    }
    static Table load(Path folder)throws IOException{
        Files.createDirectories(folder);
        Path file=folder.resolve("campaign.json");
        if(!Files.exists(file))return new Table();
        String json=Files.readString(file);
        Table t=parse(json);
        JsonObject root=JsonParser.parseString(json).getAsJsonObject();
        int previous=root.has("schema")?root.get("schema").getAsInt():1;
        if(previous<t.schema){
            Path pre=folder.resolve(previous==1?"campaign-v010.original.json":previous==2?"campaign-v020.original.json":"campaign-schema"+previous+".original.json");
            if(!Files.exists(pre))Files.copy(file,pre);
        }
        return t;
    }
    static void replace(Path dest,String text)throws IOException{
        Files.createDirectories(dest.getParent());
        Path tmp=dest.resolveSibling(dest.getFileName()+".tmp");
        Files.writeString(tmp,text);
        try{Files.move(tmp,dest,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}
        catch(AtomicMoveNotSupportedException ex){Files.move(tmp,dest,StandardCopyOption.REPLACE_EXISTING);}
    }
    static void save(Path folder,Table t)throws IOException{
        Path dest=folder.resolve("campaign.json");
        if(Files.exists(dest))Files.copy(dest,folder.resolve("campaign.bak"),StandardCopyOption.REPLACE_EXISTING);
        // A relationship change can trigger a save from an observer's empty scope.
        if(Fights.key(t).isEmpty()&&!t.others.isEmpty()){
            try(var scope=new Fights(t,t.others.keySet().iterator().next())){replace(dest,G.toJson(t));}
        }else replace(dest,G.toJson(t));
    }
}
