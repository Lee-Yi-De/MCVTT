package star;
import java.util.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import static star.Host.*;
import static star.Table.*;
import static star.Zones.*;

final class ZoneServer {
    static final Map<String,Cell> anchors=new HashMap<>(),last=new HashMap<>();
    static void clear(){anchors.clear();last.clear();}
    static void leave(String id){anchors.remove(id);last.remove(id);}
    static Cell pos(ServerPlayerEntity p){return Cell.of(dim(p),p.getBlockX(),p.getBlockZ());}
    static void update(MinecraftServer s){
        for(var p:s.getPlayerManager().getPlayerList()){
            if(!ServerPlayNetworking.canSend(p,Wire.ID))continue;
            var id=p.getUuidAsString();Cell c=pos(p);
            if(c.equals(last.put(id,c)))continue;
            send(p,"Z"+G.toJson(table.zones.list(id,c,anchors.get(id))));
        }
    }
    static void handle(ServerPlayerEntity p,String json){
        String who=p.getUuidAsString(),by=p.getGameProfile().getName();Cell c=pos(p);
        var zones=table.zones;var server=p.getServer();
        try{
            Request q=G.fromJson(json,Request.class);
            switch(q.op()){
                case "rp","ooc","diceRp","diceOoc" -> {
                    var z=zones.get(q.id());
                    check(z.contains(c),"已離開RP 空間，未送出");
                    boolean ooc=q.op().equals("ooc")||q.op().equals("diceOoc");
                    Message msg;
                    if(q.op().startsWith("dice")){
                        msg=rollHere(table,Persona.user(p,online(server)),z,ooc,G.fromJson(q.text(),Cmd.class));
                    }else{
                        Actor role=table.role(who,gm(p));
                        String speaker=!ooc&&role!=null?role.title()+" ("+by+")":by;
                        msg=new Message(z.id(),ooc,"["+z.name()+" · "+(ooc?"場外":"場內")+"] "+speaker+"  "+clean(q.text(),240));
                    }
                    deliver(server,who,c,msg);
                    return;
                }
                case "mark" -> {check(c.equals(q.pos()),"位置改變，請重新選角");anchors.put(who,c);}
                case "cancel" -> anchors.remove(who);
                case "create","single" -> {
                    boolean single=q.op().equals("single");
                    check(c.equals(q.pos())&&(single?!anchors.containsKey(who):q.first()!=null&&q.first().equals(anchors.get(who))),"角落已變更，請重新確認");
                    var z=zones.create(who,by,q.text(),single?c:anchors.get(who),c);
                    anchors.remove(who);changed(server);send(p,"K"+z.id());return;
                }
                case "rename","delete" -> {
                    zones.edit(who,q.id(),q.text(),q.op().equals("delete"));changed(server);
                    send(p,"N"+(q.op().equals("delete")?"已刪除RP 空間":"已更新RP 空間名稱"));return;
                }
                case "atlas","track" -> {
                    send(p,"A"+G.toJson(Zones.atlas(table,who,gm(p),c,q.op().equals("atlas"))));return;
                }
                case "list" -> {}
                default -> throw new IllegalArgumentException("無效的RP 空間操作");
            }
        }catch(RuntimeException error){
            send(p,"N"+(error instanceof IllegalArgumentException?error.getMessage():"RP 空間操作失敗"));
        }
        last.remove(who);update(server);
    }
    static void deliver(MinecraftServer server,String who,Cell origin,Message msg){
        var zones=table.zones;
        var z=zones.get(msg.zone());
        String packet="J"+G.toJson(msg);
        for(var other:server.getPlayerManager().getPlayerList()){
            String id=other.getUuidAsString();Cell target=pos(other);
            if(!ServerPlayNetworking.canSend(other,Wire.ID)||!z.hears(origin,who,target,id,table.party))continue;
            if(!target.equals(last.get(id))){
                send(other,"Z"+G.toJson(zones.list(id,target,anchors.get(id))));
                last.put(id,target);
            }
            send(other,packet);
        }
    }
    static void changed(MinecraftServer s){dirty=true;last.clear();update(s);}
}
