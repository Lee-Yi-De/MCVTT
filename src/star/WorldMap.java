package star;

import java.util.*;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.Heightmap;
import static java.lang.Math.*;
import static star.Client.*;
import static star.Zones.*;
import static star.Desk.*;
import static star.Adventure.Spot;

/** A north-up, local survey. Only already loaded client surfaces are sampled. */
final class WorldMap extends Screen {
    static Atlas atlas=new Atlas("",List.of(),List.of());
    static String track="";
    static int timer;
    static final int[] colors={0x995de4bc,0x9992a6ff,0x99eaa869,0x99e983ab};
    final List<Hit> clicks=new ArrayList<>();
    final Map<Cell,int[]> tiles=new HashMap<>();
    final boolean locate;
    int radius=6,offset,mx,my,side,left,top,unit;
    long refresh;
    DrawContext g;
    Cell center;
    WorldMap(boolean locate){super(Text.literal("小地圖 · RP 空間"));this.locate=locate;}
    public boolean shouldPause(){return false;}
    static void open(boolean locate){
        if(view==null||mc().player==null)return;
        mc().setScreen(new WorldMap(locate));
        timer=0;ZoneChat.request("atlas","","");
    }
    static void clear(){track="";timer=0;atlas=new Atlas("",List.of(),List.of());}
    static boolean allowed(Pin p){
        var a=view==null?null:view.get(p.actor());
        return a!=null&&!view.obscured(a)&&a.npc&&!a.body.isEmpty()&&(view.can(a)||a.owner.equals(view.me));
    }
    static Pin tracked(){return atlas.pins().stream().filter(p->track.equals(p.actor())&&allowed(p)).findFirst().orElse(null);}
    static void receive(Atlas data){
        atlas=data;
        if(!track.isEmpty()&&tracked()==null){track="";ZoneChat.notice("已停止追蹤召喚物");}
    }
    static void pulse(){
        if(view==null||mc().player==null)return;
        boolean map=mc().currentScreen instanceof WorldMap;
        if((map||!track.isEmpty())&&++timer>=20){
            timer=0;ZoneChat.request(map?"atlas":"track","","");
        }
    }
    static String details(Pin p){
        var a=mc().player;var s=p.spot();
        if(!ZoneChat.cell().dim().equals(s.dim()))return s.dim().replace("minecraft:","");
        double dx=s.x()+.5-a.getX(),dz=s.z()+.5-a.getZ();
        int dy=s.y()-a.getBlockY();
        return Zones.bearing(dx,dz,a.getYaw())+" "+round(hypot(dx,dz))+" 格"+(dy==0?"":dy>0?" ↑"+dy:" ↓"+(-dy));
    }
    static void hud(DrawContext g){
        if(track.isEmpty()||mc().currentScreen!=null||mc().player==null||view==null)return;
        Pin p=tracked();if(p==null)return;
        String text=(p.live()?"追蹤 ":"上次 ")+view.get(p.actor()).title()+"  ·  "+details(p)+"  ·  E → 地圖停止";
        var tr=mc().textRenderer;
        text=tr.trimToWidth(text,g.getScaledWindowWidth()-16);
        g.fill(4,46,tr.getWidth(text)+12,62,0xde191d29);
        g.drawTextWithShadow(tr,text,8,50,p.live()?gold:muted);
    }
    void label(String s,int x,int y,int w,int c){g.drawTextWithShadow(textRenderer,textRenderer.trimToWidth(s,w),x,y,c);}
    void button(String name,int x,int y,int w,int c,Runnable run){
        var hit=new Hit(x,y,w,17,run);clicks.add(hit);
        g.fill(x,y,x+w,y+17,hit.at(mx,my)?0xff425465:0xff2c3444);
        g.drawCenteredTextWithShadow(textRenderer,textRenderer.trimToWidth(name,w-4),x+w/2,y+4,c);
    }
    public boolean mouseClicked(double x,double y,int b){
        if(b==0)for(var h:clicks)if(h.at(x,y)){h.task().run();return true;}
        return super.mouseClicked(x,y,b);
    }
    public boolean keyPressed(int k,int scan,int mods){
        if(mc().options.inventoryKey.matchesKey(k,scan)||Client.open.matchesKey(k,scan)){close();return true;}
        return super.keyPressed(k,scan,mods);
    }
    public void renderBackground(DrawContext d,int x,int y,float f){}
    int[] sample(Cell cell){
        var world=mc().world;int bx=cell.x()*16,bz=cell.z()*16;
        if(!world.isChunkLoaded(new BlockPos(bx,0,bz)))return new int[0];
        int[] out=new int[16];
        for(int i=0;i<16;i++){
            int x=bx+2+(i%4)*4,z=bz+2+(i/4)*4;
            int h=world.getTopY(Heightmap.Type.WORLD_SURFACE,x,z)-1;
            var pos=new BlockPos(x,h,z);
            int color=world.getBlockState(pos).getMapColor(world,pos).color;
            out[i]=color==0?0xff344257:0xff000000|(((color>>16&255)*6/10+31)<<16)|(((color>>8&255)*6/10+34)<<8)|((color&255)*6/10+41);
        }
        return out;
    }
    void dot(int x,int z,int color,int size){
        int px=left+(int)floor(((x+.5)/16-center.x()+radius)*unit);
        int py=top+(int)floor(((z+.5)/16-center.z()+radius)*unit);
        if(px<left||py<top||px>=left+side||py>=top+side)return;
        g.fill(px-size-1,py-size-1,px+size+2,py+size+2,0xff171920);
        g.fill(px-size,py-size,px+size+1,py+size+1,color);
    }
    public void render(DrawContext d,int x,int y,float dt){
        if(view==null||mc().player==null){close();return;}
        g=d;mx=x;my=y;clicks.clear();center=ZoneChat.cell();
        int size=radius*2+1;
        unit=max(4,min(min(height-61,width-147),390)/size);
        side=unit*size;
        int panel=min(191,width-side-19);
        left=(width-side-panel-9)/2;top=(height-side+3)/2;
        int u=left+side+8,b=max(27,top-4),bottom=height-25;
        d.fill(0,0,width,height,0xf3181b24);
        d.fill(0,0,width,23,0xff55202a);
        label(locate?"召喚物定位":"小地圖   /   北 ↑",9,7,width-174,gold);
        button("−",width-158,3,21,gold,()->radius=min(12,radius+2));
        button("＋",width-134,3,21,gold,()->radius=max(2,radius-2));
        button("返回遊戲",width-108,3,100,ink,this::close);
        long now=System.currentTimeMillis();
        if(now>refresh||tiles.size()>750){refresh=now+5000;tiles.clear();}
        int budget=24;
        int ox=center.x()-radius,oz=center.z()-radius;
        d.fill(left,top,left+side,top+side,0xff354052);
        for(int j=0;j<size;j++)for(int i=0;i<size;i++){
            Cell cell=new Cell(center.dim(),ox+i,oz+j);
            int[] pixels=tiles.get(cell);
            if(pixels==null&&budget>0){budget--;tiles.put(cell,pixels=sample(cell));}
            if(pixels==null)continue;
            for(int k=0;k<pixels.length;k++){
                int a=k%4,c=k/4;
                d.fill(left+i*unit+a*unit/4,top+j*unit+c*unit/4,left+i*unit+(a+1)*unit/4,top+j*unit+(c+1)*unit/4,pixels[k]);
            }
        }
        boolean over=x>=left&&y>=top&&x<left+side&&y<top+side;
        int hx=(x-left)/unit+ox,hz=(y-top)/unit+oz;
        var tip=new ArrayList<Text>();
        if(atlas.dim().equals(center.dim()))for(var a:atlas.areas()){
            int x1=max(ox,a.x()),z1=max(oz,a.z()),x2=min(ox+size,a.endX()+1),z2=min(oz+size,a.endZ()+1);
            if(x1>=x2||z1>=z2)continue;
            int c=colors[Math.floorMod(a.name().hashCode(),colors.length)];
            int ax=left+(x1-ox)*unit,az=top+(z1-oz)*unit;
            d.fill(ax,az,left+(x2-ox)*unit,top+(z2-oz)*unit,c);
            if(unit>=7)d.drawBorder(ax+1,az+1,(x2-x1)*unit-1,(z2-z1)*unit-1,c|0xff000000);
            if(over&&a.has(hx,hz))tip.addFirst(Text.literal("RP 空間 · "+a.name()).withColor(c&0xffffff));
        }
        for(int i=0;i<=size;i++){
            int n=i*unit;
            d.fill(left+n,top,left+n+1,top+side+1,0xff000000);
            d.fill(left,top+n,left+side+1,top+n+1,0xff000000);
        }
        var pins=atlas.pins().stream().filter(WorldMap::allowed).toList();
        for(var p:pins){
            Spot s=p.spot();if(!s.dim().equals(center.dim()))continue;
            dot(s.x(),s.z(),p.live()?0xffffba4a:0xffaaaaaa,2);
            if(over&&Math.floorDiv(s.x(),16)==hx&&Math.floorDiv(s.z(),16)==hz)
                tip.add(Text.literal(view.get(p.actor()).title()+" · "+(p.live()?"現在":"上次")+" "+s.x()+" "+s.y()+" "+s.z()));
        }
        dot(mc().player.getBlockX(),mc().player.getBlockZ(),0xffffffff,2);
        if(over)d.drawBorder(left+(hx-ox)*unit+1,top+(hz-oz)*unit+1,unit-1,unit-1,0xffffffff);
        label("白 自己   金 召喚物   灰 未載入",left,top+side+5,side,ink);
        var target=ZoneChat.target();
        String here=target!=null?target.name():ZoneChat.local().isEmpty()?"尚未進入 RP 空間":"重疊空間 · 請選擇";
        label(here,u,b+3,panel,gold);
        if(target!=null){
            button("場內發文",u,b+18,panel/2-1,sea,()->ZoneChat.post(false));
            button("場外聊天",u+panel/2+1,b+18,panel-panel/2-1,blue,()->ZoneChat.post(true));
        }else label("走入彩色區塊，按 T 發文",u,b+21,panel,ink);
        button("RP 空間 · 選擇或建立",u,b+38,panel,gold,ZoneChat::open);
        int row=b+60;
        label("我的召喚物  ·  點選追蹤",u,row+1,panel,sea);
        int per=max(1,(bottom-row-34)/30);
        offset=max(0,min(offset,max(0,pins.size()-per)));
        if(pins.isEmpty()){
            label("目前沒有可定位的召喚物",u,row+20,panel,muted);
            label("DM 手冊 → 領卡 → 召喚",u,row+35,panel,muted);
        }
        for(int i=offset;i<min(offset+per,pins.size());i++){
            Pin p=pins.get(i);var pos=p.spot();int yy=row+15+(i-offset)*30;
            button((p.live()?"":"上次 · ")+view.get(p.actor()).title()+"  "+details(p),u,yy,panel,track.equals(p.actor())?sea:gold,()->{
                if(allowed(p)){track=p.actor();close();}
            });
            label("XYZ  "+pos.x()+"  "+pos.y()+"  "+pos.z(),u+2,yy+18,panel-2,muted);
        }
        if(pins.size()>per){
            button("‹",u,bottom-18,28,ink,()->offset=max(0,offset-per));
            button("›",u+panel-28,bottom-18,28,ink,()->offset=min(pins.size()-1,offset+per));
            label((offset+1)+"–"+min(pins.size(),offset+per)+" / "+pins.size(),u+34,bottom-14,panel-65,ink);
        }
        if(!track.isEmpty())button("停止追蹤",u,bottom+1,panel,rose,()->track="");
        else label("區塊 "+(over?hx:center.x())+", "+(over?hz:center.z()),u,bottom+5,panel,muted);
        if(!tip.isEmpty()){
            int limit=max(2,min(12,(height-35)/12));
            if(tip.size()>limit){tip.set(limit-1,Text.literal("還有 "+(tip.size()-limit+1)+" 筆 · 在區內按 T 選擇"));}
            d.drawTooltip(textRenderer,tip.subList(0,min(limit,tip.size())),x,y);
        }
    }
}
