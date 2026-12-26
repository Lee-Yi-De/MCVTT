package star;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.UpdateSelectedSlotC2SPacket;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import static star.Client.*;
import static star.Table.*;

/** The V landing page. Only the highlighted suggestion depends on what is in hand.
 * Each permanent destination stays in the same position as the game changes. */
final class StartScreen extends Screen {
    enum Task { SAVE, REACT, REVIEW, ACTIONS, PLAY, CHOOSE, WRITE, ALBUM, PACK, ISSUE }
    record Step(Task task, String actor, int slot, String label, String heading, String hint) {}
    private Step step;
    private int left,top,wide,tileHeight;
    private boolean host;
    private Tile primary,roles,dm,rp;
    private View lastView;
    private int ticks;

    StartScreen(){super(Text.literal("跑團首頁"));}
    public boolean shouldPause(){return false;}
    public void renderBackground(DrawContext g,int mx,int my,float dt){}
    public boolean keyPressed(int key,int scan,int mods){
        if(Client.open.matchesKey(key,scan)){close();return true;}
        return super.keyPressed(key,scan,mods);
    }
    private static boolean blank(ItemStack s){return s.isOf(RoleCard.ITEM)&&RoleCard.link(s).isEmpty();}
    private static int slot(PlayerInventory inv,boolean album){
        // Prefer a card that is already held, then one on the hotbar. Never reorder inventory.
        var main=inv.getMainHandStack();
        if(album?CardAlbum.contains(main,""):blank(main))return inv.selectedSlot;
        var off=inv.getStack(PlayerInventory.OFF_HAND_SLOT);
        if(album?CardAlbum.contains(off,""):blank(off))return PlayerInventory.OFF_HAND_SLOT;
        for(int i=0;i<PlayerInventory.getHotbarSize();i++){
            var stack=inv.getStack(i);
            if(album?CardAlbum.contains(stack,""):blank(stack))return i;
        }
        return -1;
    }
    static Step suggestion(View view,PlayerInventory inv){
        if(view.ask!=null)return new Step(Task.SAVE,view.ask.token(),-1,"繼續豁免","有一個豁免等你擲骰",view.ask.spell()+"  ·  "+AB[view.ask.ability()]+" DC "+view.ask.dc());
        if(view.notice!=null&&!view.notice.responder().isEmpty())
            return new Step(Task.REACT,view.notice.token(),-1,"選擇反應","敵人正要離開觸及範圍","選擇近戰攻擊，也能略過");
        if(view.gm&&view.pending!=null)
            return new Step(Task.REVIEW,view.pending.token,-1,"查看裁定","本團還有動作待結算",view.waitingSaves>0?"等待 "+view.waitingSaves+" 名角色擲豁免":"核對傷害與目標");
        Actor turn=view.get(view.turn),active=view.get(view.playing.get(view.me));
        if(Summons.controls(turn,view.me,view.gm)&&view.can(turn))
            return new Step(Task.ACTIONS,turn.id,-1,turn.companion?"指揮夥伴":"指揮怪物","輪到 "+turn.title(),"選擇移動或攻擊");
        if(active!=null&&view.can(active)){
            boolean fight=view.order.contains(active.id);
            String status=fight?(active==turn?"輪到你行動":"等待回合"):active.max==0?"要參戰可先設定生命":"自由活動";
            return new Step(Task.ACTIONS,active.id,-1,"隨身動作","扮演中  ·  "+active.title(),
                status+(active.max==0?"":"   HP "+active.hp+" / "+active.max));
        }
        var mine=view.actors.stream().filter(a->!a.npc&&view.me.equals(a.owner)).toList();
        if(!mine.isEmpty()){
            var a=mine.getFirst();
            if(mine.size()==1&&view.can(a)&&!view.obscured(a)&&CardAlbum.carries(inv,a.id))
                return new Step(Task.PLAY,a.id,-1,"扮演角色",a.title(),"用自己的 Minecraft 人物行動");
            return new Step(Task.CHOOSE,"",-1,"選擇角色","你有 "+mine.size()+" 名角色","切換扮演或補領實體角卡");
        }
        int card=slot(inv,false);
        if(card>=0)return new Step(Task.WRITE,"",card,"打開空白卡","先為角色取個名字",
            card==inv.selectedSlot||card==PlayerInventory.OFF_HAND_SLOT?"輸入名字就能開始扮演":"將選取快捷欄第 "+(card+1)+" 格");
        if(inv.contains(StartScreen::blank))
            return new Step(Task.PACK,"",-1,"打開背包","背包裡有空白卡","移到快捷欄，手持右鍵開卡");
        int album=slot(inv,true);
        if(album>=0)return new Step(Task.ALBUM,"",album,"打開角卡冊","冊裡有空白卡","取出後手持右鍵開卡");
        if(CardAlbum.carries(inv,""))
            return new Step(Task.PACK,"",-1,"打開背包","角卡冊裡有空白卡","手持角卡冊右鍵取出");
        if(inv.getEmptySlot()<0)return new Step(Task.PACK,"",-1,"打開背包","背包已滿","先空出一格，再領空白卡");
        return new Step(Task.ISSUE,"",-1,"領空白卡","第一次跑團","領一張卡，輸入名字就能開始");
    }
    private void useSuggestion(){
        if(!ready())return;
        // Don't send a different play/issue command if the prompt changed during a click.
        if(!step.equals(suggestion(view,mc().player.getInventory()))){update();return;}
        switch(step.task()){
            case SAVE -> mc().setScreen(new SaveDialog(this,view.ask));
            case REACT -> {close();ReactionDialog.show(true);}
            case REVIEW -> desk(5);
            case ACTIONS -> QuickActions.open(view.get(step.actor()));
            case CHOOSE -> book(1);
            case PLAY -> {send(G.toJson(new Cmd("playPack",view.rev,step.actor(),0,0,0,0,"","")));close();}
            case ISSUE -> send(G.toJson(new Cmd("cardIssue",view.rev,"",0,0,0,0,"","")));
            case PACK -> mc().setScreen(new InventoryScreen(mc().player));
            case WRITE,ALBUM -> {
                Hand hand=step.slot()==PlayerInventory.OFF_HAND_SLOT?Hand.OFF_HAND:Hand.MAIN_HAND;
                var inv=mc().player.getInventory();
                if(hand==Hand.MAIN_HAND&&inv.selectedSlot!=step.slot()){
                    inv.selectedSlot=step.slot();
                    mc().player.networkHandler.sendPacket(new UpdateSelectedSlotC2SPacket(inv.selectedSlot));
                }
                if(step.task()==Task.ALBUM)mc().setScreen(new AlbumScreen(hand));
                else{cardHand=hand;quickBoard=false;Client.openCard();}
            }
        }
    }
    private void desk(int page){
        selected=view.playing.getOrDefault(view.me,selected);
        Desk d=new Desk();d.home=this;d.battleOnly=page==0;mc().setScreen(d);d.go(page);
    }
    private void book(int tab){
        if(view.party==null){tell("正在同步團務資料");send("?");return;}
        mc().setScreen(new Handbook(tab,this));
    }
    private boolean ready(){return view!=null&&mc().player!=null;}
    private void update(){
        lastView=view;step=suggestion(view,mc().player.getInventory());
        primary.words(step.label(),"");
        int count=(int)view.actors.stream().filter(a->!a.npc&&a.owner.equals(view.me)).count();
        roles.words("我的角卡",count==0?"領空白卡或開卡":count+" 名角色  ·  切換扮演");
        var p=view.party;
        String social=p!=null&&!p.invitations().isEmpty()?p.invitations().size()+" 份邀請待查看":
            p!=null&&!p.director().isEmpty()?"已授權 "+p.names().getOrDefault(p.director(),"DM"):"選擇主持人";
        dm.words("DM 與封鎖",social);
        int unread=ZoneChat.unreadTotal();
        rp.words("RP 空間",unread>0?unread+" 則未讀訊息":"場內、場外與建區");
    }
    public void tick(){
        if(!ready()){close();return;}
        if(host!=view.gm){clearChildren();init();}
        else if(lastView!=view||++ticks%5==0)update();
    }
    protected void init(){
        if(!ready())return;
        wide=Math.min(416,width-16);
        tileHeight=Math.clamp((height-158)/2,39,51);
        left=(width-wide)/2;top=(height-144-2*tileHeight)/2;
        host=view.gm;
        primary=new Tile("",wide-105,41,91,24,null,this::useSuggestion);
        int col=(wide-26)/2;
        roles=new Tile("我的角卡",10,83,col,tileHeight,new ItemStack(RoleCard.ITEM),()->book(1));
        dm=new Tile("DM 與封鎖",16+col,83,col,tileHeight,new ItemStack(Items.NAME_TAG),()->book(2));
        rp=new Tile("RP 空間",10,89+tileHeight,col,tileHeight,new ItemStack(Items.WRITABLE_BOOK),ZoneChat::open);
        new Tile("小地圖",16+col,89+tileHeight,col,tileHeight,new ItemStack(Items.COMPASS),()->WorldMap.open(false))
            .words("小地圖","找空間與召喚物");
        int third=(wide-30)/3,y=97+tileHeight*2;
        new Tile("公式擲骰",10,y,third,21,null,()->mc().setScreen(new FormulaScreen(this)));
        new Tile("先攻與回合",15+third,y,third,21,null,()->desk(0));
        new Tile("進階功能",20+2*third,y,third,21,null,()->desk(6));
        new Tile("玩家手冊",wide-94,5,61,18,null,()->Guide.read.accept(Guide.PLAYER.pages));
        if(host)new Tile("DM 手冊",wide-154,5,56,18,null,()->book(0));
        new Tile("×",wide-29,5,20,18,null,this::close).setTooltip(Tooltip.of(Text.literal("回到遊戲")));
        update();
    }
    private final class Tile extends ButtonWidget {
        final ItemStack icon;
        String caption="";
        Tile(String text,int x,int y,int w,int h,ItemStack icon,Runnable run){
            super(left+x,top+y,w,h,Text.literal(text),b->{if(ready())run.run();},DEFAULT_NARRATION_SUPPLIER);
            this.icon=icon;addDrawableChild(this);
        }
        void words(String name,String detail){
            if(getMessage().getString().equals(name)&&caption.equals(detail))return;
            setMessage(Text.literal(name));caption=detail;
            setTooltip(textRenderer.getWidth(detail)>getWidth()-35?Tooltip.of(Text.literal(detail)):null);
        }
        protected void renderWidget(DrawContext g,int mx,int my,float dt){
            int x=getX(),y=getY(),w=getWidth(),h=getHeight();
            boolean over=isHovered()||isFocused(),main=this==primary;
            g.fill(x,y,x+w,y+h,main?(over?0xfff6d69a:0xffdfbb7b):over?0xff54404a:0xff302f39);
            g.drawBorder(x,y,w,h,over?0xffffe4ad:main?0xfff2ce8b:0xff5a5154);
            if(icon==null){
                g.drawCenteredTextWithShadow(textRenderer,getMessage(),x+w/2,y+(h-8)/2,main?0xff382022:Desk.ink);
            }else{
                g.drawItem(icon,x+8,y+h/2-8);
                g.drawTextWithShadow(textRenderer,getMessage(),x+29,y+h/2-10,Desk.gold);
                g.drawTextWithShadow(textRenderer,textRenderer.trimToWidth(caption,w-35),x+29,y+h/2+3,Desk.muted);
            }
        }
    }
    public void render(DrawContext g,int mx,int my,float dt){
        if(!ready()||step==null)return;
        int x=left,y=top,w=wide,h=144+2*tileHeight;
        g.fill(0,0,width,height,0x80090b10);
        g.fill(x,y,x+w,y+h,0xff1f1f27);
        g.fill(x,y,x+w,y+28,0xff5c1d2c);
        g.drawBorder(x,y,w,h,0xffad9069);
        g.drawTextWithShadow(textRenderer,"MCVTT   /   跑團首頁",x+11,y+10,0xfff9e3bd);
        g.fill(x+10,y+32,x+w-10,y+75,0xff402a33);
        g.fill(x+10,y+32,x+12,y+75,0xffdaa96b);
        g.drawTextWithShadow(textRenderer,textRenderer.trimToWidth(step.heading(),w-132),x+19,y+42,Desk.gold);
        g.drawTextWithShadow(textRenderer,textRenderer.trimToWidth(step.hint(),w-132),x+19,y+57,Desk.ink);
        boolean message=until>System.currentTimeMillis();
        String tip=message?notice:"手持角卡右鍵開卡    ·    "+quickKey.getBoundKeyLocalizedText().getString()+" 動作    ·    "+mc().options.chatKey.getBoundKeyLocalizedText().getString()+" 聊天";
        g.drawCenteredTextWithShadow(textRenderer,textRenderer.trimToWidth(tip,w-20),x+w/2,y+h-17,message?Desk.gold:Desk.muted);
        super.render(g,mx,my,dt);
    }
}
