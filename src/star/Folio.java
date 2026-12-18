package star;
import java.nio.file.*;
import java.util.*;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import static java.lang.Math.*;
import static star.Client.*;
import static star.Desk.*;
import static star.Table.*;

/** Physical card UI. All state mutations travel through the same server authority as the desk. */
final class Folio {
    final Desk d;
    final PixelPad paint;
    final Wardrobe look;
    int hand,side,edit;
    String missing="",draftFor="";
    byte[] draft;
    Identifier preview;
    boolean ooc;
    Folio(Desk screen){d=screen;paint=new PixelPad(d,this);look=new Wardrobe(d);}
    ItemStack stack(){return hand==0?mc().player.getMainHandStack():mc().player.getOffHandStack();}
    boolean held(){return stack().isOf(RoleCard.ITEM);}
    void reset(){look.reset();edit=0;draft=null;preview=null;draftFor="";missing="";ooc=false;}
    void inspect(){
        if(!held())hand=1-hand;
        if(!held())hand=0;
    }
    void cycle(int dir){
        var list=view.actors.stream().filter(b->view.can(b)&&!view.obscured(b)).toList();
        if(list.isEmpty()){d.go(1);return;}
        reset();d.choose(list.get(Math.floorMod(list.indexOf(d.a)+dir,list.size())));d.go(9);
    }
    void openEdit(int i){
        edit=i;d.field.setText(switch(i){case 1->d.a.name;case 2->d.a.intro;default->"";});
        d.field.setMaxLength(i==2?160:24);d.focusInput();
    }
    void load(Path path){
        try{
            check(view.can(d.a)&&!view.obscured(d.a),"先選擇自己控制的公開角色");
            check(d.page!=11,"請從角卡的立繪頁匯入圖片");
            var bytes=CardArt.load(path);
            if(d.page!=10){d.go(10);side=d.a.layout;}d.confirm="";
            draft=bytes;draftFor=d.a.id;preview=CardArt.texture(draft);
            tell("本機預覽 · 按發布才會上傳");
        }catch(Exception e){tell(e instanceof IllegalArgumentException?e.getMessage():"圖片讀取失敗，請使用 PNG 或 JPG");}
    }
    boolean key(int k,int flags){
        if(d.page==11&&paint.key(k,flags))return true;
        if(k!=256)return false;
        if(d.page==9&&edit==0)return false;
        if(d.page==10&&draft!=null&&!d.confirm.equals("discard")){d.confirm="discard";tell("立繪尚未發布，再按 Esc 放棄");return true;}
        if(d.page==11&&paint.dirty&&!d.confirm.equals("discard")){d.confirm="discard";tell("畫板尚未套用，再按 Esc 放棄");return true;}
        reset();d.go(9);return true;
    }
    void draw(){
        if(d.page==12){look.draw();return;}
        if(d.page==11){paint.draw();return;}
        if(d.page==10){studio();return;}
        d.sheet.draw();
    }
    void wrap(String s,int x,int y,int w,int limit){
        for(var line:mc().textRenderer.wrapLines(Text.literal(s),w)){
            if(y+10>limit){d.hover=s;break;}
            d.g.drawTextWithShadow(mc().textRenderer,line,x,y,ink);y+=12;
        }
    }
    void studio(){
        Actor a=d.a;int w=d.width,h=d.bottom;
        if(a==null||view.obscured(a)){reset();d.go(1);return;}
        boolean own=view.can(a),pending=draft!=null&&a.id.equals(draftFor);
        d.btn("‹ 返回角卡",10,30,71,()->{reset();d.go(9);});
        d.label(a.name+" · "+(pending?"尚未發布":"角色立繪"),87,34,w-177,pending?gold:sea);
        if(own)d.btn("Skin 與體型",w-87,30,77,sea,true,look::open);
        int size=min((h-55)*3/4,w/2-18),height=size*4/3;
        int x=side==0?10:side==1?w-size-10:(w-size)/2,tx=side==0?x+size+12:10,tw=side==2?x-18:w-size-32;
        d.box(x-1,51,size+2,height+2,0xffc5944c);d.box(x,52,size,height,0xff172d40);
        Identifier tex=pending?preview:CardArt.portrait(a);
        if(tex!=null)CardArt.show(d.g,tex,x,52,size,height);
        else d.label(a.portrait.isEmpty()?"尚無立繪":"讀取中…",x+5,55+height/2,size-10,muted);
        int y=54;
        if(own){
            int q=tw/3;
            for(int i=0;i<3;i++){int k=i;d.btn(new String[]{"靠左","靠右","置中"}[i],tx+q*i,y,q-2,sea,k==side,()->side=k);}
            d.btn("選擇本機圖片",tx,y+20,tw,blue,true,()->{
                try{Path p=CardArt.chooseFile();if(p!=null)load(p);}catch(Exception|LinkageError ex){tell("請直接將 PNG 或 JPG 拖入視窗");}
            });
            d.btn(pending?"發布立繪":"儲存位置",tx,y+40,tw,gold,true,()->{
                if(pending){if(CardArt.publish(a.id,side,draft)){draft=null;preview=null;}}
                else d.doIt("portraitSide",side);
            });
            d.btn(pending?"放棄預覽":d.confirm.equals("erase")?"確認移除":"移除立繪",tx,y+60,tw,rose,false,()->{
                if(pending){draft=null;preview=null;}
                else if(d.confirm.equals("erase")){d.doIt("portraitClear",side);d.confirm="";}else d.confirm="erase";
            });
            y+=83;
            if(h>213){
                String info="拖入 PNG 或 JPG。發布後所有能看見角色的玩家都能看圖。";
                wrap(info,tx,y,tw,h-3);y+=mc().textRenderer.wrapLines(Text.literal(info),tw).size()*12+6;
            }
        }
        if(side==2){tx=x+size+8;tw=w-tx-10;y=56;}
        if(y+12<h){d.label("HP "+a.hp+"/"+a.max+"   AC "+a.ac,tx,y,tw,sea);wrap(a.intro,tx,y+16,tw,h-1);}
        d.input("可在此自由擲骰",ZoneChat.audience(scope),()->d.type("roll"));
    }
}
