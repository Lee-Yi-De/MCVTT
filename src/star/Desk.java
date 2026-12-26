package star;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import com.google.gson.JsonParser;
import java.util.*;
import java.nio.file.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import static star.Table.*;
import static star.Client.*;
import static java.lang.Math.*;

final class Desk extends Screen {
    Screen home;
    boolean battleOnly;
    boolean bestiary;
    static final int ink=0xeff7fb,sea=0xe7cc98,gold=0xf1c66e,muted=0xc5bcc6,rose=0xff8981,blue=0x92bafd;
    static final int[] colors={sea,muted,gold,0xe7a5ff,blue};
    static final int[] nav={0,1,2,4,5,6,8};
    static final String[] pages={"世界","角色","檢定","圖鑑","主持","偏好","手札"};
    static final DateTimeFormatter time=DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault());
    record Hit(int x,int y,int w,int h,Runnable task){boolean at(double u,double v){return u>=x&&u<x+w&&v>=y&&v<y+h;}}
    final List<Hit> hits=new ArrayList<>();
    DrawContext g;TextFieldWidget field;
    int mx,my,page,offset,tab,channel=0,mode,scale=17,cx,cz,tx,tz,px,pz,left,bottom,midX,midY,action=-1,who,group,chatFilter=-1;
    boolean locked,slim,editing,painting,corner;
    int brush,ax,az;
    long brushRev;
    String entryId="",noteOp="newPage",confirm="",recipient="";
    Catalog.Card preview;
    Submission reviewing;boolean inboxMode;
    static final String[] brushes={"築牆","擦牆","覆霧","揭霧"};
    final DiceTray tray=new DiceTray();
    final Bookshelf shelf=new Bookshelf(this);
    boolean sheetMode, ruler, measuring;
    int rulerX,rulerZ,castSlot;
    final CharacterSheet sheet=new CharacterSheet(this);
    final Folio folio=new Folio(this);
    void updated(View old,boolean changed){
        // A new player has no selected actor yet. An unrelated update must not
        // clear a name being typed on the same physical blank card.
        if(page==9&&sheet.blank&&old!=null&&old.scene.equals(view.scene)&&folio.held()
            &&RoleCard.link(folio.stack()).isEmpty()&&old.gm==view.gm){
            a=view.get(selected);return;
        }
        if(changed||old!=null&&old.can(old.get(selected))&&!view.can(view.get(selected))){
            folio.reset();if(page>=9&&page!=13)go(9);
        }
        if(reviewing!=null&&view.inbox.stream().noneMatch(e->e.key().equals(reviewing.key()))){
            reviewing=null;preview=null;offset=0;inboxMode=!view.inbox.isEmpty();
        }
        if(old!=null&&old.gm&&!view.gm){go(0);until=0;}
        if(old!=null&&!view.scene.equals(old.scene)){pickedIds.clear();choosing=false;}
        if(!changed&&action>=0&&old!=null){
            Actor before=old.get(selected),after=view.get(selected);
            if(before==null||after==null||action>=after.actions.size()||action>=before.actions.size()||
               !G.toJson(before.actions.get(action)).equals(G.toJson(after.actions.get(action)))){
                cancel();tell("角色動作已變更，請重新選擇");
            }
        }
        if(changed){cancel();a=view.get(selected);editing=false;if(a!=null){cx=a.x;cz=a.z;}}
        if(old!=null&&!old.scene.equals(view.scene)){go(0);floors.clear();}
        if(old!=null&&old.actors.isEmpty()&&view.actors.size()>5)centerAll();
        if(view.busy&&view.gm&&old!=null&&(!old.busy||old.pending!=null&&view.pending!=null&&!old.pending.token.equals(view.pending.token))){offset=0;editing=false;if(page==5)field.setText("");}
        if(!view.busy&&old!=null&&old.busy&&page==5){offset=0;editing=false;field.setText("");}
        if(corner&&brushRev!=view.rev){corner=false;tell("棋局已變更，請重新選取第一角");}
    }
    Action draft;
    int editIndex=-1,part;
    String editFor;
    long plan=-1;
    String hint="",hover="",remove="";
    Runnable enter;
    Actor a;
    Desk(){super(Text.literal("MCVTT"));if(view!=null){a=view.get(selected);if(a!=null){cx=a.x;cz=a.z;}}}
    protected void init(){
        String prev=field==null?"":field.getText();
        field=addDrawableChild(new TextFieldWidget(textRenderer,10,height-24,width-131,17,Text.literal("內容")));
        field.setMaxLength(page==8?800:240);field.setText(prev);field.setEditableColor(0xe9fbff);
    }
    public boolean shouldPause(){return false;}
    public void renderBackground(DrawContext d,int x,int y,float delta){}
    String fit(String s,int w){return textRenderer.getWidth(s)<=w?s:textRenderer.trimToWidth(s,max(0,w-9))+"…";}
    void text(String s,int x,int y,int color){g.drawTextWithShadow(textRenderer,s,x,y,color);}
    void label(String s,int x,int y,int w,int color){
        text(fit(s,w),x,y,color);if(mx>=x&&mx<x+w&&my>=y-2&&my<y+11&&textRenderer.getWidth(s)>w)hover=s;
    }
    void box(int x,int y,int w,int h,int c){g.fill(x,y,x+w,y+h,c);}
    void btn(String s,int x,int y,int w,int color,boolean active,Runnable r){
        Hit h=new Hit(x,y,w,16,r);hits.add(h);boolean over=h.at(mx,my);
        box(x,y,w,16,over?0xff77404b:active?0xff632436:0xff332d3a);
        if(active||over)box(x,y,2,16,0xff000000|color);
        String line=fit(s,w-6);text(line,x+(w-textRenderer.getWidth(line))/2,y+4,color);
        if(over&&!s.equals(line))hover=s;
    }
    void btn(String s,int x,int y,int w,Runnable run){btn(s,x,y,w,ink,false,run);}
    void go(int p){
        if(p==9||p==13)sheetMode=true;else if(p<9&&p!=4)sheetMode=false;
        sheet.form="";sheet.preparing=false;sheet.editingSlots=false;tray.hits.clear();tray.expanded=false;
        ruler=false;measuring=false;resetField();shelf.active=false;if(p<9)folio.reset();editing=painting=corner=false;preview=null;reviewing=null;inboxMode=false;confirm="";noteOp="newPage";field.setMaxLength(p==8?800:240);cancel();page=p;offset=0;tab=0;group=0;remove="";setFocused(null);field.setText("");}
    void centerAll(){
        if(view.actors.isEmpty())return;
        var xx=view.actors.stream().mapToInt(b->b.x).summaryStatistics();
        var zz=view.actors.stream().mapToInt(b->b.z).summaryStatistics();
        cx=(xx.getMax()+xx.getMin())/2;cz=(zz.getMax()+zz.getMin())/2;
        int fit=min((max(130,width-min(188,max(132,width/3)))-14)/(xx.getMax()-xx.getMin()+5),max(96,height-118)/(zz.getMax()-zz.getMin()+5));
        scale=max(6,min(24,fit));
    }
    void choose(Actor b){editing=false;selected=b.id;a=b;cx=b.x;cz=b.z;cancel();offset=0;remove="";}
    void beginAction(int i){
        Action act=a.actions.get(i);
        if(act.unprepared()){tell("請先開啟角色卡 → 法術 → 準備");return;}
        ruler=false;measuring=false;action=i;castSlot=Casting.first(a,act);
        tx=a.x;tz=a.z;locked=act.shape==5;plan=view.rev;offset=0;
    }
    void cancel(){castSlot=0;action=-1;locked=false;plan=-1;offset=0;}
    void emit(String op,int i,String s,String extra,int x,int z){
        long rev=op.equals("use")?plan:view.rev;
        if(op.equals("roll")||op.equals("check"))extra=""+scope;
        ZoneChat.submit(new Cmd(op,rev,selected,x,z,i,mode,s,extra));
    }
    void doIt(String op,int i){if(Set.of("check","death","enroll","joinCombat").contains(op)){RollDialog.ask(this,op,i);return;}emit(op,i,"","",cx,cz);}
    void doIt(String op){doIt(op,0);}
    void type(String op){
        if(op.equals("roll")){
            String v=field.getText().strip(),cmd=FormulaScreen.command(v);
            try{mc().setScreen(new RollDialog(this,"roll","",0,"自由擲骰",Formula.parse(cmd==null?v:cmd,false).text(),null));}
            catch(Exception e){tell("請檢查骰式");}return;
        }
        emit(op,0,field.getText(),"",cx,cz);
    }
    boolean chatRoll(){
        String raw=FormulaScreen.command(field.getText());if(raw==null)return false;
        if(FormulaScreen.sendRoll(raw)){field.setText("");offset=0;chatFilter=-1;}
        return true;
    }
    void resetField(){field.setX(10);field.setY(height-24);field.setWidth(width-131);field.setHeight(17);field.setMaxLength(240);}
    void focusInput(){setFocused(field);field.setFocused(true);}
    void input(String tip,String button,Runnable callback){
        hint=tip;enter=callback;field.setPlaceholder(Text.literal(tip));btn(button,width-78,height-24,69,sea,true,callback);
    }
    String user(){
        var online=new ArrayList<>(view.players.keySet());return online.isEmpty()?"":online.get(Math.floorMod(who,online.size()));
    }
    String uname(){return view.players.getOrDefault(user(),"無玩家");}
    void modeBtn(int x,int y,int w){btn(mode==0?"普通":mode>0?"優勢":"劣勢",x,y,w,mode==0?ink:mode>0?sea:rose,true,()->mode=mode==0?1:mode>0?-1:0);}
    void pager(int x,int y,int w,int per,int size){
        btn("‹",x,y,20,()->offset=max(0,offset-per));
        label(size==0?"0":(offset+1)+"–"+min(size,offset+per)+" / "+size,x+25,y+4,w-48,muted);
        btn("›",x+w-20,y,20,()->{if(offset+per<size)offset+=per;});
    }
    int limit(int per,int count){offset=min(max(0,offset),max(0,count-1));return min(count,offset+per);}
    public void render(DrawContext d,int x,int y,float dt){
        if(view==null){close();return;}
        g=d;mx=x;my=y;hits.clear();hover="";hint="";enter=null;bottom=height-48;
        a=view.get(selected);
        if(action>=0&&(a==null||action>=a.actions.size()))cancel();
        box(0,0,width,height,0xf3121019);
        box(0,0,width,24,0xff271d2b);box(0,23,width,1,0xff796348);
        if(sheetMode){
            if(page==14){
                label("自訂項目  /  "+(a==null?"":a.title()),12,14,width-28,gold);
                if(a==null||!a.id.equals(editFor)||!view.can(a)){go(9);return;}
                builder();
            }else if(page==9||page==13)sheet.draw();
            else{
                btn("‹ 角色卡",6,4,68,gold,true,()->{if(!folio.key(256,0))go(9);});
                label("MCVTT  /  "+(page==10?"立繪":page==11?"角卡畫板":page==12?"Skin 與體型":"角色匯入"),82,8,width-115,ink);
                if(page==4)library();else folio.draw();
            }
            finishSheet(x,y,dt);return;
        }
        if(page==0&&battleOnly){
            bottom=height-22;
            btn("‹ 返回",7,4,55,gold,false,()->mc().setScreen(home));
            label("先攻與回合",74,8,width-150,sea);
            btn("×",width-25,4,19,rose,false,this::close);
            survival();
            String help=view.order.isEmpty()?"選擇角色，骰先攻後由 DM 開始戰鬥":"點角色看可用操作，輪到自己才能移動。";
            label(until>System.currentTimeMillis()?notice:hover.isEmpty()?help:hover,10,height-15,width-20,gold);
            return;
        }
        int w=(width-60)/pages.length;
        btn("角卡",3,4,29,gold,false,()->{folio.reset();sheet.blank=false;go(9);});
        for(int k=0;k<pages.length;k++){
            final int p=nav[k];boolean waiting=p==5&&view.busy;
            btn(waiting?(view.waitingSaves>0?"豁免":"裁定"):p==4&&!view.inbox.isEmpty()?"待審":pages[k],34+w*k,4,w-2,waiting?gold:p==page?sea:ink,page==p||waiting,()->{if(p==5&&view.ask!=null&&!view.gm)SaveDialog.show(true);else go(p);});
        }
        btn("×",width-23,4,18,rose,false,this::close);
        if(page!=0&&page<7&&!(page==6&&view.playing.containsKey(view.me))){
            label(a==null?"尚未選擇角色":a.name+"    HP "+a.hp+"/"+a.max+"   AC "+a.ac+"   "+String.join(" ",a.states),10,31,width-112,sea);
            btn("‹ 上一位",width-100,27,45,()->cycle(-1));btn("下一位 ›",width-53,27,44,()->cycle(1));
        }
        if(page==8)label("手札與講義",10,32,width-20,sea);
        switch(page){
            case 0->survival();case 1->sheet();case 2->checks();case 4->library();case 5->gm();case 6->options();case 8->notes();case 9,10,11,12->folio.draw();
        }
        if(page==0){
            String next=until>System.currentTimeMillis()?notice:!hover.isEmpty()?hover:
                view.actors.stream().noneMatch(b->view.can(b)&&!b.npc)?"拿空白角卡按右鍵 → 輸入姓名 → Enter":
                !view.playing.containsKey(view.me)?"開自己的角卡，設定 HP 後點「扮演角色」":"T 說話   ·   B 動作   ·   E 小地圖";
            label(next,10,height-40,width-20,gold);
            int col=(width-18)/3;
            btn("RP 空間",10,height-24,col-2,sea,true,ZoneChat::open);
            btn("找召喚物",10+col,height-24,col-2,gold,true,()->WorldMap.open(true));
            btn("小地圖",10+2*col,height-24,col-2,()->WorldMap.open(false));
            return;
        }
        if(enter==null)input("自由擲骰，例如 d20+5+d4-2",ZoneChat.audience(scope),()->type("roll"));
        field.render(d,x,y,dt);
        String msg=until>System.currentTimeMillis()?notice:hover.isEmpty()?(view.log.isEmpty()?"V 開啟MCVTT · Esc 關閉":view.log.getLast().body()):hover;
        text(fit(msg,width-18),10,height-38,until>System.currentTimeMillis()?gold:muted);
        if(!hover.isEmpty()&&textRenderer.getWidth(hover)>width-18)g.drawOrderedTooltip(textRenderer,textRenderer.wrapLines(Text.literal(hover),width-40),x,y);
        tray.render(d,width,height,x,y,true);
    }
    void finishSheet(int x,int y,float dt){
        if(enter!=null)field.render(g,x,y,dt);
        boolean builder=page==13||page==9&&sheet.blank;
        if(until>System.currentTimeMillis()||!hover.isEmpty()||page==9){
            int sy=sheet.inPlace()||page==9&&sheet.blank?height-17:enter!=null||builder?height-41:height-17;
            String msg=until>System.currentTimeMillis()?notice:!hover.isEmpty()?hover:
                !hint.isEmpty()?hint:page==9&&sheet.blank?"Esc 返回":page==9&&!sheet.editing&&a!=null&&!a.npc&&a.owner.equals(view.me)&&!a.id.equals(view.playing.get(view.me))
                    ?"點「扮演角色」開始，或開啟「編輯」填寫數值":"T 聊天    /    V 跑團首頁    /    Esc 返回";
            if((page==9||builder)&&!sheet.inPlace())box(6,sy-2,width-12,14,0xff242327);
            text(fit(msg,width-23),11,sy,until>System.currentTimeMillis()?gold:muted);
        }
        if(prefs.hoverTips&&!hover.isEmpty()&&textRenderer.getWidth(hover)>width-30)
            g.drawOrderedTooltip(textRenderer,textRenderer.wrapLines(Text.literal(hover),min(300,width-34)),x,y);
    }
    void cycle(int dir){
        if(!view.actors.isEmpty())choose(view.actors.get(Math.floorMod(view.actors.indexOf(a)+dir,view.actors.size())));
    }
    // Sample a single floor from loaded chunks only. Never request chunks or scan underground.
    final Map<Long,Integer> floors=new HashMap<>();
    long sampleTime;int lastX,lastY,lastZ;
    int tile(int x,int z,int fallback){
        if(!prefs.terrain||!same()||prefs.detail==0||abs(x)>100||abs(z)>100)return fallback;
        int wx=view.ox+x,wz=view.oz+z;
        long key=BlockPos.asLong(wx,view.oy,wz);
        Integer cached=floors.get(key);if(cached!=null)return cached;
        var world=mc().world;var pos=new BlockPos(wx,view.oy,wz);int c=fallback;
        if(world.isChunkLoaded(pos)){
            var top=world.getBlockState(pos);
            boolean solid=top.isSolidBlock(world,pos);
            BlockPos sample=solid?pos:pos.down();
            var block=world.getBlockState(sample);
            int rgb=block.getMapColor(world,sample).color;
            if(rgb!=0){
                int r=rgb>>16&255,g=rgb>>8&255,b=rgb&255;
                c=solid?0xff000000|((r/3+28)<<16)|((g/3+20)<<8)|(b/3+20):
                    0xff000000|((r/2+6)<<16)|((g/2+12)<<8)|(b/2+16);
            }
        }
        floors.put(key,c);return c;
    }
    void survival(){
        int x=10,w=width-20,col=w/3;
        var me=view.get(view.playing.get(view.me));
        if(battleOnly&&view.order.isEmpty()&&view.actors.stream().noneMatch(view::can)){
            int cx=width/2,cy=height/2;
            label("還沒有可登記的角色",cx-120,cy-36,240,gold);
            label("先建立角色並扮演，再設定生命上限。",cx-120,cy-19,240,ink);
            btn("回跑團首頁",cx-120,cy+7,117,gold,true,()->mc().setScreen(new StartScreen()));
            if(view.gm)btn("DM 手冊",cx+3,cy+7,117,()->mc().setScreen(new Handbook(0,this)));
            else btn("DM 與封鎖",cx+3,cy+7,117,()->mc().setScreen(new Handbook(2,this)));
            return;
        }
        if(view.order.isEmpty()&&view.actors.stream().noneMatch(b->view.can(b)||b.enrolled||near.spots().containsKey(b.id))){
            var p=mc().player;
            var hand=p.getMainHandStack().isOf(RoleCard.ITEM)?net.minecraft.util.Hand.MAIN_HAND:
                     p.getOffHandStack().isOf(RoleCard.ITEM)?net.minecraft.util.Hand.OFF_HAND:null;
            boolean has=p.getInventory().contains(stack->stack.isOf(RoleCard.ITEM));
            int first=max(30,(height-128)/2-14),bw=min(385,w-10),bx=(width-bw)/2;
            label("第一次跑團  /  先選一件想做的事",bx,first,bw,gold);
            String[] names={hand!=null?"打開手上角卡":has?"回遊戲拿角卡":"領取空白卡","找 RP 空間","開啟玩家手冊"};
            String[] tips={hand!=null?"輸入名字 → Enter → 扮演角色":"手持角卡，按右鍵開始寫卡","看彩色區塊，走進去按 T 說話","查詢跑團操作與物品配方"};
            for(int i=0;i<3;i++){
                int k=i,y=first+20+i*26;
                box(bx,y-2,bw,20,0xff252730);
                btn(names[k],bx,y,103,k==0?gold:sea,k==0,()->{
                    if(k==1)WorldMap.open(false);
                    else if(k==2)Guide.read.accept(Guide.PLAYER.pages);
                    else if(hand!=null){Client.cardHand=hand;Client.quickBoard=false;Client.openCard();}
                    else if(has)mc().setScreen(null);
                    else doIt("cardIssue");
                });
                label(tips[i],bx+110,y+4,bw-112,ink);
            }
            btn("我的角色與 DM",x+2*col,bottom-18,col,()->mc().setScreen(new Handbook(1)));
            return;
        }
        var current=view.get(view.turn);
        if(battleOnly){
            if(current==null&&!view.can(a))view.actors.stream().filter(view::can).findFirst().ifPresent(this::choose);
            String state=current==null?"已登記 "+view.actors.stream().filter(b->view.can(b)&&b.enrolled).count()+" 名角色":
                me!=null&&view.order.contains(me.id)?near.frozen()?"等待行動":near.movement()+" 剩 "+near.left()+" 呎":"先攻共 "+view.order.size()+" 名角色";
            label(state,x,31,w-77,sea);
            btn(view.gm?"DM 手冊":"我的角卡",width-80,27,70,()->mc().setScreen(new Handbook(view.gm?0:1,this)));
        }else{
            label(me==null?"生存模式 · 右鍵角卡，按「扮演角色」":me.title()+"  ·  "+near.movement()+"  "+near.left()+" 呎   "+(me.fly>0?"雙擊跳躍飛行":""),x,31,w-77,sea);
            btn("領空白卡",width-80,27,70,()->doIt("cardIssue"));
        }
        label(current==null?"本團先攻登記  /  點選下方角色":"本團 · 第 "+view.round+" 輪 · "+current.title()+" 行動",x,53,w-80,gold);
        if(view.can(a))btn("隨身動作",width-80,47,70,()->QuickActions.open(a));
        List<Actor> list=new ArrayList<>();
        for(String id:view.order)if(view.get(id)!=null)list.add(view.get(id));
        for(Actor b:view.actors)if(!list.contains(b)&&(view.can(b)||!battleOnly&&current==null&&(b.enrolled||near.spots().containsKey(b.id))))list.add(b);
        int per=max(1,(bottom-128)/18),end=limit(per,list.size());
        for(int i=offset;i<end;i++){
            Actor b=list.get(i);
            String tag=view.order.contains(b.id)||b.enrolled?"先攻 "+b.init:near.spots().containsKey(b.id)?"在場":"未上場";
            btn((b==current?"▶ ":"")+tag+"    "+b.title()+"    HP "+b.hp+"/"+b.max+(view.can(b)&&view.order.contains(b.id)?"   "+(b.used>0?"動作✓ ":"動作○ ")+(b.bonus?"附贈✓ ":"附贈○ ")+(b.reaction?"反應✓":"反應○"):""),x,67+(i-offset)*18,w,b.team==0?sea:rose,b==a,()->choose(b));
        }
        if(list.size()>per)pager(x,bottom-56,w,per,list.size());
        if(list.isEmpty())label("先拿角卡按右鍵，輸入名字即可開始。",x,72,w,ink);
        if(a!=null&&view.can(a)){
            btn("開啟 "+a.title(),x,bottom-37,col-2,()->{sheet.blank=false;go(9);});
            if(current==null&&!a.enrolled&&!a.npc&&a.max==0)
                btn("設定生命",x+col,bottom-37,col-2,gold,true,()->{sheet.blank=false;sheet.editing=false;go(9);sheet.setupHP=true;});
            else if(current==null&&!a.enrolled&&!a.npc&&a!=me&&a.owner.equals(view.me)){
                boolean inPack=CardAlbum.carries(mc().player.getInventory(),a.id);
                btn(inPack?"扮演角色":"補領角卡",x+col,bottom-37,col-2,gold,true,()->doIt(inPack?"playPack":"cardPrint"));
            }else if(current==null&&!QuickActions.blocked(a).isEmpty())
                btn(QuickActions.blocked(a),x+col,bottom-37,col-2,()->tell("先扮演有 HP 的角色或召喚怪物"));
            else if(current==null)btn(a.enrolled?"撤銷登記":"骰先攻",x+col,bottom-37,col-2,gold,true,()->{if(a.enrolled)emit("enroll",0,"","",0,0);else doIt("enroll");});
            else if(!view.order.contains(a.id)&&view.gm)btn("加入先攻",x+col,bottom-37,col-2,()->doIt("joinCombat"));
            else if(view.gm)btn("退出先攻",x+col,bottom-37,col-2,()->confirmFight("release",a,"讓 "+a.title()+" 退出先攻？","其他角色繼續戰鬥。"));
            if(a.npc&&view.gm&&!view.order.contains(a.id))btn(a.body.isEmpty()?"領怪物卡":"收回怪物",x+2*col,bottom-37,col,()->doIt(a.body.isEmpty()?"cardPrint":"recall"));
            else if(a.hp==0&&a.max>0)btn("死亡豁免",x+2*col,bottom-37,col,()->doIt("death"));
            else if(a==me&&!view.order.contains(a.id))btn("結束扮演",x+2*col,bottom-37,col,()->doIt("unplay"));
        }
        boolean leader=view.gm&&(view.party==null||view.party.lead().isEmpty()||view.me.equals(view.party.lead()));
        if(view.ask!=null)btn("繼續豁免",x,bottom-18,col-2,()->SaveDialog.show(true));
        else if(leader&&(current!=null||view.actors.stream().anyMatch(b->view.can(b)&&b.enrolled)))
            btn(current==null?"開始本團先攻":"結束本團戰鬥",x,bottom-18,col-2,current==null?gold:rose,true,()->{if(current==null)doIt("beginLive");else stopFight();});
        if(current!=null&&(leader||current.owner.equals(view.me)))btn("結束回合",x+col,bottom-18,col-2,sea,true,()->confirmFight("next",current,"結束 "+current.title()+" 的回合？","下一位角色將開始行動。"));
        if(!battleOnly)btn("我的角色與 DM",x+2*col,bottom-18,col,()->mc().setScreen(new Handbook(1,this)));
        else if(view.pending!=null)btn("查看裁定",x+2*col,bottom-18,col,()->{Desk d=new Desk();d.home=this;mc().setScreen(d);d.go(5);});
    }
    void confirmFight(String op,Actor shown,String question,String detail){
        String id=op.equals("release")?selected:view.turn;
        if(shown==null||shown!=view.get(id)){tell("戰況已更新，請重新確認");return;}
        var intent=new Intent(view,id,List.of());
        mc().setScreen(new net.minecraft.client.gui.screen.ConfirmScreen(yes->{
            if(view==null){mc().setScreen(null);return;}
            mc().setScreen(this);
            if(!yes)return;
            if(!intent.current(view)){tell("戰況已更新，請重新確認");return;}
            send(G.toJson(new Cmd(op,view.rev,id,0,0,0,0,"","")));
        },Text.literal(question),Text.literal(detail)));
    }
    void stopFight(){
        confirmFight("stop",view.get(view.turn),"結束本團戰鬥？","將清空本團所有人的先攻順序，解除本場移動限制。");
    }
    void worldAim(){
        if(!same()){tell("請先到棋盤所在維度");return;}
        if(a==null||!view.can(a)||action<0||view.busy||a.actions.get(action).shape==5)return;
        aim=new Aim(a,action,mode,castSlot);mc().setScreen(null);
    }
    void dFace(Identifier tex,int x,int y,int s){
        g.drawTexture(tex,x,y,s,s,8,8,8,8,64,64);g.drawTexture(tex,x,y,s,s,40,8,8,8,64,64);
    }
    int sx(int x){return midX+(x-cx)*scale;}int sy(int z){return midY+(z-cz)*scale;}
    int mapX(int x){return cx+Math.floorDiv(x-midX+scale/2,scale);}
    int mapZ(int y){return cz+Math.floorDiv(y-midY+scale/2,scale);}
    void newActor(){
        folio.inspect();
        if(folio.held()&&RoleCard.link(folio.stack()).isEmpty()){
            input("輸入角色名，完成後會綁定手上空白卡","建角並綁定",()->emit("cardCreate",folio.hand,field.getText(),"",cx,cz));
        }else input("輸入新角色名稱","建立角色",()->type("hero"));
    }
    void sheet(){
        newActor();
        int split=max(121,width/3),w=width-split-14;
        label(view.round>0?"先攻順序 · 本輪 "+view.round:"場上角色",10,53,split-15,gold);
        List<Actor> list=new ArrayList<>();for(String id:view.order)list.add(view.get(id));
        for(Actor b:view.actors)if(!list.contains(b))list.add(b);
        int per=max(1,(bottom-87)/18),end=limit(per,list.size());
        for(int j=offset;j<end;j++){
            Actor b=list.get(j);
            btn((b.id.equals(view.turn)?"▶ ":"")+(view.order.contains(b.id)?b.init+"  ":"")+b.title()+(b.hidden?" · 隱":""),10,67+18*(j-offset),split-18,b.team==0?sea:rose,b==a,()->choose(b));
        }
        if(list.size()>per)pager(10,bottom-18,split-18,per,list.size());
        int x=split+3;
        btn("隨身卡",x,bottom-18,w/2-2,gold,true,()->go(9));
        if(view.can(a)&&!view.obscured(a))btn("領此角卡",x+w/2,bottom-18,w/2-1,()->doIt("cardPrint"));
        else btn("領空白卡",x+w/2,bottom-18,w/2-1,()->doIt("cardIssue"));
        if(a==null)return;
        label(SIZES[a.stature+2]+"   臨時 HP "+a.temp+"   速度 "+a.speed*5+" 呎   "+(a.team==1?"敵方":"我方"),x,53,w,ink);
        if(!view.can(a)){label("其餘數值只對控制者與主持人開放",x,74,w,muted);return;}
        for(int i=0;i<6;i++)label(AB[i]+sign(a.mod[i]),x+i%3*(w/3),70+(i/3)*13,w/3,sea);
        StringBuilder slots=new StringBuilder("法術位  ");
        for(int i=1;i<=9;i++)if(a.cap[i]>0)slots.append(i+"環 "+a.slots[i]+"/"+a.cap[i]+"  ");
        label(slots.toString(),x,101,w,ink);
        label("抗 "+a.res+"   免 "+a.immune+"   弱 "+a.weak,x,116,w,gold);
        label("控制者  "+view.players.getOrDefault(a.owner,a.owner.isEmpty()?"主持人":"離線"),x,131,w,muted);
        if(bottom<198)return;
        if(bottom>=220)label("拖入 64×64 PNG 套用到棋子",x,146,w,muted);
        int yy=bottom>=220?161:146;
        btn(slim?"窄臂":"標準手臂",x,yy,w/2-1,()->slim=!slim);
        btn("重設外觀",x+w/2+1,yy,w/2-1,()->emit("skin",0,"","",0,0));
        btn("匯出角色 JSON",x,yy+18,w,()->export());
        if(bottom>243)label(a.has("專注")?"專注中 · "+a.concentrating:a.bio,x,207,w,muted);
    }
    void export(){
        if(!view.can(a)){tell("只能匯出自己的角色");return;}
        try{
            Path folder=mc().runDirectory.toPath().resolve("startable/exports");Files.createDirectories(folder);
            Actor copy=G.fromJson(G.toJson(a),Actor.class);copy.owner="";copy.requester="";copy.portrait="";copy.skin="";
            Files.writeString(folder.resolve(a.id+"-"+System.currentTimeMillis()+".json"),G.toJson(copy),StandardOpenOption.CREATE_NEW);
            tell("已儲存到 startable/exports");
        }catch(Exception ex){tell("匯出失敗");}
    }
    void checks(){
        btn(ZoneChat.audience(scope)+" ›",150,50,width-234,scope==0?sea:gold,true,()->scope=(scope+1)%4);
        if(!view.can(a)){label("請選擇你控制的角色。下方可自由擲骰。",10,83,width-20,muted);return;}

        btn("技能",10,50,58,sea,tab==0,()->tab=0);btn("豁免與屬性",71,50,75,sea,tab==1,()->tab=1);
        int w=(width-18)/3;
        for(int j=0;j<(tab==0?18:12);j++){
            int k=j+tab*18;
            String s=k<18?SK[k]+sign(a.skills[k]):AB[k%6]+(k<24?" 豁免 ":" 檢定 ")+sign(k<24?a.saves[k%6]:a.mod[k%6]);
            btn(s,10+j%3*w,74+j/3*19,w-3,()->doIt("check",k));
        }
        if(bottom>218)label("擲骰模式也適用底部自由骰。暗骰只有主持人看得到。",10,202,width-22,muted);
    }
    void library(){
        if(preview!=null){cardPreview();return;}
        if(shelf.active){shelf.draw();return;}
        if(inboxMode){
            btn("‹ 返回圖鑑",10,50,82,()->{inboxMode=false;offset=0;});
            label("先點選卡片預覽，再核准或退回。",98,55,width-109,muted);
            int per=max(1,(bottom-95)/18),end=limit(per,view.inbox.size());
            for(int j=offset;j<end;j++){
                Submission item=view.inbox.get(j);Actor b=item.sheet();
                btn(item.name()+"  ·  "+b.name+(item.addition()?"  ＋ "+b.actions.getFirst().name:"   HP "+b.hp+"/"+b.max+"   AC "+b.ac),10,73+(j-offset)*18,width-20,gold,true,()->{
                    reviewing=item;preview=item.addition()?new Catalog.Card(b.actions.getFirst().name,"追加",G.toJson(b.actions.getFirst()),false):new Catalog.Card(b.name,"申請",G.toJson(b),true);offset=0;
                });
            }
            if(view.inbox.size()>per)pager(10,bottom-18,width-20,per,view.inbox.size());
            return;
        }
        input("搜尋名稱、來源、檔名或需裁定","搜尋",()->offset=0);
        btn("5etools 線上書庫",10,47,111,sea,true,()->shelf.open(0));
        btn("逐步建角",125,47,70,()->sheet.creation.open(0));
        label("拖入 FVTT 角色 JSON 或 Plutonium ZIP",201,51,width-211,muted);
        btn("基本動作",10,66,72,()->{try{var batch=new ArrayList<Catalog.Card>();for(var f:Catalog.basics())Catalog.parse(G.toJsonTree(f),batch,"內建示範");
            int n=Catalog.merge(cards,batch);if(n>0)saveCards();tell("新增 "+n+" 項基本動作");offset=0;
            }catch(IllegalArgumentException ex){tell(ex.getMessage());}});
        btn(confirm.equals("clear")?"確認清空":"清空清單",86,66,70,()->{
            if(!confirm.equals("clear")){confirm="clear";return;}
            cards.clear();saveCards();offset=0;confirm="";
        });
        btn("開啟資料夾",160,66,78,()->{
            try{var p=mc().runDirectory.toPath().resolve("startable");Files.createDirectories(p);net.minecraft.util.Util.getOperatingSystem().open(p.toFile());}catch(Exception ex){tell("無法開啟資料夾");}
        });
        btn("待審 "+view.inbox.size(),242,66,width-251,gold,!view.inbox.isEmpty(),()->{
            if(view.inbox.isEmpty())tell("沒有待審角色");else{offset=0;inboxMode=true;}
        });
        var items=cards.stream().filter(c->c.matches(field.getText())).toList();
        int per=max(1,(bottom-108)/18),end=limit(per,items.size());
        for(int j=offset;j<end;j++){
            var c=items.get(j);
            btn((c.actor()?"加入   ":"授予   ")+c.name()+"    ·    "+c.tag()+"   "+c.source(),10,88+(j-offset)*18,width-20,c.actor()?sea:gold,false,()->{preview=c;offset=0;confirm="";});
        }
        pager(10,bottom-17,width-20,per,items.size());
    }
    final Set<String> pickedIds=new LinkedHashSet<>();
    int groupSkill=20,statusFail=-1;
    boolean privateGroup,choosing;
    int groupDc=13;
    void partyChecks(){
        if(choosing){
            btn("‹ 返回",10,71,62,()->{choosing=false;offset=0;});
            label("指定團隊需要進行的檢定",80,75,width-92,gold);
            int per=max(1,(bottom-112)/18)*3,col=(width-18)/3,end=limit(per,30);
            for(int i=offset;i<end;i++){
                int k=i;btn(checkLabel(i),10+(i-offset)%3*col,91+(i-offset)/3*18,col-2,sea,i==groupSkill,()->{groupSkill=k;choosing=false;offset=0;});
            }
            if(per<30)pager(10,bottom-18,width-20,per,30);
            return;
        }
        List<Actor> list=view.actors.stream().filter(b->!view.obscured(b)).toList();
        pickedIds.removeIf(id->list.stream().noneMatch(b->b.id.equals(id)));
        int col=(width-18)/3;
        btn(checkLabel(groupSkill)+" ›",10,71,col-2,sea,true,()->{choosing=true;offset=0;});
        btn(privateGroup?"僅 DM":"公開結果",10+col,71,col-2,gold,privateGroup,()->{privateGroup=!privateGroup;if(privateGroup)statusFail=-1;});
        
        btn("選取 PC",10,90,col-2,()->{pickedIds.clear();for(Actor b:list)if(!b.npc)pickedIds.add(b.id);});
        btn(list.size()==pickedIds.size()?"清除":"全選",10+col,90,col-2,()->{if(list.size()==pickedIds.size())pickedIds.clear();else for(Actor b:list)pickedIds.add(b.id);});
        btn(statusFail==-1?"失敗無狀態":"失敗 "+STATES[statusFail],10+2*col,90,col-2,statusFail==-1?muted:rose,false,()->{
            if(privateGroup){tell("僅 DM 模式不公開狀態");return;}
            statusFail=(statusFail+2)%STATES.length-1;
        });
        int per=max(1,(bottom-134)/18)*3,end=limit(per,list.size());
        for(int i=offset;i<end;i++){
            Actor b=list.get(i);boolean on=pickedIds.contains(b.id);int j=i-offset;
            btn((on?"✓ ":"")+b.name,10+j%3*col,111+j/3*18,col-2,on?sea:muted,on,()->{if(!pickedIds.add(b.id))pickedIds.remove(b.id);});
        }
        if(list.size()>per)pager(10,bottom-18,width-20,per,list.size());
        input("輸入 DC，留空用 "+groupDc+" · "+checkLabel(groupSkill),"擲 "+pickedIds.size()+" 名",()->{
            if(pickedIds.isEmpty()){tell("請先選擇角色");return;}
            try{
                String raw=field.getText().strip();if(!raw.isEmpty())groupDc=n(raw,1,50);
                var prompt=new RollDialog(this,"group","",groupSkill,"團體檢定 · "+checkLabel(groupSkill),"每人分別擲 d20   DC "+groupDc,null);
                prompt.groupIds=String.join(",",pickedIds);prompt.options=groupDc+" "+statusFail+" "+(privateGroup?1:0);mc().setScreen(prompt);
            }catch(IllegalArgumentException ex){tell("DC 請填入 1 至 50 的整數");}
        });
    }
    String checkLabel(int k){return k<18?SK[k]:AB[k%6]+(k<24?"豁免":"檢定");}
    void gm(){
        if(!view.gm){text("攜帶 DM 手冊即可主持，右鍵打開。",12,62,muted);return;}
        if(view.pending!=null){ruling();return;}
        if(editing&&a!=null&&a.id.equals(editFor)){builder();return;}
        String[] groups={"戰局","編輯角色","狀態","傷害屬性","動作","團骰"};
        int w=(width-18)/groups.length;
        for(int j=0;j<groups.length;j++){int k=j;btn(groups[j],10+w*j,50,w-2,sea,group==j,()->{group=k;offset=0;choosing=false;field.setText("");});}
        if(group==5){partyChecks();return;}
        int col=(width-18)/3;
        if(group==0){
            String[] names={"開始本團先攻","下一位","結束本團戰鬥","世界先攻","主持手冊","復原一步","換陣營",a!=null&&a.hidden?"顯示棋子":"隱藏棋子","長休","選 "+uname()+" ›","交給該玩家","收回控制權"};
            String[] ops={"beginLive","next","stop","strict","anchor","undo","team","hide","rest"};
            for(int j=0;j<names.length;j++){
                int k=j;btn(names[j],10+j%3*col,76+j/3*19,col-3,j==5?gold:ink,false,()->{
                    if(k==2)stopFight();else if(k==3)go(0);else if(k==4)mc().setScreen(new Handbook(0));else if(k<9)doIt(ops[k]);else if(k==9)who++;else emit("owner",0,"",k==10?user():"",0,0);
                });
            }
            if(a!=null)btn(remove.equals(a.id)?"再按一次移除":"移除所選角色",10,155,col-3,rose,false,()->{
                if(remove.equals(a.id)){doIt("remove");remove="";}else remove=a.id;
            });
            btn(view.review?"逐次裁定 開":"逐次裁定 關",10+col,155,col-3,gold,view.review,()->doIt("review"));
            btn("幕後新增",10+2*col,155,col-3,blue,false,()->type("stage"));
            if(bottom>=192){
                btn(view.requireApproval?"須審核建角":"開放建角",10,175,col-3,sea,view.requireApproval,()->doIt("admission"));
                btn("加入先攻",10+col,175,col-3,()->doIt("joinCombat"));
                btn("幕後複製 NPC",10+2*col,175,col-3,()->emit("copyNpc",0,field.getText(),"",0,0));
            }
            if(bottom>211)btn(view.autoSave?"豁免與專注 · 自動":"豁免與專注 · 玩家擲",10,195,col-3,sea,!view.autoSave,()->doIt("autoSave"));
            else btn(view.autoSave?"自動豁免":"玩家擲豁免",width-182,27,79,sea,!view.autoSave,()->doIt("autoSave"));
            input("新增或複製 NPC 的名稱，複製時可留空","新增 NPC",()->type("npc"));
        }else if(a!=null&&group==1){
            String[] ops={"rename","hp","stats","mod","saves","skills","slots"};
            String[] names={"改名","調整 HP","生命與防禦","屬性加值","豁免加值","技能加值","法術位"};
            String[] tips={"角色名稱","正數治療，負數扣血","上限 目前 AC 速度格數 臨時HP","力 敏 體 智 感 魅，會重設技能","力 敏 體 智 感 魅","依檢定頁順序輸入 18 個數字","1 至 9 環上限，套用後補滿"};
            for(int j=0;j<7;j++){int k=j;btn(names[j],10+j%3*col,76+j/3*19,col-3,ink,tab==k,()->{
                tab=k;String val=switch(k){
                    case 0->a.name;case 1->"";case 2->a.max+" "+a.hp+" "+a.ac+" "+a.speed+" "+a.temp;
                    default->Arrays.toString(k==3?a.mod:k==4?a.saves:k==5?a.skills:Arrays.copyOfRange(a.cap,1,10)).replaceAll("[^0-9 -]","");
                };field.setText(val);setFocused(field);
            });}
            label(tips[tab],10,142,width-20,gold);
            if(tab==5&&bottom>=181)label(String.join(" ",SK),10,159,width-20,muted);
            input(tips[tab],"套用",()->type(ops[tab]));
        }else if(a!=null&&(group==2||group==3)){
            String[] list=group==2?STATES:TYPES;
            for(int j=0;j<list.length;j++){
                int k=j;if(group==2&&(k==5||k==6))continue;String s=list[k];
                String unit=group==2?a.has(s)?" ✓":"":a.res.contains(s)?" 抗":a.immune.contains(s)?" 免":a.weak.contains(s)?" 弱":"";
                btn(s+unit,10+j%3*col,75+j/3*19,col-3,unit.isEmpty()?ink:gold,!unit.isEmpty(),()->doIt(group==2?"status":"res",k));
            }
            if(bottom>189)label(group==2?"點選切換狀態，部分效果需手動裁定":"點選切換一般、抗性、免疫、易傷",10,176,width-20,muted);
        }else if(a!=null){
            btn("+ 新建動作",10,72,90,sea,true,()->edit(-1));
            label("點選動作來編輯",108,76,width-119,muted);
            int per=max(1,(bottom-111)/18),end=limit(per,a.actions.size());
            for(int j=offset;j<end;j++){
                int k=j;Action f=a.actions.get(j);
                btn(f.label()+" · "+KINDS[f.kind]+" "+SHAPES[f.shape]+" "+f.dice,10,91+(j-offset)*18,width-83,gold,false,()->edit(k));
                btn("移除",width-66,91+(j-offset)*18,55,rose,false,()->doIt("forget",k));
            }
            pager(10,bottom-18,width-20,per,a.actions.size());
        }
    }
    Intent editIntent;
    void custom(int k,int section){
        mc().setScreen(new ActionEditor(this,a,k,section));
    }
    void edit(int k){
        editIndex=k;editing=true;editFor=a.id;part=0;
        draft=k<0?new Action():G.fromJson(G.toJson(a.actions.get(k)),Action.class);
        field.setText(draft.name);setFocused(field);
    }
    void updateDraft(){
        String s=field.getText().strip();
        switch(part){
            case 0 -> draft.name=clean(s,32);
            case 1 -> draft.dice=Formula.action(s,draft.kind==0);
            case 2 -> {int[] z=nums(s,2,0,100);check(z[1]>0&&z[1]<=30,"尺寸 1 至 30 格");draft.range=z[0];draft.size=z[1];}
            case 3 -> {int[] z=nums(s,2,-50,50);draft.hit=z[0];draft.dc=z[1];}
            case 4 -> {
                String[] values=s.split("[,， /]+");
                check(values.length==2||values.length==3,"請填環位、次數，第三欄可加每環增量");
                int level=n(values[0],0,9),uses=n(values[1],-1,999);
                draft.slot=level;draft.uses=uses;
                draft.perLevel=values.length==3?values[2].toLowerCase(Locale.ROOT):null;
            }
            case 5 -> draft.note=s;
        }
    }
    void builder(){
        int w=(width-18)/3;
        String[] labels={"名稱","骰式","距離 / 尺寸","命中 / DC","環位 / 次數 / 升環","備註"};
        String[] tips={"輸入名稱","例如 2d6+1d4+3 或 (2d8+4)/2","射程格數 尺寸格數（半徑或長度）","命中加值 豁免DC","環位 次數 每環增量，例如 3 -1 1d6（-1 無限，增量可略）","手動裁定文字"};
        String[] v={draft.name,draft.dice,draft.range+" "+draft.size,draft.hit+" "+draft.dc,draft.slot+" "+draft.uses+(draft.perLevel==null?"":" "+draft.perLevel),draft.note};
        for(int i=0;i<6;i++){
            int j=i;btn(labels[i]+" "+v[i],10+i%3*w,49+i/3*18,w-3,sea,part==i,()->{
                try{updateDraft();part=j;field.setText(v[j]);setFocused(field);}catch(Exception ex){tell(part==1?ex.getMessage():"請核對 "+tips[part]);}
            });
        }
        btn(KINDS[draft.kind],10,89,w-3,()->draft.kind=(draft.kind+1)%6);
        btn(SHAPES[draft.shape],10+w,89,w-3,()->draft.shape=(draft.shape+1)%6);
        btn(TYPES[draft.type],10+2*w,89,w-3,()->draft.type=(draft.type+1)%TYPES.length);
        if(draft.kind==0)btn("攻擊 · "+draft.style(),10,107,w-3,sea,draft.strike!=0,()->draft.strike=(draft.strike+1)%3);
        else btn(AB[draft.save]+"豁免",10,107,w-3,()->draft.save=(draft.save+1)%6);
        btn("專注 "+on(draft.focus),10+w,107,w-3,()->draft.focus=!draft.focus);
        btn("取消編輯",10+2*w,107,w-3,rose,false,()->{if(page==14)go(9);editing=false;field.setText("");});
        label(part==2&&draft.kind==0?"第 1 欄為射程或近戰觸及格數，第 2 欄為尺寸。1 格 = 5 呎":tips[part],10,132,width-20,gold);
        btn("消耗 · "+COSTS[draft.cost],10,146,w-3,gold,true,()->draft.cost=(draft.cost+1)%4);
        label(page==14?"自訂項目 · 保留已消耗次數":"儲存會補滿此動作次數。",12+w,150,width-w-22,muted);
        btn("附加 · "+TRIGGERS[draft.trigger],10,165,w-3,sea,draft.trigger>0,()->draft.trigger=(draft.trigger+1)%TRIGGERS.length);
        if(draft.trigger>0){
            btn("持續 "+draft.duration+" 回合",10+w,165,w-3,()->draft.duration=draft.duration%10+1);
            label(draft.kind==0?"參戰命中時":draft.kind==1||draft.kind==2?"參戰豁免失敗時":draft.kind==4?"參戰直接生效":"請取消附加",10+2*w,169,w-3,gold);
        }else label("戰鬥限定 · 每格 5 呎",12+w,169,2*w-4,muted);
        input(tips[part],"儲存動作",()->{
            try{
                updateDraft();draft.validate();
                if(page==14){
                    check(editIntent!=null&&editIntent.current(view),"資料已變更，請重新編輯");
                    boolean ask=!view.gm&&(view.requireApproval||view.order.contains(a.id));
                    check(!ask||editIndex<0,"戰鬥與審核模式由 DM 修改既有項目");
                    emit(ask?"requestAction":"custom",editIndex,G.toJson(draft),editIndex<0?"":a.actions.get(editIndex).name,0,0);
                    go(9);tell(ask?"已送交 DM 審核":"已送出項目");
                }else emit(editIndex<0?"give":"edit",editIndex,G.toJson(draft),"",0,0);
                editing=false;field.setText("");setFocused(null);
            }catch(IllegalArgumentException bad){tell(bad.getMessage());}catch(Exception err){tell("請確認欄位，環位 0–9，次數 -1 至 999，DC 0–50");}
        });
    }
    void ruling(){
        Pending job=view.pending;Actor caster=view.get(job.source);
        if(caster==null)return;
        Action act=caster.actions.get(job.index);
        label((job.focusStage?"專注豁免 · ":"待裁定 · ")+job.heading+"   "+job.shared,10,51,width-20,gold);
        label(job.focusStage?"等待 "+view.waitingSaves+" 名角色維持專注，全部擲完後即結算。":job.waiting()?"等候 "+view.waitingSaves+" 名角色。可逐個代擲，或一次代擲剩餘豁免。":"點目標切換正常、半效、無效、加倍。確認後才扣資源。",10,65,width-20,muted);
        int per=max(1,(bottom-117)/18),end=limit(per,job.outcomes.size());
        for(int i=offset;i<end;i++){
            int k=i;Result row=job.outcomes.get(i);int y=80+(i-offset)*18;
            boolean manual=row.miss||act.kind==5;
            String detail=row.detail;
            if(job.focusStage&&(row.waiting||row.focusRoll!=null)){
                Actor target=view.get(row.target);
                int dc=focusDC(row.adjusted());
                detail=target.name+" · 承傷 "+row.adjusted()+" · 專注 DC"+dc+
                    (row.waiting?" · 待擲":" · "+row.focusRoll.desc()+(row.focusRoll.total()>=dc?" 維持":" 失去"));
            }
            label(detail,10,y+4,width-112,ink);
            if(job.waiting()){
                if(row.waiting&&view.ask!=null&&row.target.equals(view.ask.target()))btn("自己擲",width-97,y,87,sea,true,()->SaveDialog.show(true));
                else if(row.waiting)btn("代擲",width-97,y,87,gold,true,()->send(G.toJson(new Cmd("saveAnswer",view.rev,row.target,0,0,0,0,"",job.token))));
                continue;
            }
            String tag=manual?"─":(new String[]{"正常","半效","無效","加倍"})[row.override]+" "+row.adjusted();
            btn(tag,width-97,y,87,row.override==0?sea:gold,true,()->{if(!manual)doIt("decide",k);});
        }
        if(job.outcomes.size()>per)pager(10,bottom-36,width-20,per,job.outcomes.size());
        btn("取消整次動作",10,bottom-17,width/2-12,rose,false,()->doIt("reject"));
        if(job.waiting())btn("代擲剩餘豁免",width/2+2,bottom-17,width/2-12,sea,true,()->emit("saveAll",0,"",job.token,0,0));
        else {
            boolean prompt=!view.autoSave&&job.outcomes.stream().anyMatch(row->{
                Actor t=view.get(row.target);
                return t!=null&&!t.npc&&view.players.containsKey(t.owner)&&needsFocus(job,act,t,row);
            });
            btn(prompt?"確定傷害，請擲專注":"套用結果",width/2+2,bottom-17,width/2-12,sea,true,()->doIt("commit"));
        }
    }
    void notes(){
        Journal.Page note=view.pages.stream().filter(it->it.id().equals(entryId)).findFirst().orElse(null);
        int panel=max(97,width/3),x=panel+6,w=width-x-9;
        btn(view.gm?"+ 新手札":"公開手札",10,49,panel-15,sea,note==null,()->{
            entryId="";noteOp="newPage";field.setText("");setFocused(field);confirm="";
        });
        int per=max(1,(bottom-90)/18),end=limit(per,view.pages.size());
        for(int i=offset;i<end;i++){
            var page=view.pages.get(i);
            btn((page.shared()?"◇ ":"· ")+page.title(),10,69+(i-offset)*18,panel-15,page.shared()?sea:blue,page==note,()->{
                entryId=page.id();noteOp="pageBody";field.setText(view.gm?page.body():"");confirm="";readOffset=0;
            });
        }
        if(view.pages.size()>per)pager(10,bottom-17,panel-15,per,view.pages.size());
        if(note==null){
            label(view.gm?"新增後預設為草稿。":"請選取已公開的手札。",x,55,w,gold);
            if(view.gm){
                label("只有標題與正文能分享，私註永遠不公開。",x,72,w,muted);
                input("輸入手札標題","新增手札",()->{emit("newPage",0,field.getText(),"",0,0);field.setText("");offset=max(0,view.pages.size()+1-per);});
            }
            return;
        }
        label((note.shared()?"已公開 · ":"草稿 · ")+note.title(),x,54,w,gold);
        int y=72;
        if(view.gm){
            int col=w/3;String[] labels={"標題","正文","私註"},ops={"pageTitle","pageBody","pageSecret"},fields={note.title(),note.body(),note.secret()};
            for(int j=0;j<3;j++){
                int k=j;
                btn(labels[j],x+col*j,y,col-2,j==2?rose:sea,noteOp.equals(ops[j]),()->{noteOp=ops[k];field.setText(fields[k]);setFocused(field);});
            }
            y+=19;
            btn(note.shared()?"收回公開":"公開正文",x,y,w/2-2,gold,true,()->emit("publish",0,"",note.id(),0,0));
            btn(confirm.equals(note.id())?"確認刪除":"刪除",x+w/2,y,w/2-1,rose,false,()->{
                if(confirm.equals(note.id())){emit("dropPage",0,"",note.id(),0,0);entryId="";noteOp="newPage";field.setText("");}
                else confirm=note.id();
            });
            y+=22;
            input("手札內容","儲存"+labels[Arrays.asList(ops).indexOf(noteOp)],()->emit(noteOp,0,field.getText(),note.id(),0,0));
        }
        List<net.minecraft.text.OrderedText> lines=new ArrayList<>(textRenderer.wrapLines(Text.literal(note.body().isEmpty()?"（尚未填寫正文）":note.body()),w));
        int normal=lines.size();
        if(view.gm&&!note.secret().isEmpty())lines.addAll(textRenderer.wrapLines(Text.literal("【主持私註】"+note.secret()),w));
        int fit=max(1,(bottom-y)/12);
        readOffset=max(0,min(readOffset,lines.size()-fit));
        for(int j=readOffset;j<min(lines.size(),readOffset+fit);j++)g.drawTextWithShadow(textRenderer,lines.get(j),x,y+(j-readOffset)*12,j<normal?ink:rose);
        if(lines.size()>fit)hover="正文區滾輪翻閱 · 第 "+(readOffset+1)+"–"+(readOffset+fit)+" 行 / "+lines.size();
    }
    int readOffset;
    String actionInfo(Action f){
        if(f.kind==5)return f.note.isBlank()?"主持人裁定":f.note;
        String method=switch(f.kind){case 0->"命中"+sign(f.hit);case 1,2->AB[f.save]+" DC"+f.dc;default->"";};
        String range=f.shape==5?"":f.shape==2||f.shape==3?"自起點":"射程 "+f.range*5+" 呎";
        if(f.kind==0&&f.shape==0&&f.strike==1)range="近戰觸及 "+(f.range*5)+" 呎";
        if(f.shape>0&&f.shape<5)range+=" · "+f.size*5+" 呎";
        return method+" "+f.dice+(f.perLevel==null?"":"（每環 +"+f.perLevel+"）")+(f.kind==3?"":" "+TYPES[f.type])+" "+range+(f.focus?" · 專注":"")+f.rider();
    }
    void cardPreview(){
        int w=width-20;
        label((reviewing==null?"匯入預覽":reviewing.name()+" 送審")+" · "+preview.name(),10,52,w,gold);
        List<String> list=new ArrayList<>();
        if(!preview.source().isEmpty())list.add("來源 · "+preview.source());
        if(preview.actor()){
            Actor b=G.fromJson(preview.data(),Actor.class);
            list.add((b.npc?"NPC":"PC")+"   "+sizeLabel(b.stature)+"   HP "+b.hp+"/"+b.max+"    AC "+b.ac+"   移動 "+b.speed*5+" 呎");
            list.add("屬性 "+Arrays.toString(b.mod)+"   豁免 "+Arrays.toString(b.saves));
            list.add("抗性 "+b.res+"   免疫 "+b.immune+"   易傷 "+b.weak);
            list.add("技能 "+Arrays.toString(b.skills));
            if(!b.bio.isEmpty())list.add("簡介 "+b.bio);
            list.add("環位 1–9  "+Arrays.toString(Arrays.copyOfRange(b.cap,1,10)));
            long manual=b.actions.stream().filter(f->f.kind==5).count();
            list.add("數值結算 "+(b.actions.size()-manual)+" 項  ·  主持人裁定 "+manual+" 項");
            for(Action f:b.actions)list.add(f.label()+" · "+KINDS[f.kind]+" "+SHAPES[f.shape]+" "+actionInfo(f));
        }else{
            Action f=G.fromJson(preview.data(),Action.class);
            list.add(COSTS[f.cost]+" · "+KINDS[f.kind]+" · "+SHAPES[f.shape]);
            list.add(actionInfo(f));
            list.add("環位 "+f.slot+"   次數 "+(f.uses<0?"無限":f.uses)+(f.focus?" · 專注":""));
            if(f.kind!=5)list.add(f.note);
            list.add("將授予 · "+(reviewing!=null?reviewing.sheet().name:a==null?"未選角色":a.name));
        }
        if(preview.actor()&&reviewing==null&&!shelf.active&&!preview.source().startsWith("MCVTT ·")&&!G.fromJson(preview.data(),Actor.class).npc){
            btn("以此卡組建",width-90,48,80,blue,true,()->{
                shelf.draft=new CharBuilder();shelf.draft.setBase(G.fromJson(preview.data(),Actor.class));sheet.creation.open(0);
            });
        }
        int per=max(1,(bottom-110)/13),end=limit(per,list.size());
        for(int j=offset;j<end;j++)label(list.get(j),10,72+(j-offset)*13,w,ink);
        if(list.size()>per)pager(10,bottom-37,w,per,list.size());
        int part=w/3;
        btn("返回",10,bottom-18,part-2,()->{if(preview.source().startsWith("MCVTT ·")){sheet.creation.open(10);return;}preview=null;reviewing=null;offset=0;});
        if(reviewing!=null){
            var ticket=reviewing.key();
            if(view.gm){
                btn("退回",10+part,bottom-18,part-2,rose,false,()->emit("decline",0,"",ticket,cx,cz));
                btn("核准並交付",10+2*part,bottom-18,part-2,sea,true,()->emit("approve",0,"",ticket,cx,cz));
            }else btn("撤回申請",10+2*part,bottom-18,part-2,rose,false,()->emit("withdraw",0,"",ticket,cx,cz));
        }else if(!view.gm&&preview.actor()&&!G.fromJson(preview.data(),Actor.class).npc){
            if(!view.requireApproval){
                folio.inspect();boolean blank=folio.held()&&RoleCard.link(folio.stack()).isEmpty();
                btn(blank?"匯入並綁定":"匯入我的角色",10+part,bottom-18,part-2,sea,true,()->emit(blank?"cardImport":"myImport",folio.hand,preview.data(),"",cx,cz));
            }
            btn("送交 DM 審核",10+part*2,bottom-18,part-2,gold,true,()->emit("submit",0,preview.data(),"",0,0));
        }else if(!view.gm&&!preview.actor()&&a!=null&&view.can(a)&&!a.npc){
            btn("為 "+a.name+" 申請這項動作",10+part,bottom-18,part*2-2,gold,true,()->emit("requestAction",0,preview.data(),"",0,0));
        }else if(view.gm){
            if(preview.actor()&&!G.fromJson(preview.data(),Actor.class).npc){
                folio.inspect();boolean blank=folio.held()&&RoleCard.link(folio.stack()).isEmpty();
                btn(blank?"匯入並綁定":"匯入為我的 PC",10+part,bottom-18,part-2,blue,false,()->emit(blank?"cardImport":"myImport",folio.hand,preview.data(),"",cx,cz));
            }else if(preview.actor())btn("領怪物卡",10+part,bottom-18,part-2,gold,true,()->emit("template",0,preview.data(),"",0,0));
            btn(preview.actor()?"公開加入":"授予動作",10+part*2,bottom-18,part-2,sea,true,()->emit(preview.actor()?"import":"give",0,preview.data(),"",cx,cz));
        }
    }
    void options(){
        String[] items={"畫質   "+new String[]{"極簡","均衡","精緻"}[prefs.detail],"顯示距離   "+prefs.distance+" 格","世界棋子   "+on(prefs.actors),"世界名稱   "+on(prefs.names),"粒子與動態   "+on(prefs.flash),"系統擲骰紀錄   "+on(prefs.chat),"地圖格線   "+on(prefs.grid),"棋子頭像   "+on(prefs.faces)};
        int w=(width-18)/2;
        for(int j=0;j<items.length;j++){int k=j;btn(items[j],10+j%2*w,56+j/2*22,w-4,sea,false,()->{
            switch(k){
                case 0->prefs.detail=(prefs.detail+1)%3;
                case 1->prefs.distance=prefs.distance>=64?16:prefs.distance+24;
                case 2->prefs.actors=!prefs.actors;case 3->prefs.names=!prefs.names;
                case 4->prefs.flash=!prefs.flash;case 5->prefs.chat=!prefs.chat;
                case 6->prefs.grid=!prefs.grid;case 7->prefs.faces=!prefs.faces;
            }
            savePrefs();
        });}
        btn("地形底色   "+on(prefs.terrain),10,144,w-4,sea,false,()->{prefs.terrain=!prefs.terrain;savePrefs();});
        btn("角色表   "+(prefs.darkPaper?"深色":"羊皮紙"),10+w,144,w-4,()->{prefs.darkPaper=!prefs.darkPaper;savePrefs();});
        btn("角卡提示   "+on(prefs.hoverTips),10,162,w-4,()->{prefs.hoverTips=!prefs.hoverTips;savePrefs();});
        btn("只列可用項目   "+on(prefs.onlyReady),10+w,162,w-4,()->{prefs.onlyReady=!prefs.onlyReady;sheet.ready=prefs.onlyReady;savePrefs();});
        if(view.playing.containsKey(view.me))btn("結束扮演 · 恢復本人",10,30,width-20,gold,true,()->doIt("unplay"));
        if(bottom>196){
            btn("首頁立繪   "+on(prefs.portraits),10,179,w-4,sea,false,()->{prefs.portraits=!prefs.portraits;savePrefs();});
            btn("補領空白卡",10+w,179,w-4,gold,false,()->doIt("cardIssue"));
        }
    }
    String on(boolean yes){return yes?"開":"關";}
    public boolean mouseClicked(double x,double y,int b){
        sheet.dragSwitch=false;
        if(page!=0&&tray.press(x,y,b))return true;
        if(page!=0&&(!sheetMode||enter!=null)&&field.isMouseOver(x,y))return super.mouseClicked(x,y,b);
        setFocused(null);
        if(page==11&&b==0&&y<24&&folio.paint.dirty&&!confirm.equals("discard")){
            confirm="discard";tell("尚未套用，再按一次分頁才會放棄畫稿");return true;
        }
        if(page==11&&folio.paint.mouse((int)x,(int)y,b,false))return true;
        if(b==1&&page==13){sheet.creation.back();return true;}
        if(b==1&&page>=9&&page!=11){if(page==9&&folio.edit==0)close();else folio.key(256,0);return true;}
        if(b==0)for(Hit h:hits)if(h.at(x,y)){h.task.run();return true;}
        return true;
    }
    public boolean mouseDragged(double x,double y,int b,double dx,double dy){
        if(page==9&&sheet.dragSwitch&&b==0){
            boolean next=x>sheet.switchMid;
            if(sheet.editing!=next){sheet.editing=next;sheet.change(0);}
            return true;
        }
        if(page==11)return folio.paint.mouse((int)x,(int)y,b,true);
        return super.mouseDragged(x,y,b,dx,dy);
    }
    public boolean mouseScrolled(double x,double y,double h,double v){
        if(page==8&&x>max(97,width/3)){readOffset=max(0,readOffset-(int)signum(v)*2);return true;}
        offset=max(0,offset-(int)signum(v));return true;
    }
    public boolean keyPressed(int k,int scan,int flags){
        if(k==256&&page==14){go(9);return true;}
        if(k==256&&page==13){sheet.creation.back();return true;}
        if(k==256&&page==4&&sheetMode){if(preview!=null&&preview.source().startsWith("MCVTT ·"))sheet.creation.open(10);else go(9);return true;}
        if(k==256&&page==9&&!sheet.form.isEmpty()){sheet.change(sheet.tab);return true;}
        if(k==256&&page==9&&sheet.blank&&sheet.tab<0){sheet.backBlank();return true;}
        if(k==256&&page==9&&battleOnly&&folio.edit==0){go(0);return true;}
        if(k==256&&tray.expanded){tray.expanded=false;return true;}
        if(k==257||k==335){if(enter!=null)enter.run();return true;}
        if(aimKey.matchesKey(k,scan)&&!field.isFocused()&&page==0&&action>=0){worldAim();return true;}
        if(page>=9&&page!=13&&folio.key(k,flags))return true;
        if(k==256&&ruler){ruler=measuring=false;return true;}

        if(k==256&&action>=0){cancel();return true;}
        if(k==256&&(!sheetMode||page==9)&&home!=null){mc().setScreen(home);return true;}
        if(Client.open.matchesKey(k,scan)&&!field.isFocused()){
            if(sheetMode&&page==9){mc().setScreen(new StartScreen());return true;}
            if(page==11&&folio.paint.dirty)return folio.key(256,0);
            close();return true;
        }
        return super.keyPressed(k,scan,flags);
    }
    public void filesDragged(List<Path> paths){
        for(Path p:paths)try{
            String ext=p.getFileName().toString().toLowerCase(Locale.ROOT);
            if(page==12&&ext.endsWith(".png")){folio.look.select(p);return;}
            if(page>=9&&page<=12&&!(page==9&&sheet.blank)&&(ext.endsWith(".png")||ext.endsWith(".jpg")||ext.endsWith(".jpeg"))){
                folio.load(p);return;
            }
            if(ext.endsWith(".png")){
                check(page==1&&view.can(a),"請先在角色頁選自己的角色");
                var bytes=Wardrobe.load(p);
                emit("skin",slim?1:0,Base64.getEncoder().encodeToString(bytes),"",0,0);tell("已送出外觀");
            }else if(ext.endsWith(".zip")){
                shelf.local(p);
            }else if(ext.endsWith(".json")){
                if(Files.size(p)>4194304){shelf.local(p);continue;}
                var json=JsonParser.parseString(Files.readString(p));
                if(json.isJsonObject()&&!json.getAsJsonObject().has("name")&&SourceBook.supported(json.getAsJsonObject())){
                    shelf.local(p);continue;
                }
                var temp=new ArrayList<Catalog.Card>();Catalog.parse(json,temp,p.getFileName().toString());
                int n=Catalog.merge(cards,temp);go(4);field.setText("");offset=n==0?0:cards.size()-n;
                tell("新增 "+n+" 筆 · 略過重複 "+(temp.size()-n)+" 筆 · 請核對");if(n>0)saveCards();
            }else tell("請拖入 JSON 或 PNG");
        }catch(Exception|StackOverflowError err){tell(err.getClass()==IllegalArgumentException.class?err.getMessage():"無法讀取，請確認 JSON 欄位或 PNG 尺寸");}
    }
}
