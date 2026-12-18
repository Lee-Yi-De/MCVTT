package star;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.*;
import static star.Client.*;
import static star.Table.*;

/** Read from the same server-filtered view as the original journal. No second transcript. */
final class ReportScreen extends Screen {
    static final DateTimeFormatter TIME=DateTimeFormatter.ofPattern("HH:mm:ss");
    static int unread;
    final ZoneScreen parent;
    int filter,offset,last,count;
    List<Entry> cached;
    final List<Row> rows=new ArrayList<>();
    record Row(OrderedText text,int color,int shade){}
    ReportScreen(ZoneScreen parent){super(Text.literal("團務戰報"));this.parent=parent;}
    static void incoming(Entry e){
        if(ZoneChat.active()&&e.channel()==2&&!(mc().currentScreen instanceof ReportScreen))unread=Math.min(120,unread+1);
    }
    void button(String label,int dx,int y,int w,Runnable fn){
        addDrawableChild(ButtonWidget.builder(Text.literal(label),b->fn.run()).dimensions(width/2-146+dx,y,w,18).build());
    }
    protected void init(){
        unread=0;cached=null;
        String[] tabs={"全部","我發起","非公開"};
        for(int i=0;i<tabs.length;i++){
            int k=i;
            button((i==filter?"◆ ":"")+tabs[i],i*68,31,65,()->{filter=k;offset=0;clearChildren();init();});
        }
        button("回 RP 空間",211,31,81,this::close);
        button("較早",0,height-32,65,()->move(1));
        button("較新",68,height-32,65,()->move(-1));
        button("最新",211,height-32,81,()->offset=0);
    }
    public void close(){mc().setScreen(view==null?null:parent);}
    public boolean shouldPause(){return false;}
    public void renderBackground(DrawContext g,int mx,int my,float tick){}
    int capacity(){return Math.max(1,(height-100)/12);}
    void move(int d){offset=Math.clamp(offset+d*Math.max(1,capacity()-1),0,last);}
    public boolean mouseScrolled(double x,double y,double h,double v){
        if(v!=0)offset=Math.clamp(offset+(v>0?3:-3),0,last);return true;
    }
    void rebuildRows(){
        if(cached!=null&&cached.equals(view.log))return;
        cached=List.copyOf(view.log);rows.clear();count=0;
        for(Entry e:view.log){
            if(!ChatRoute.report(e,view.me,filter))continue;
            boolean priv=e.to()!=null&&!e.to().isEmpty(),own=view.me.equals(e.from());
            int color=priv?0xffdcbcf6:own?0xff79dcca:Desk.ink;
            String time=TIME.format(Instant.ofEpochMilli(e.time()).atZone(ZoneId.systemDefault()));
            String msg=time+"  "+e.body();
            for(var line:textRenderer.wrapLines(Text.literal(msg),282))
                rows.add(new Row(line,color,count%2==0?0xff292d39:0xff222530));
            count++;
        }
    }
    public void render(DrawContext g,int mx,int my,float tick){
        if(view==null){close();return;}
        int x=width/2-152;
        g.fill(x,8,x+304,height-8,0xf81a1b22);g.drawBorder(x,8,304,height-16,Desk.gold);
        g.fill(x+1,9,x+303,28,0xff60232c);
        rebuildRows();
        g.drawTextWithShadow(textRenderer,"團務戰報  ·  "+count+" 則",x+9,14,Desk.gold);
        last=Math.max(0,rows.size()-capacity());offset=Math.clamp(offset,0,last);
        if(rows.isEmpty())g.drawCenteredTextWithShadow(textRenderer,"目前沒有符合的紀錄",width/2,height/2,Desk.muted);
        for(int i=0;i<Math.min(rows.size(),capacity());i++){
            Row row=rows.get(last-offset+i);int y=54+12*i;
            g.fill(x+6,y,x+298,y+12,row.shade());
            g.drawText(textRenderer,row.text(),x+10,y+2,row.color(),false);
        }
        g.drawCenteredTextWithShadow(textRenderer,offset==0?"最新":"↑ "+offset+" 行",width/2+25,height-27,Desk.gold);
        super.render(g,mx,my,tick);
    }
}
