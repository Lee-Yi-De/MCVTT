package star;

import java.util.*;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.text.Text;
import static star.Client.*;
import static star.Table.*;

/** The handbook links to the same server-checked actions as the character sheet. */
final class Handbook extends Screen {
    private static final int HOME=0, CARDS=1, CONSENT=2, MONSTERS=3, INVITE=4, BESTIARY=5, TOOLS=6;
    private static final int NORMAL=0, ACCENT=1, WARNING=2, ROWS=4;
    private final Screen parent;
    private final Deque<Integer> history=new ArrayDeque<>();
    private int tab,page,x,y,w,half,inventory,ticks;
    private String heading="",hint="",message="";
    private long lastNotice;
    private View seen;
    private List<?> shown=List.of();
    private record Prompt(String op,String id,List<?> state){}
    private Prompt prompt;

    Handbook(int start){this(start,null);}
    Handbook(int start,Screen parent){
        super(Text.literal("MCVTT · 團務"));tab=start;this.parent=parent;lastNotice=until;
    }
    private boolean ready(){return view!=null&&view.party!=null&&mc().player!=null;}
    private void open(int next){
        if(tab==next)return;
        if(history.contains(next)){while(history.pop()!=next){}}
        else if(tab!=CARDS&&tab!=CONSENT||next!=CARDS&&next!=CONSENT)history.push(tab);
        tab=next;page=0;message="";rebuild();
    }
    @Override public void close(){
        if(!ready()){mc().setScreen(null);return;}
        if(prompt!=null){prompt=null;message="";rebuild();}
        else if(!history.isEmpty()){tab=history.pop();page=0;message="";rebuild();}
        else mc().setScreen(parent);
    }
    private void rebuild(){setFocused(null);clearChildren();init();}
    public boolean shouldPause(){return false;}
    public void renderBackground(DrawContext g,int x,int y,float d){}

    private String name(String id){return view.players.getOrDefault(id,view.party.names().getOrDefault(id,id));}
    private boolean mine(Actor a){return !a.npc&&view.me.equals(a.owner);}
    private boolean monster(Actor a){return a.npc&&view.can(a);}
    private boolean leader(){return view.me.equals(view.party.lead());}
    private boolean inPack(Actor a){return CardAlbum.carries(mc().player.getInventory(),a.id);}
    private List<Actor> roster(){
        return view.actors.stream().filter(a->tab==MONSTERS?monster(a):mine(a)).toList();
    }
    // Compare only the information that was offered on this page. A different
    // group's turn, unrelated HP edits or a new log entry must not undo consent.
    private List<?> state(){
        var p=view.party;
        var data=new ArrayList<Object>();
        Collections.addAll(data,view.me,view.gm,tab);
        if(tab==INVITE||tab==CONSENT){
            Collections.addAll(data,p.director(),p.blocked(),p.invitations(),p.members(),p.books(),p.names(),view.players);
        }else if(tab==CARDS||tab==MONSTERS){
            Collections.addAll(data,view.playing.get(view.me),Flow.held(view),view.order,view.busy);
            if(tab==CARDS)data.add(CardAlbum.carries(mc().player.getInventory(),""));
            for(var a:roster())Collections.addAll(data,a.id,a.name,a.companion,a.hp,a.max,a.body,inPack(a));
        }else if(tab==HOME||tab==TOOLS){
            Collections.addAll(data,p.lead(),p.members(),view.order,view.turn,view.round,view.prompts,view.busy,
                view.pending==null?"":view.pending.token,view.waitingSaves,view.inbox.size(),Flow.canInvite(view));
            for(var a:view.actors)if(view.can(a))Collections.addAll(data,a.id,a.name,a.npc,a.companion,a.enrolled,a.body);
        }
        return data;
    }
    private boolean current(){
        if(!ready()){mc().setScreen(null);return false;}
        int n=mc().player.getInventory().getChangeCount();
        if(seen==view&&(tab!=CARDS&&tab!=MONSTERS||inventory==n))return true;
        seen=view;inventory=n;
        if(prompt!=null){
            if(prompt.state.equals(Flow.context(view,prompt.op,prompt.id)))return true;
            prompt=null;message="資料已更新，請重新確認。";
        }else if(shown.equals(state()))return true;
        rebuild();return false;
    }
    public void tick(){
        // Slot sync can replace a stack without changing the inventory counter.
        if((tab==CARDS||tab==MONSTERS)&&++ticks%10==0)seen=null;
        current();
    }

    private String fit(String s,int width){
        return textRenderer.getWidth(s)<=width?s:textRenderer.trimToWidth(s,Math.max(0,width-10))+"…";
    }
    /** Native buttons retain keyboard activation, narration, focus and tooltips. */
    private final class Tile extends ButtonWidget {
        final String label,sub;
        final int tone;
        Tile(String title,String desc,int dx,int dy,int bw,int bh,int tone,Runnable action){
            super(Handbook.this.x+dx,Handbook.this.y+dy,bw,bh,Text.literal(title+(desc.isEmpty()?"":"  "+desc)),
                button->{if(current())action.run();},DEFAULT_NARRATION_SUPPLIER);
            label=title;sub=desc;this.tone=tone;
            if(!fit(title,bw-12).equals(title)||!fit(desc,bw-12).equals(desc))setTooltip(Tooltip.of(getMessage()));
        }
        @Override protected void renderWidget(DrawContext g,int mx,int my,float dt){
            int l=getX(),t=getY(),r=getRight(),b=getBottom();
            int ink=tone==ACCENT?Desk.gold:tone==WARNING?Desk.rose:Desk.ink;
            int fill=tone==ACCENT?0xff4a3531:tone==WARNING?0xff472630:0xff2d323f;
            boolean over=isHovered()||isFocused();
            g.fill(l,t,r,b,over?0xff514354:fill);
            g.drawBorder(l,t,getWidth(),getHeight(),over?0xfff3da96:tone==ACCENT?0xffae8959:0xff454858);
            if(sub.isEmpty())g.drawCenteredTextWithShadow(textRenderer,fit(label,getWidth()-8),(l+r)/2,(t+b-9)/2,ink);
            else{
                if(tone==ACCENT)g.fill(l,t,l+2,b,0xffe6bd70);
                int cy=(t+b)/2;
                g.drawTextWithShadow(textRenderer,fit(label,getWidth()-12),l+6,cy-10,ink);
                g.drawTextWithShadow(textRenderer,fit(sub,getWidth()-12),l+6,cy+1,Desk.muted);
            }
        }
    }
    private void tile(String name,String detail,int dx,int dy,int bw,int bh,int tone,Runnable go){
        addDrawableChild(new Tile(name,detail,dx,dy,bw,bh,tone,go));
    }
    private void key(String label,int dx,int dy,int bw,Runnable go){
        tile(label,"",dx,dy,bw,19,NORMAL,go);
    }
    private void act(String op,String actor,String arg){
        message="";lastNotice=until;
        send(G.toJson(new Cmd(op,view.rev,actor,0,0,0,0,"",arg)));
    }
    private void confirm(String op,String id){
        prompt=new Prompt(op,id,Flow.context(view,op,id));message="";rebuild();
    }
    private void accept(){
        var choice=prompt;prompt=null;
        if(choice.op.equals("stop")||choice.op.equals("exitHold")){
            act(choice.op,choice.id,"");mc().setScreen(null);
        }else{act(choice.op,"",choice.id);rebuild();}
    }
    private void confirmation(){
        String id=prompt.id;
        String button;
        switch(prompt.op){
            case "stop" -> {
                heading="結束本團戰鬥？";button="確認結束";
                hint="第 "+view.round+" 輪，共 "+view.order.size()+" 名角色。結束後會清空先攻順序，解除本場移動限制。";
            }
            case "exitHold" -> {
                heading="退出先攻？";button="確認退出";
                hint="只讓你正扮演的角色離開這一場。保留角卡與 DM 授權，涉及這名角色的待裁定動作會取消。";
            }
            case "trustDM" -> {
                heading="同意 "+name(id)+" 主持？";button="確認同意";
                hint="對方可管理你的全部角色卡、先攻與戰鬥。"+(view.party.director().isEmpty()?"可在「DM 與封鎖」撤回。":"會取代原本的 DM，並退出原團先攻。");
            }
            case "revokeDM" -> {
                heading="撤回 "+name(id)+" 的授權？";button="確認撤回";
                hint="對方將無法再主持你的角色。你的角色會退出對方的先攻，相關待裁定動作會取消。";
            }
            default -> {
                heading="封鎖 "+name(id)+"？";button="確認封鎖";
                hint="撤銷雙方的主持權限與邀請，阻擋模組私訊。原版聊天不受影響。解除封鎖後仍需重新授權。";
            }
        }
        key("取消",0,171,half,this::close);
        tile(button,"",half+6,171,half,19,prompt.op.equals("trustDM")?ACCENT:WARNING,this::accept);
    }
    private void desk(int p,Actor a){
        if(a!=null)selected=a.id;
        Desk d=new Desk();d.home=this;d.battleOnly=p==0;mc().setScreen(d);d.go(p);
        if(p==4)d.inboxMode=true;
    }
    enum Suggestion { REVIEW, CURRENT, BEGIN, INVITE, PRACTICE, PLACE, ROSTER }
    record Next(Suggestion action,long enrolled,long summoned){}
    /** Decision logic also used by headless regression checks. */
    static final class Flow {
        private static boolean held(View v){return !v.party.lead().isEmpty()&&!v.party.books().contains(v.party.lead());}
        private static boolean canInvite(View v){
            return v.players.keySet().stream().anyMatch(id->!id.equals(v.me)&&!v.party.blocked().contains(id));
        }
        static List<?> context(View v,String op,String id){
            var p=v.party;
            if(op.equals("stop")||op.equals("exitHold"))
                return Arrays.asList(v.me,v.gm,p.lead(),held(v),v.order,v.turn,v.round,v.busy,
                    v.playing.get(v.me),v.pending==null?"":v.pending.token,v.notice==null?"":v.notice.token());
            return List.of(v.me,v.players.getOrDefault(id,p.names().getOrDefault(id,id)),p.director(),
                p.invitations().contains(id),p.members().contains(id),p.blocked().contains(id),
                p.books().contains(id),v.players.containsKey(id));
        }
        static Next suggestion(View v){
            Actor turn=v.get(v.turn);
            long enrolled=v.actors.stream().filter(a->v.can(a)&&a.enrolled).count();
            long summoned=v.actors.stream().filter(a->v.can(a)&&a.npc&&!a.body.isEmpty()).count();
            boolean free=turn==null&&v.order.isEmpty()&&!v.busy&&v.party.lead().isEmpty();
            Suggestion action;
            if(v.pending!=null)action=Suggestion.REVIEW;
            else if(turn!=null&&v.me.equals(v.party.lead())&&v.can(turn))action=Suggestion.CURRENT;
            else if(free&&enrolled>0)action=Suggestion.BEGIN;
            else if(free&&summoned==0&&v.actors.stream().anyMatch(a->a.npc&&!a.companion&&v.can(a)))action=Suggestion.PLACE;
            else if(free&&v.party.members().isEmpty()&&summoned==0)action=canInvite(v)?Suggestion.INVITE:Suggestion.PRACTICE;
            else action=Suggestion.ROSTER;
            return new Next(action,enrolled,summoned);
        }
    }
    private void home(){
        var p=view.party;
        var turn=view.get(view.turn);
        var step=Flow.suggestion(view);
        heading="DM 手冊  ·  "+p.members().size()+" 人授權";
        if(step.action()==Suggestion.REVIEW){
            tile("開啟裁定",view.waitingSaves>0?"還有 "+view.waitingSaves+" 人待擲豁免":"檢查結果後套用，或取消這次動作",0,35,w,34,ACCENT,()->desk(5,null));
        }else if(step.action()==Suggestion.CURRENT){
            tile("第 "+view.round+" 輪  ·  "+turn.title(),turn.npc?"點此指揮當前怪物":"由玩家行動，點此查看角色動作",0,35,w,34,ACCENT,()->QuickActions.open(view.get(view.turn)));
        }else if(step.action()==Suggestion.BEGIN){
            tile("開始本團先攻","已有 "+step.enrolled()+" 名角色登記，確認到齊後按這裡",0,35,w,34,ACCENT,()->{act("beginLive","","");mc().setScreen(null);});
        }else if(step.action()==Suggestion.PRACTICE){
            tile("先領一隻練習怪物","自己玩也能試。打開圖鑑，先選「領霧牙狼」",0,35,w,34,ACCENT,()->open(BESTIARY));
        }else if(step.action()==Suggestion.PLACE){
            tile("查看已領的怪物","手持怪物卡，對地面 Shift＋右鍵召喚。卡不見可補領",0,35,w,34,ACCENT,()->open(MONSTERS));
        }else{
            boolean first=step.action()==Suggestion.INVITE;
            String next=turn!=null?"本團第 "+view.round+" 輪":first?"邀請朋友一起玩":view.busy?"等待動作結算":"準備本場先攻";
            String detail=turn!=null||view.busy?"在「先攻與回合」查看順序":first?"想先自己試玩，可從怪物圖鑑領一隻霧牙狼":"請玩家按 "+quickKey.getBoundKeyLocalizedText().getString()+" 骰先攻，怪物由你登記";
            tile(next,detail,0,35,w,34,ACCENT,()->{if(first)open(INVITE);else desk(0,null);});
        }
        tile("邀請玩家","選擇在線的夥伴",0,77,half,32,NORMAL,()->open(INVITE));
        tile("怪物圖鑑","領練習卡或搜尋書庫",half+6,77,half,32,NORMAL,()->open(BESTIARY));
        tile("我的怪物","已召喚 "+step.summoned()+" 隻，指揮或收回",0,114,half,32,NORMAL,()->open(MONSTERS));
        tile("先攻與回合",turn==null?"登記與核對參戰角色":"查看順序、交給下一位",half+6,114,half,32,NORMAL,()->desk(0,null));
        tile("找召喚物","在小地圖上追蹤",0,151,half,32,NORMAL,()->WorldMap.open(true));
        tile("主持工具",leader()?"裁定、手札、結束戰鬥":"裁定、手札、反應提示",half+6,151,half,32,NORMAL,()->open(TOOLS));
        hint=leader()?"手持 DM 手冊右鍵點自己的怪物，直接指揮。":"玩家可按 "+Client.open.getBoundKeyLocalizedText().getString()+" → DM 與封鎖，選擇是否同意主持。";
    }
    private void tools(){
        heading="主持工具";
        tile(view.pending==null?"進階裁定":"開啟裁定","戰局、角色、狀態與團骰",0,36,half,32,NORMAL,()->desk(5,null));
        tile("主持手札","寫筆記或公開講義",half+6,36,half,32,NORMAL,()->desk(8,null));
        tile("我的角卡","查看與切換自己的角色",0,73,half,32,NORMAL,()->open(CARDS));
        tile("DM 與封鎖","管理我授權的主持人",half+6,73,half,32,NORMAL,()->open(CONSENT));
        int row=111;
        if(!view.inbox.isEmpty()){
            key("待審項目  ·  "+view.inbox.size(),0,row,w,()->desk(4,null));row+=25;
        }
        if(view.party.lead().isEmpty()||leader()){
            tile("借機攻擊提示　"+(view.prompts?"已開啟":"已關閉"),"",0,row,w,19,view.prompts?ACCENT:NORMAL,()->act("promptMode","",""));
            row+=25;
        }
        if(leader())tile("結束本團戰鬥","",0,row,w,19,WARNING,()->confirm("stop",""));
        hint="開啟提示後，離開近戰觸及時會停步，最多等候 12 秒。";
    }
    private void bestiary(){
        heading="怪物圖鑑";
        tile("領霧牙狼","近戰與錐形束縛",0,42,half,34,ACCENT,()->practice(false));
        tile("領燼燈骷髏","遠攻與範圍失明",half+6,42,half,34,NORMAL,()->practice(true));
        tile("搜尋 MM / XMM  ·  5etools 書庫","從有權使用的書庫選怪物",0,84,w,34,NORMAL,()->{
            Desk d=new Desk();d.home=this;mc().setScreen(d);d.bestiary=true;d.shelf.filter="monster";d.shelf.open(1);
        });
        key("我的怪物",0,133,half,()->open(MONSTERS));
        key("找召喚物",half+6,133,half,()->WorldMap.open(true));
        hint="兩種練習怪物可直接領卡。手持怪物卡，對地面 Shift＋右鍵召喚。";
    }
    private void practice(boolean caster){
        send(G.toJson(new Cmd("template",view.rev,"",0,0,0,0,G.toJson(Catalog.practice(caster)),"")));
        mc().setScreen(null);
    }
    private void tabs(){
        if(tab==INVITE||tab==MONSTERS)return;
        int n=view.gm?3:2,cell=(w-(n-1)*4)/n;
        tile("我的角卡","",0,31,cell,18,tab==CARDS?ACCENT:NORMAL,()->open(CARDS));
        tile("DM 與封鎖","",cell+4,31,cell,18,tab==CONSENT?ACCENT:NORMAL,()->open(CONSENT));
        if(view.gm)key("主持",2*(cell+4),31,cell,()->open(HOME));
    }
    private void paginate(int count){
        int pages=Math.max(1,(count+ROWS-1)/ROWS);
        page=Math.min(page,pages-1);
        if(pages>1)heading+="   "+(page+1)+" / "+pages;
        if(page>0)key("‹ 上頁",0,166,63,()->{page--;message="";rebuild();});
        if(page+1<pages)key("下頁 ›",w-63,166,63,()->{page++;message="";rebuild();});
    }
    private void actors(){
        boolean npc=tab==MONSTERS;
        heading=npc?"我的怪物":"我的角卡";
        tabs();
        var list=roster();
        paginate(list.size());
        hint=npc?"點名稱查看怪物卡。手持 DM 手冊右鍵點怪物可直接指揮。":"點名稱開卡。卡在背包或角卡冊內，按「扮演」即可切換。";
        boolean blank=!npc&&CardAlbum.carries(mc().player.getInventory(),"");
        if(list.isEmpty()&&blank){
            tile("已有空白卡，回首頁開始建角","卡在冊內時，請先用「取出」拿回實體卡。",0,75,w,36,ACCENT,()->mc().setScreen(new StartScreen()));
        }else if(list.isEmpty()){
            tile(npc?"尚未領取怪物":"尚未建立角色",npc?"打開怪物圖鑑，先領一隻練習怪物":"取得空白卡，手持右鍵後輸入名字",
                0,75,w,36,ACCENT,()->{if(npc)open(BESTIARY);else issue();});
        }else{
            for(int i=page*ROWS;i<Math.min((page+1)*ROWS,list.size());i++){
                int line=(npc?39:54)+(i%ROWS)*(npc?31:27);
                Actor a=list.get(i);
                boolean active=a.id.equals(view.playing.get(view.me)),carried=inPack(a);
                int buttons=npc?168:142;
                String tag=npc?(a.body.isEmpty()?"未召喚":"在場"):(active?"扮演中":carried?"隨身":"缺卡");
                if(a.companion)tag="夥伴 · "+tag;
                tile(a.title(),tag+"  HP "+a.hp+"/"+a.max,0,line,w-buttons-4,npc?28:25,active?ACCENT:NORMAL,()->desk(9,a));
                int left=w-buttons,top=line+(npc?4:3);
                if(npc){
                    key("外觀",left,top,41,()->{selected=a.id;Desk d=new Desk();mc().setScreen(d);d.folio.look.open();});
                    key("指揮",left+44,top,46,()->QuickActions.open(view.get(a.id)));
                    if(a.body.isEmpty()&&carried)
                        key("如何召喚",left+93,top,75,()->message="若卡在冊內，先取出。手持怪物卡對地面 Shift＋右鍵召喚。");
                    else key(a.body.isEmpty()?"領怪物卡":"收回",left+93,top,75,()->{
                        if(!a.body.isEmpty()&&(view.order.contains(a.id)||view.busy))message="先完成結算，並在「先攻與回合」讓怪物退出先攻。";
                        else act(a.body.isEmpty()?"cardPrint":"recall",a.id,"");
                    });
                }else if(active&&view.order.contains(a.id)&&Flow.held(view)){
                    key("退出先攻",left,top,buttons,()->confirm("exitHold",a.id));
                }else{
                    key(active?"恢復本人":carried?"扮演":"補領角卡",left,top,79,()->{
                        if(active&&view.order.contains(a.id)){message="請先完成戰鬥，或請 DM 讓你的角色退出先攻。";return;}
                        act(active?"unplay":carried?"playPack":"cardPrint",a.id,"");
                        if(active)mc().setScreen(null);
                    });
                    key("動作",left+83,top,59,()->QuickActions.open(view.get(a.id)));
                }
            }
            if(npc)key("怪物圖鑑",67,166,w-134,()->open(BESTIARY));
            else if(blank)key("如何開新卡",67,166,w-134,()->message="已有空白卡。若在冊內，先取出，再手持右鍵輸入名稱。");
            else key("＋ 領空白卡",67,166,w-134,this::issue);
        }
    }
    private void issue(){act("cardIssue","","");mc().setScreen(null);}
    private void people(){
        var p=view.party;
        boolean ask=tab==INVITE;
        heading=ask?"邀請玩家":"DM 與封鎖";
        tabs();
        var ids=new LinkedHashSet<String>();
        if(!ask){ids.add(p.director());ids.addAll(p.invitations());ids.addAll(p.blocked());ids.addAll(p.books());}
        ids.addAll(view.players.keySet());ids.remove("");ids.remove(view.me);
        var list=new ArrayList<>(ids);paginate(list.size());
        hint=ask?"受邀玩家按 "+Client.open.getBoundKeyLocalizedText().getString()+" → DM 與封鎖，可同意、拒絕或封鎖。":"同意主持會授權你的所有角色卡，可隨時撤回。原版聊天不受封鎖影響。";
        if(list.isEmpty()){
            tile("還沒有其他玩家在線","朋友加入後，名單會自動更新。按這裡返回。",0,73,w,39,NORMAL,this::close);
            return;
        }
        for(int i=page*ROWS;i<Math.min(page*ROWS+ROWS,list.size());i++){
            String id=list.get(i);
            int line=(ask?38:54)+(i%ROWS)*(ask?31:27),top=line+(ask?4:3);
            boolean blocked=p.blocked().contains(id),mine=p.director().equals(id),invited=p.invitations().contains(id);
            boolean carries=p.books().contains(id)&&view.players.containsKey(id);
            String status=blocked?"已封鎖":mine?"我的 DM":invited?(carries?"已邀請你":"邀請中 · 未持書"):p.members().contains(id)?"已授權你":carries?"可擔任 DM":"玩家";
            int left=w-158;
            tile(name(id),status,0,line,left-4,ask?28:25,mine||invited?ACCENT:NORMAL,()->message=name(id)+" · "+status);
            if(blocked)key("解除封鎖",left,top,158,()->act("unblockDM","",id));
            else{
                if(ask){
                    if(!p.members().contains(id))key("邀請",left,top,92,()->act("inviteDM","",id));
                }else if(mine)key("撤回授權",left,top,92,()->confirm("revokeDM",id));
                else{
                    if(carries)key("同意",left,top,invited?45:92,()->confirm("trustDM",id));
                    if(invited)key("拒絕",left+48,top,44,()->act("declineDM","",id));
                }
                key("封鎖",left+96,top,62,()->confirm("blockDM",id));
            }
        }
    }
    @Override protected void init(){
        if(!ready())return;
        w=Math.min(378,width-30);w-=w%2;half=(w-6)/2;x=(width-w)/2;y=(height-228)/2;
        seen=view;inventory=mc().player.getInventory().getChangeCount();
        if(!view.gm&&tab!=CARDS&&tab!=CONSENT){history.clear();tab=CARDS;page=0;prompt=null;}
        if(prompt!=null&&!prompt.state.equals(Flow.context(view,prompt.op,prompt.id))){prompt=null;message="資料已更新，請重新確認。";}
        shown=state();hint="";
        if(prompt!=null){confirmation();return;}
        boolean dm=tab!=CARDS&&tab!=CONSENT;
        key(dm?"DM 教學":"玩家教學",w-117,5,67,()->Guide.read.accept(dm?Guide.DM.pages:Guide.PLAYER.pages));
        key(parent!=null||!history.isEmpty()?"返回":"關閉",w-46,5,46,this::close);
        switch(tab){
            case HOME->home();
            case TOOLS->tools();
            case BESTIARY->bestiary();
            case CONSENT,INVITE->people();
            default->actors();
        }
    }
    public void render(DrawContext g,int mx,int my,float dt){
        if(!ready())return;
        g.fill(0,0,width,height,0x81090810);
        g.fill(x-8,y,x+w+8,y+228,0xfe1b1e27);
        g.fill(x-7,y+1,x+w+7,y+28,0xff57202b);
        g.drawBorder(x-8,y,w+16,228,0xffaa8653);
        g.drawTextWithShadow(textRenderer,fit(heading,prompt!=null?w:w-122),x+1,y+10,Desk.gold);
        if(prompt!=null){
            int line=y+51;
            for(var part:textRenderer.wrapLines(Text.literal(hint),w-18)){
                g.drawText(textRenderer,part,x+9,line,Desk.ink,false);line+=14;
            }
        }else{
            g.fill(x,y+190,x+w,y+191,0xff48404a);
            String s=until>lastNotice&&until>System.currentTimeMillis()?notice:message.isEmpty()?hint:message;
            int line=y+196;
            for(var part:textRenderer.wrapLines(Text.literal(s),w-6)){
                if(line>y+209)break;
                g.drawText(textRenderer,part,x+3,line,Desk.sea,false);line+=12;
            }
        }
        super.render(g,mx,my,dt);
    }
}
