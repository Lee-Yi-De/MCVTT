package star;

import java.util.*;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import static star.Client.*;
import static star.Table.*;
import static star.CardAlbum.*;

/** Named rows instead of simulated slots. Nothing rests on the cursor. */
final class AlbumScreen extends Screen {
    private final Hand hand;
    private int x,y,w,page,slot=-1,pending;
    private boolean pack,error;
    private String note="";
    private List<ItemStack> saved=List.of(),looseCards=List.of();
    private List<Integer> slots=List.of();
    private View shown;
    private final List<ItemStack> icons=new ArrayList<>();
    private static final int ROWS=4;
    AlbumScreen(Hand hand){super(Text.literal("角卡冊"));this.hand=hand;}
    public boolean shouldPause(){return false;}
    public void renderBackground(DrawContext g,int mx,int my,float dt){}
    private PlayerInventory inventory(){return mc().player.getInventory();}
    private int heldSlot(){return hand==Hand.OFF_HAND?PlayerInventory.OFF_HAND_SLOT:inventory().selectedSlot;}
    private boolean held(){return mc().player!=null&&mc().player.isAlive()&&heldSlot()==slot&&inventory().getStack(slot).isOf(ITEM);}
    private void refresh(){setFocused(null);clearChildren();init();}
    private void flip(boolean toPack){pack=toPack;page=0;note="";refresh();}
    private int pages(){return Math.max(1,((pack?slots.size():saved.size())+ROWS-1)/ROWS);}
    private boolean moved(){
        var inv=inventory();var now=loose(inv);
        if(!slots.equals(now)||!ItemStack.stacksEqual(saved,cards(inv.getStack(slot))))return true;
        for(int i=0;i<now.size();i++)if(!ItemStack.areEqual(looseCards.get(i),inv.getStack(now.get(i))))return true;
        return false;
    }
    public void tick(){
        if(!held()){close();return;}
        if(pending>0&&--pending==0)reply("尚未收到回覆，請確認背包後再試",true);
        else if(shown!=view||moved())refresh();
    }
    void reply(String message,boolean bad){
        note=message;error=bad;pending=0;
        if(!held()){close();return;}
        if(!bad&&pack&&loose(inventory()).isEmpty()){pack=false;page=0;}
        refresh();
    }
    private void move(int mode,int index){
        if(!held()||pending>0)return;
        if(moved()){reply("角卡已更新，請重新選擇",true);return;}
        Cmd request=CardAlbum.request(inventory(),slot,mode,index);
        pending=100;note="正在整理角卡…";error=false;refresh();send(G.toJson(request));
    }
    private void use(String id,boolean play){
        if(!held()||pending>0||view==null)return;
        var a=view.get(id);
        if(moved()||!view.can(a)||view.obscured(a)){reply("角色資料已變動，請重新選擇",true);return;}
        if(play){
            boolean active=id.equals(view.playing.get(view.me));
            send(G.toJson(new Cmd(active?"unplay":"playPack",view.rev,id,0,0,0,0,"","")));
        }else{
            selected=id;var desk=new Desk();desk.home=this;mc().setScreen(desk);desk.go(9);
        }
    }
    private void button(String label,int dx,int dy,int width,boolean enabled,boolean highlight,String tip,Runnable go){
        String trimmed=textRenderer.trimToWidth(label,width-7);
        var b=new ButtonWidget(x+dx,y+dy,width,19,Text.literal(trimmed),ignored->go.run(),supplier->supplier.get()){
            protected void renderWidget(DrawContext g,int mx,int my,float dt){
                int l=getX(),t=getY(),r=l+getWidth();
                boolean hot=active&&(isHovered()||isFocused());
                g.fill(l,t,r,t+19,!active?0xff25252b:hot?0xff704051:highlight?0xff5d2735:0xff343342);
                g.drawBorder(l,t,getWidth(),19,hot?0xffffdb91:highlight?0xffb28b5a:0xff555263);
                g.drawCenteredTextWithShadow(textRenderer,getMessage(),l+getWidth()/2,t+5,!active?0x98939b:highlight?Desk.gold:Desk.ink);
            }
        };
        b.active=enabled;
        b.setTooltip(Tooltip.of(Text.literal(trimmed.equals(label)?tip:label+"\n"+tip)));
        addDrawableChild(b);
    }
    protected void init(){
        if(mc().player==null)return;
        boolean first=slot<0;
        if(first)slot=heldSlot();
        if(!held())return;
        x=(width-Math.min(width-16,388))/2;w=width-2*x;y=(height-224)/2;
        var inv=inventory();saved=cards(inv.getStack(slot));slots=loose(inv);
        looseCards=slots.stream().map(i->inv.getStack(i).copy()).toList();
        icons.clear();shown=view;
        if(first)pack=saved.isEmpty()&&!slots.isEmpty();
        page=Math.min(page,pages()-1);
        boolean free=pending==0,space=saved.size()<LIMIT;
        int half=(w-22)/2;
        button("冊內  "+saved.size()+" / "+LIMIT,8,29,half,free,!pack,"隨身死亡保留的角卡",()->flip(false));
        button("背包  "+slots.size()+" 張",14+half,29,half,free,pack,"只列出未收好的角卡",()->flip(true));
        var list=pack?looseCards:saved;
        for(int row=0;row<ROWS&&row+page*ROWS<list.size();row++){
            int ix=row+page*ROWS,dy=60+row*26;
            var s=list.get(ix);icons.add(s);
            String id=RoleCard.link(s);Actor a=view==null||id.isEmpty()?null:view.get(id);
            boolean visible=a!=null&&!view.obscured(a),canOpen=visible&&view.can(a);
            boolean canPlay=canOpen&&!a.npc&&a.owner.equals(view.me);
            String label=id.isEmpty()?"空白角卡":!visible?"已綁定的角卡":(a.npc?"怪物 · ":"")+a.title();
            if(pack){
                int pos=slots.get(ix);
                String location=pos==PlayerInventory.OFF_HAND_SLOT?"副手":pos<9?"快捷 "+(pos+1):"背包 "+(pos+1);
                button(location+"  ·  "+label,30,dy,w-117,free&&space,false,"按名稱也可以收進冊",()->move(PUT,pos));
                button(space?"收進冊":"已滿",w-82,dy,74,free&&space,true,"保留卡片綁定與手繪卡面",()->move(PUT,pos));
            }else{
                int nameWidth=w-(canPlay?167:105);
                button(label+(canOpen?"  ·  開卡":""),30,dy,nameWidth,free&&canOpen,false,
                    canOpen?"開啟完整角色表":id.isEmpty()?"取出後手持右鍵，輸入名字建角":"需要取得角色權限才能開卡",()->use(id,false));
                if(canPlay){
                    boolean active=id.equals(view.playing.get(view.me));
                    button(active?"恢復本人":"扮演",w-133,dy,60,free,!active,"角卡留在冊內，使用原有扮演權限",()->use(id,true));
                }
                button("取出",w-69,dy,61,free,false,"移回背包，滿格時留在冊裡",()->move(TAKE,ix));
            }
        }
        if(pages()>1){
            button("上頁",8,168,40,free&&page>0,false,"上一頁",()->{page--;refresh();});
            button("下頁",90,168,40,free&&page+1<pages(),false,"下一頁",()->{page++;refresh();});
        }
        if(!slots.isEmpty()){
            int room=LIMIT-saved.size();
            button(!space?"冊子已滿":room>=slots.size()?"全部收好":"收前 "+room+" 張",w-161,168,87,free&&space,true,
                "按快捷列、背包、副手順序收卡，其他物品留在原位",()->move(ALL,0));
        }
        button("完成",w-69,168,61,true,false,"回到世界",this::close);
    }
    public void render(DrawContext g,int mx,int my,float dt){
        if(!held())return;
        g.fill(0,0,width,height,0x880a0a11);g.fill(x,y,x+w,y+224,0xff1c1e27);
        g.fill(x,y,x+w,y+24,0xff602133);g.drawBorder(x,y,w,224,0xffb89b69);
        g.drawTextWithShadow(textRenderer,"角卡冊",x+11,y+8,Desk.gold);
        g.drawTextWithShadow(textRenderer,"隨身保留  ·  僅限角卡",x+w-125,y+8,0xfff2e0c4);
        if(icons.isEmpty()){
            g.drawCenteredTextWithShadow(textRenderer,pack?"背包裡沒有散卡":"冊裡還沒有角卡",x+w/2,y+91,Desk.gold);
            g.drawCenteredTextWithShadow(textRenderer,pack||slots.isEmpty()?"紙＋墨囊合成空白角卡":"點背包選卡，或按下方「全部收好」",x+w/2,y+110,Desk.muted);
        }
        for(int i=0;i<icons.size();i++)g.drawItem(icons.get(i),x+9,y+61+i*26);
        if(pages()>1)g.drawCenteredTextWithShadow(textRenderer,(page+1)+" / "+pages(),x+69,y+173,Desk.muted);
        String tip=note.isEmpty()?(pack?"散卡會隨身上物品掉落。點「收進冊」保護角卡。":"建角、畫卡面或召喚怪物時，請先取出手持。"):note;
        int yy=y+195;
        for(var line:textRenderer.wrapLines(Text.literal(tip),w-20)){
            g.drawText(textRenderer,line,x+10,yy,!note.isEmpty()&&error?Desk.rose:Desk.sea,false);
            if((yy+=11)>y+209)break;
        }
        super.render(g,mx,my,dt);
    }
}
