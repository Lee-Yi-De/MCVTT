package star;
import net.fabricmc.fabric.api.client.screen.v1.*;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ChatScreen;
import static star.Client.*;
import static star.Table.*;
import static star.Desk.*;
import java.util.*;

final class DiceTray {
    boolean expanded,physical;int count=1,bonus,hoverX,hoverY;
    final List<Desk.Hit> hits=new ArrayList<>();
    static void register(){
        ScreenEvents.AFTER_INIT.register((client,screen,w,h)->{
            if(screen instanceof net.minecraft.client.gui.screen.ingame.InventoryScreen||
               screen instanceof net.minecraft.client.gui.screen.ingame.CreativeInventoryScreen){
                if(view!=null)Screens.getButtons(screen).add(net.minecraft.client.gui.widget.ButtonWidget.builder(
                    net.minecraft.text.Text.literal("小地圖 · RP 空間"),b->WorldMap.open(false))
                    .dimensions(w/2-50,Math.max(1,(h-166)/2-((screen instanceof net.minecraft.client.gui.screen.ingame.InventoryScreen)?22:51)),100,18).build());
                return;
            }
            if(!(screen instanceof ChatScreen))return;
            if(view!=null)for(var elem:screen.children())
                if(elem instanceof net.minecraft.client.gui.widget.TextFieldWidget text)
                    text.setWidth(Math.min(text.getWidth(),w-(w>=410?242:204)));
            var tray=new DiceTray();
            ScreenEvents.afterRender(screen).register((s,g,x,y,dt)->{if(view!=null)tray.render(g,s.width,s.height,x,y,false);});
            ScreenMouseEvents.allowMouseClick(screen).register((s,x,y,b)->view==null||!tray.press(x,y,b));
        });
    }
    boolean press(double x,double y,int button){
        if(button==0)for(var h:hits)if(h.at(x,y)){h.task().run();return true;}
        if(expanded){expanded=false;return true;}return false;
    }
    void btn(DrawContext g,String label,int x,int y,int w,int color,Runnable run){
        var b=new Desk.Hit(x,y,w,16,run);hits.add(b);
        g.fill(x,y,x+w,y+16,b.at(hoverX,hoverY)?0xff3c5b6c:0xff20364a);
        g.drawCenteredTextWithShadow(mc().textRenderer,label,x+w/2,y+4,color);
    }
    void roll(int sides){
        if(view==null)return;
        if(physical)send(G.toJson(new Cmd("dieGive",view.rev,"",0,0,sides,0,"","")));
        else mc().setScreen(new RollDialog(mc().currentScreen,"roll","",0,"自由擲骰",count+"d"+sides+(bonus==0?"":sign(bonus)),null));
        expanded=false;
    }
    void render(DrawContext g,int width,int height,int mx,int my,boolean desk){
        hits.clear();hoverX=mx;hoverY=my;
        int bx=width-(desk?117:42),by=height-(desk?24:17);
        g.getMatrices().push();g.getMatrices().translate(0,0,420);
        btn(g,expanded?"收起":"骰子",bx,by,36,gold,()->expanded=!expanded);
        if(!desk){
            int tail=bx-3;
            boolean local=ZoneChat.active();
            var z=ZoneChat.target();
            if(z!=null){
                int ww=width>=410?46:34;
                for(int i=1;i>=0;i--){
                    boolean side=i==1,chosen=ZoneChat.inside()&&ZoneChat.ooc==side;
                    int unread=ZoneChat.unread(z.id(),side);
                    tail-=ww;
                    String tab=(width>=410?(side?"場外":"場內"):(side?"外":"內"));
                    btn(g,ZoneChat.badge(tab,unread),tail,by,ww,side?0xffb7d8ff:sea,()->ZoneChat.post(side));
                    if(chosen){
                        int c=side?0xff82c6ff:0xff61edbc;
                        g.drawBorder(tail,by,ww,16,c);g.fill(tail,by+14,tail+ww,by+16,c);
                    }
                    tail-=2;
                }
                int plain=width>=410?39:30;
                btn(g,"一般",tail-plain,by,plain,!local?gold:muted,()->{
                    if(local)ZoneChat.select("",false);else NativeChat.cycle();
                });
                if(!local)g.fill(tail-plain,by+14,tail,by+16,0xffffd171);
                tail-=plain+2;
            }else{
                int sw=width>=410?79:50,fw=width>=410?49:42;
                btn(g,mc().textRenderer.trimToWidth(local?"已離區":NativeChat.speaker(),sw-4),tail-sw,by,sw,local?rose:ink,()->{
                    if(local)ZoneChat.open();else NativeChat.cycle();
                });
                tail-=sw+2;
                btn(g,local?"一般":NativeChat.filter<0?"看全部":"看"+CHANNEL[NativeChat.filter],tail-fw,by,fw,blue,()->{
                    if(local)ZoneChat.select("",false);else NativeChat.next();
                });
                tail-=fw+2;
            }
            int zw=width>=410?53:45;
            btn(g,"RP 空間",tail-zw,by,zw,ZoneChat.unread.isEmpty()?gold:sea,ZoneChat::open);
            if(!expanded){
                String msg=local?(ZoneChat.inside()?ZoneChat.zone().name()+"  /  "+(ZoneChat.ooc?"場外 · 玩家":"場內 · 角色"):"已離區，暫停送出"):
                    z!=null?"一般 · "+NativeChat.speaker()+"   /   點場內或場外加入 "+z.name():
                    ZoneChat.local().isEmpty()?"E 小地圖   /   RP 空間可建立頻道":"空間重疊，點 RP 空間選擇";
                msg=mc().textRenderer.trimToWidth(msg,width-15);
                int tx=width-8-mc().textRenderer.getWidth(msg);
                g.fill(tx-4,by-16,width-4,by-2,0xee171f2b);
                g.drawTextWithShadow(mc().textRenderer,msg,tx,by-13,local?(ZoneChat.ooc?0xffb7d8ff:sea):gold);
            }
        }
        if(expanded){
            int x=width-296,y=by-80;
            g.fill(x-5,y-5,x+294,y+77,0xff0d1a2b);g.drawBorder(x-5,y-5,299,82,0xffb39156);
            btn(g,"直接擲骰",x,y,71,physical?muted:sea,()->physical=false);
            btn(g,"領取實體骰",x+74,y,82,physical?sea:muted,()->physical=true);
            btn(g,"公式",x+159,y,47,gold,()->{
                expanded=false;mc().setScreen(new FormulaScreen(mc().currentScreen));
            });
            if(!physical)btn(g,ZoneChat.audience(scope)+" ›",x+209,y,80,gold,()->scope=(scope+1)%4);
            else g.drawTextWithShadow(mc().textRenderer,"右鍵公開擲",x+218,y+4,gold);
            for(int i=0;i<Die.SIDES.length;i++){
                int side=Die.SIDES[i];btn(g,"d"+side,x+i*41,y+20,39,Die.color(side),()->roll(side));
            }
            if(physical)g.drawTextWithShadow(mc().textRenderer,"點骰子放進背包，可重複使用。",x+4,y+50,muted);
            else{
                btn(g,"−",x,y+43,21,ink,()->count=Math.max(1,count-1));
                btn(g,count+" 顆",x+23,y+43,47,ink,()->count=1);
                btn(g,"+",x+72,y+43,21,ink,()->count=Math.min(40,count+1));
                btn(g,"−",x+100,y+43,21,ink,()->bonus=Math.max(-99,bonus-1));
                btn(g,"加值 "+sign(bonus),x+123,y+43,65,ink,()->bonus=0);
                btn(g,"+",x+190,y+43,21,ink,()->bonus=Math.min(99,bonus+1));
                btn(g,"重設",x+219,y+43,70,muted,()->{count=1;bonus=0;});
                g.drawTextWithShadow(mc().textRenderer,"點骰子調整本次加值，保留輸入中的文字。",x,y+64,muted);
            }
        }
        g.getMatrices().pop();
    }
}
