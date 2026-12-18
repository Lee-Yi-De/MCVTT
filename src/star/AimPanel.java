package star;

import java.util.*;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;
import static star.Client.*;
import static star.Table.*;
import static star.Adventure.*;

/** Pin the current world point. Recalculate membership as nearby roles move. */
final class AimPanel extends Screen {
    final Aim preview;
    final Action action;
    Spot point;
    String chosen="";
    List<String> rows=List.of();
    int page;
    ButtonWidget confirm;
    AimPanel(Aim a){
        super(Text.literal("調整落點"));
        preview=a;action=view.get(a.actor).actions.get(a.index);
        point=a.center==null?near.spots().get(a.actor):a.center;
        preview.fixed=point;
    }
    public boolean shouldPause(){return false;}
    public void renderBackground(DrawContext g,int mx,int my,float dt){}
    ButtonWidget add(String text,int x,int y,int w,Runnable click){
        return addDrawableChild(ButtonWidget.builder(Text.literal(textRenderer.trimToWidth(text,w-6)),b->click.run())
                .dimensions(12+x,height/2-104+y,w,17).build());
    }
    public void close(){
        if(preview.active()){preview.fixed=null;aim=preview;}
        mc().setScreen(null);
    }
    void shift(int x,int y,int z){
        if(!preview.active())return;
        var next=point.offset(x,y,z);
        if(near.spots().get(preview.actor).distance(next)>160)return;
        preview.fixed=point=next;chosen="";page=0;refresh();
    }
    void refresh(){clearChildren();init();}
    void recalc(){
        preview.update();
        rows=List.copyOf(preview.picked);
        if(!rows.contains(chosen))chosen="";
        if(action.shape==0&&rows.size()==1)chosen=rows.getFirst();
        page=Math.min(page,Math.max(0,(rows.size()-1)/4));
    }
    public void tick(){
        if(!preview.active()){mc().setScreen(null);tell("場景已變更，請重新瞄準");return;}
        preview.update();
        if(!preview.picked.equals(rows))refresh();
    }
    protected void init(){
        if(!preview.active())return;
        recalc();
        String[] labels={"西 −X","東 +X","下 −Y","上 +Y","北 −Z","南 +Z"};
        for(int j=0;j<6;j++){
            int delta=j%2==0?-1:1,axis=j/2;
            add(labels[j],j%2*83,35+axis*18,81,()->shift(axis==0?delta:0,axis==1?delta:0,axis==2?delta:0));
        }
        add("‹",0,91,23,()->{page--;refresh();}).active=page>0;
        add("›",141,91,23,()->{page++;refresh();}).active=(page+1)*4<rows.size();
        for(int i=0;i<4&&i+4*page<rows.size();i++){
            String id=rows.get(i+4*page);Actor b=view.get(id);
            if(b==null)continue;
            boolean friend=b.team==view.get(preview.actor).team;
            String tag=action.shape==0?(chosen.equals(id)?"● ":"○ "):"";
            var button=add(tag+(friend?"友 ":"敵 ")+b.title()+" "+b.hp+"/"+b.max,0,109+i*18,164,()->{
                if(action.shape==0){chosen=id;refresh();}
            });
            button.setTooltip(net.minecraft.client.gui.tooltip.Tooltip.of(Text.literal(b.title()+" · "+b.statusText()+" · "+id)));
        }
        add("重瞄",0,185,43,this::close);
        add("取消",45,185,42,()->mc().setScreen(null));
        confirm=add("確認落點",89,185,75,()->{
            if(!preview.active())return;
            preview.update();if(!rows.equals(preview.picked)){refresh();tell("名單變動，請重新確認");return;}
            if(!ready())return;
            RollDialog.cast(preview.actor,preview.index,point,action.shape==0?List.of(chosen):rows);
        });
    }
    boolean ready(){
        return action.shape==0?!chosen.isEmpty()&&rows.contains(chosen)&&near.spots().get(preview.actor).distance(point)<=action.range:
            preview.reason.isEmpty()&&!rows.isEmpty();
    }
    void line(DrawContext g,String text,int y,int color){
        g.drawTextWithShadow(textRenderer,textRenderer.trimToWidth(text,162),13,height/2-104+y,color);
    }
    public void render(DrawContext g,int mx,int my,float dt){
        if(!preview.active()||confirm==null)return;
        int y=height/2-109;
        g.fill(7,y,181,y+217,0xf121232e);g.drawBorder(7,y,174,217,Desk.gold);
        g.fill(8,y+1,180,y+20,0xff59222f);
        line(g,action.name+" · "+Math.round(near.spots().get(preview.actor).distance(point)*5)+" 呎",2,Desk.gold);
        line(g,"X "+point.x()+"   Y "+point.y()+"   Z "+point.z(),20,Desk.ink);
        String tag=!ready()&&!rows.isEmpty()?(action.shape==0&&rows.size()>1&&chosen.isEmpty()?"請選一名":"超出射程"):rows.size()+" 名 · "+(page+1)+"/"+Math.max(1,(rows.size()+3)/4);
        g.drawCenteredTextWithShadow(textRenderer,tag,94,y+100,ready()?Desk.sea:Desk.rose);
        confirm.active=ready();
        if(rows.isEmpty())line(g,preview.reason,112,Desk.rose);
        super.render(g,mx,my,dt);
    }
}
