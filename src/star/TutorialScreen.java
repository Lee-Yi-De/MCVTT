package star;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;
import static star.TutorialPages.PER_GROUP;

/** Task-based, paginated manuals. The same article can be opened from an item
 * or from a menu, without discarding the menu's current state. */
final class TutorialScreen extends Screen {
    private final Screen parent;
    private final List<String> topics, groups;
    private final List<List<Line>> sheets=new ArrayList<>();
    private int x,y,w,h,leading,group,part;
    private int topic=-1;
    private record Line(int step, OrderedText words) {}

    TutorialScreen(Screen parent,List<String> pages){
        super(Text.literal(pages==TutorialPages.DM?"DM 手冊":"玩家手冊"));
        this.parent=parent;
        topics=pages;
        groups=pages==TutorialPages.DM?TutorialPages.DM_GROUPS:TutorialPages.PLAYER_GROUPS;
    }
    @Override public boolean shouldPause(){return false;}
    @Override public void renderBackground(DrawContext g,int mx,int my,float dt){}
    @Override public void close(){
        if(topic>=0)index(group);
        else leave();
    }
    private void leave(){client.setScreen(parent);}
    private String name(int id){
        String entry=topics.get(id);
        return entry.substring(0,entry.indexOf('\n'));
    }
    private void index(int next){topic=-1;part=0;group=next;refresh();}
    private void article(int next,int side){
        topic=next;group=next/PER_GROUP;part=side;refresh();
    }
    private void refresh(){setFocused(null);clearChildren();init();}
    private void turn(int by){
        if(topic<0){
            int next=group+by;
            if(next>=0&&next<groups.size())index(next);
        }else if(part+by>=0&&part+by<sheets.size()){
            part+=by;refresh();
        }else if(topic+by>=0&&topic+by<topics.size()){
            article(topic+by,by>0?0:Integer.MAX_VALUE);
        }
    }
    @Override public boolean keyPressed(int key,int scan,int mods){
        if(key==GLFW.GLFW_KEY_PAGE_UP||key==GLFW.GLFW_KEY_PAGE_DOWN){
            turn(key==GLFW.GLFW_KEY_PAGE_UP?-1:1);return true;
        }
        if(key==GLFW.GLFW_KEY_HOME){index(group);return true;}
        return super.keyPressed(key,scan,mods);
    }
    private static String binding(KeyBinding key,String fallback){
        return key==null?fallback:key.getBoundKeyLocalizedText().getString();
    }
    private String withKeys(String s){
        return s.replace("{V}",binding(Client.open,"V"))
            .replace("{G}",binding(Client.aimKey,"G"))
            .replace("{B}",binding(Client.quickKey,"B"))
            .replace("{T}",binding(client==null||client.options==null?null:client.options.chatKey,"T"));
    }
    private void paginate(){
        sheets.clear();
        int capacity=Math.max(1,(h-91)/leading);
        List<Line> page=new ArrayList<>();
        sheets.add(page);
        String[] lines=topics.get(topic).split("\n");
        for(int n=1;n<lines.length;n++){
            var wrapped=textRenderer.wrapLines(Text.literal(withKeys(lines[n])),w-54);
            // Move a whole instruction to the next page when it would fit there.
            if(!page.isEmpty()&&page.size()+wrapped.size()>capacity&&wrapped.size()<=capacity){
                page=new ArrayList<>();sheets.add(page);
            }
            for(int i=0;i<wrapped.size();i++){
                if(page.size()>=capacity){page=new ArrayList<>();sheets.add(page);}
                page.add(new Line(i==0||page.isEmpty()?n:0,wrapped.get(i)));
            }
        }
        part=Math.clamp(part,0,sheets.size()-1);
    }
    @Override protected void init(){
        w=Math.min(432,width-16);h=Math.min(302,height-12);
        x=(width-w)/2;y=(height-h)/2;leading=textRenderer.fontHeight+5;
        if(topic<0){
            int col=(w-16)/groups.size(),row=(h-87)/PER_GROUP;
            for(int i=0;i<groups.size();i++){
                int k=i;
                new Link(groups.get(i),9+col*i,34,col-2,21,k==group,()->index(k));
            }
            for(int i=0;i<PER_GROUP;i++){
                int k=group*PER_GROUP+i;
                if(k>=topics.size())break;
                new Link(name(k),9,62+i*row,w-18,row-3,false,()->article(k,0)).number=k+1;
            }
        }else{
            paginate();
            int col=(w-16)/3;
            boolean prev=part>0,more=part+1<sheets.size(),last=!more&&topic+1==topics.size();
            new Link(prev?"‹ 上一頁":"‹ 上一節",9,h-30,col-2,21,false,()->turn(-1)).active=prev||topic>0;
            new Link("回目錄",9+col,h-30,col-2,21,false,()->index(group));
            new Link(last?"讀完了":more?"下一頁 ›":"下一節 ›",9+col*2,h-30,col-2,21,true,()->{
                if(last)index(group);else turn(1);
            });
        }
        new Link(parent==null?"回遊戲":"回上層",w-65,5,56,18,false,this::leave);
    }
    private final class Link extends ButtonWidget {
        final boolean accent;
        int number;
        Link(String label,int dx,int dy,int wide,int high,boolean accent,Runnable action){
            super(TutorialScreen.this.x+dx,TutorialScreen.this.y+dy,wide,high,Text.literal(label),b->action.run(),DEFAULT_NARRATION_SUPPLIER);
            this.accent=accent;
            addDrawableChild(this);
            if(textRenderer.getWidth(label)>wide-48&&wide>100)setTooltip(Tooltip.of(Text.literal(label)));
        }
        @Override protected void renderWidget(DrawContext g,int mx,int my,float dt){
            int l=getX(),t=getY(),wide=getWidth(),high=getHeight(),mid=t+(high-8)/2;
            boolean hot=active&&(isHovered()||isFocused());
            int bg=accent?(hot?0xfff3d69f:0xffdeb977):hot?0xff55404b:0xff302f39;
            int ink=!active?0xff89848a:accent?0xff302024:Desk.ink;
            g.fill(l,t,l+wide,t+high,bg);
            g.drawBorder(l,t,wide,high,hot?0xffffdf9e:accent?0xfff1cb85:0xff554d50);
            if(number>0){
                String prefix=number<10?"0"+number:""+number;
                g.drawTextWithShadow(textRenderer,prefix,l+9,mid,Desk.gold);
                g.fill(l+27,t+5,l+28,t+high-5,0xff756250);
                g.drawTextWithShadow(textRenderer,textRenderer.trimToWidth(getMessage().getString(),wide-54),l+35,mid,ink);
                g.drawTextWithShadow(textRenderer,"›",l+wide-14,mid,Desk.gold);
            }else{
                String label=textRenderer.trimToWidth(getMessage().getString(),wide-4);
                g.drawText(textRenderer,label,l+(wide-textRenderer.getWidth(label))/2,mid,ink,!accent);
            }
        }
    }
    @Override public void render(DrawContext g,int mx,int my,float dt){
        g.fill(0,0,width,height,0x90080a11);
        g.fill(x,y,x+w,y+h,0xff20212b);
        g.fill(x,y,x+w,y+28,0xff5d1e2e);
        g.drawBorder(x,y,w,h,0xffb79c70);
        g.drawTextWithShadow(textRenderer,title,x+12,y+10,0xfff9e3bd);
        String section=topic<0?"目錄  /  選一個主題":groups.get(group)+"    "+(topic+1)+" / "+topics.size();
        g.drawTextWithShadow(textRenderer,textRenderer.trimToWidth(section,w-157),x+82,y+10,Desk.ink);
        if(topic<0){
            g.drawCenteredTextWithShadow(textRenderer,"按上方分類找教學，點標題看步驟",x+w/2,y+h-16,Desk.sea);
        }else{
            g.drawTextWithShadow(textRenderer,textRenderer.trimToWidth(name(topic),w-80),x+12,y+38,Desk.gold);
            if(sheets.size()>1)g.drawTextWithShadow(textRenderer,(part+1)+" / "+sheets.size()+" 頁",x+w-61,y+38,Desk.muted);
            g.fill(x+11,y+51,x+w-11,y+52,0xff655652);
            int top=y+59;
            for(Line line:sheets.get(part)){
                if(line.step>0){
                    g.fill(x+12,top-2,x+27,top+10,0xff633141);
                    g.drawCenteredTextWithShadow(textRenderer,""+line.step,x+19,top,Desk.gold);
                }
                g.drawText(textRenderer,line.words,x+35,top,Desk.ink,false);
                top+=leading;
            }
        }
        super.render(g,mx,my,dt);
    }
}
