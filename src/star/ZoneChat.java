package star;
import java.util.*;
import net.minecraft.client.gui.hud.ChatHud;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.*;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.text.Text;
import static star.Client.*;
import static star.Zones.*;

/** The selected region and its OOC tab each have their own Minecraft ChatHud. */
public final class ZoneChat {
    static ListView list=new ListView(List.of(),Set.of(),null);
    static String selectedZone="",draftName="";
    static boolean ooc;
    record Key(String id,boolean ooc){}
    static final Map<Key,ChatHud> histories=new HashMap<>();
    static final Map<Key,Integer> unread=new HashMap<>();
    static void clear(){list=new ListView(List.of(),Set.of(),null);histories.clear();unread.clear();ReportScreen.unread=0;draftName="";selectedZone="";ooc=false;}
    static Cell cell(){
        var p=mc().player;
        return Cell.of(p.getWorld().getRegistryKey().getValue().toString(),p.getBlockX(),p.getBlockZ());
    }
    static List<Zone> local(){
        var here=cell();
        return list.zones().stream().filter(z->list.here().contains(z.id())&&z.contains(here)).toList();
    }
    static Zone target(){
        if(inside())return zone();
        var all=local();return all.size()==1?all.getFirst():null;
    }
    static void post(boolean side){
        var z=target();
        if(z==null){open();return;}
        select(z.id(),side);
        if(!(mc().currentScreen instanceof ChatScreen))mc().setScreen(new ChatScreen(""));
    }
    static boolean active(){return !selectedZone.isEmpty();}
    static Key current(){return new Key(selectedZone,ooc);}
    static Zone zone(){return list.zones().stream().filter(z->z.id().equals(selectedZone)).findFirst().orElse(null);}
    static boolean inside(){return list.here().contains(selectedZone)&&zone()!=null&&zone().contains(cell());}
    static ChatHud hud(Key k){return histories.computeIfAbsent(k,key->new ChatHud(mc()));}
    public static ChatHud alternate(ChatHud caller){
        if(!active()||mc().inGameHud==null||caller!=mc().inGameHud.getChatHud()||mc().player==null)return null;
        return hud(current());
    }
    public static void wipe(ChatHud caller){
        if(mc().inGameHud!=null&&caller==mc().inGameHud.getChatHud()){histories.clear();unread.clear();ReportScreen.unread=0;}
    }
    static void notice(String text){
        if(mc().player!=null)mc().player.sendMessage(Text.literal(text).withColor(Desk.gold),true);
        if(mc().currentScreen instanceof ZoneScreen s)s.note=text;
    }
    static void select(String id,boolean side){
        selectedZone=id;ooc=side;if(id.isEmpty())ReportScreen.unread=0;unread.remove(current());
        if(active())hud(current()).resetScroll();
    }
    static void refresh(ListView data){
        var prev=list;boolean layout=!prev.zones().equals(data.zones())||!prev.here().equals(data.here())||!java.util.Objects.equals(prev.first(),data.first());
        list=data;if(list.first()==null)draftName="";
        histories.keySet().removeIf(k->!data.here().contains(k.id()));
        unread.keySet().removeIf(k->!data.here().contains(k.id()));
        if(active()&&prev.here().contains(selectedZone)&&!data.here().contains(selectedZone))
            notice("已離開 RP 空間 · 暫停發言，按 T 切換頻道");
        else for(var z:data.zones())if(data.here().contains(z.id())&&!prev.here().contains(z.id())){
            notice("進入 "+z.name()+" · 按 T 選場內或場外");break;
        }
        if(layout&&mc().currentScreen instanceof ZoneScreen s)s.rebuild();
    }
    static void receive(Message msg){
        if(!list.here().contains(msg.zone()))return;
        var k=new Key(msg.zone(),msg.ooc());
        hud(k).addMessage(Text.literal(msg.text()).withColor(msg.die()?0xffffd080:msg.ooc()?0xffbfcef0:0xff89ecd0));
        if(!k.equals(current()))unread.compute(k,(key,count)->bumpUnread(count==null?0:count));
    }
    static int unread(Key key){return unread.getOrDefault(key,0);}
    static int unread(String id,boolean side){return unread(new Key(id,side));}
    static int unreadTotal(){return totalUnread(unread.values());}
    static Channel nextUnread(){
        var counts=new HashMap<Channel,Integer>();
        unread.forEach((key,count)->counts.put(new Channel(key.id(),key.ooc()),count));
        return Zones.nextUnread(list,counts,new Channel(selectedZone,ooc));
    }
    static String badge(String label,int count){return count<=0?label:label+" "+(count>99?"99+":count);}
    static void request(String op,String id,String text){
        send("Z"+Table.G.toJson(new Request(op,id,text,cell(),list.first())));
    }
    static String audience(int scope){
        if(scope!=0||!active())return Table.DICE[scope];
        return inside()?(ooc?"空間場外":"空間場內"):"已離區";
    }
    static boolean submit(Table.Cmd cmd){
        if(active()&&"0".equals(cmd.arg())&&("roll".equals(cmd.op())||"check".equals(cmd.op()))){
            if(!inside()){notice("已離區，沒有擲骰。按 T 選擇頻道");return false;}
            request(ooc?"diceOoc":"diceRp",selectedZone,Table.G.toJson(cmd));return true;
        }
        send(Table.G.toJson(cmd));return true;
    }
    static boolean route(String raw){
        if(!active())return false;
        var post=Zones.parse(raw,ooc);
        if(post==null)return false;
        String text=post.body();
        if(!inside()){notice("已在區外，訊息未送出。請先切換頻道");return true;}
        if(text.isEmpty()||text.length()>240){notice("RP 空間發言限 1 至 240 字");return true;}
        request(post.side()?"ooc":"rp",selectedZone,text);return true;
    }
    static void open(){
        String draft="";
        if(mc().currentScreen instanceof ChatScreen screen)
            for(var child:screen.children())if(child instanceof TextFieldWidget box){draft=box.getText();break;}
        mc().setScreen(new ZoneScreen(draft));request("list","","");
    }
    static void hud(DrawContext g){
        if(mc().player==null||view==null)return;
        String label="";
        if(list.first()!=null){
            var a=list.first();var b=cell();
            label=a.dim().equals(b.dim())?"框選 "+(Math.abs(a.x()-b.x())+1)+" × "+(Math.abs(a.z()-b.z())+1)+" 區塊 · T → RP 空間":"選角維度不同 · T → RP 空間";
        }else if(active())label=inside()?zone().name()+" · "+(ooc?"場外":"場內"):"已離開 RP 空間 · 發言暫停";
        else if(!unread.isEmpty())label="RP 空間 "+unreadTotal()+" 則未讀 · T → RP 空間";
        if(active()&&!unread.isEmpty())label+=" · 未讀 "+unreadTotal();
        if(active()&&ReportScreen.unread>0)label+=" · 戰報 "+ReportScreen.unread;
        if(label.isEmpty()||mc().currentScreen!=null&&!(mc().currentScreen instanceof ChatScreen))return;
        label=mc().textRenderer.trimToWidth(label,g.getScaledWindowWidth()-16);
        int x=g.getScaledWindowWidth()-mc().textRenderer.getWidth(label)-8;
        g.fill(x-4,27,g.getScaledWindowWidth()-4,42,0xdd281e29);
        g.drawTextWithShadow(mc().textRenderer,label,x,30,Desk.gold);
    }
    static void outline(WorldRenderContext ctx){
        if(list.first()==null||mc().player==null)return;
        var a=list.first();var b=cell();if(!a.dim().equals(b.dim()))return;
        var eye=ctx.camera().getPos();double y=mc().player.getY()-eye.y+.05;
        int minX=Math.min(a.x(),b.x()),minZ=Math.min(a.z(),b.z());
        int w=Math.abs(a.x()-b.x())+1,h=Math.abs(a.z()-b.z())+1;
        if(w>SIDE||h>SIDE)return;
        var lines=ctx.consumers().getBuffer(RenderLayer.getLines());
        for(int x=0;x<=w;x++){
            double u=(minX+x)*16-eye.x,v=minZ*16-eye.z;
            boolean edge=x==0||x==w;
            WorldRenderer.drawBox(ctx.matrixStack(),lines,u,y,v,u+.04,y+(edge?1:.04),v+16*h,edge?1:.2f,.85f,.45f,1);
        }
        for(int z=0;z<=h;z++){
            double u=minX*16-eye.x,v=(minZ+z)*16-eye.z;
            boolean edge=z==0||z==h;
            WorldRenderer.drawBox(ctx.matrixStack(),lines,u,y,v,u+16*w,y+(edge?1:.04),v+.04,edge?1:.2f,.85f,.45f,1);
        }
    }
}
