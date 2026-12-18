package star;

import java.util.*;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.text.Text;
import static star.Client.*;
import static star.Table.*;

/** Pocket roster, personal consent and short DM menus. No simulated inventory. */
final class Handbook extends Screen {
    int tab,page;int inventory;
    long stamp;boolean wasGM;Set<String> holders=Set.of();
    String confirm="",note="";
    Handbook(int start){super(Text.literal("MCVTT · 團務"));tab=start;}
    boolean ready(){return view!=null&&view.party!=null;}
    void jump(int next){tab=next;page=0;note=confirm="";rebuild();}
    void rebuild(){clearChildren();init();}
    public boolean shouldPause(){return false;}
    public void renderBackground(DrawContext g,int x,int y,float d){}
    public void tick(){
        if(!ready()){close();return;}
        if(stamp!=view.rev||tab==1&&mc().player!=null&&inventory!=mc().player.getInventory().getChangeCount()||wasGM!=view.gm||!holders.equals(view.party.books())){confirm="";rebuild();}
    }
    void key(String label,int x,int y,int w,Runnable go){
        var shortLabel=textRenderer.trimToWidth(label,w-7);
        var b=addDrawableChild(ButtonWidget.builder(Text.literal(shortLabel),k->{
            if(!ready()||stamp!=view.rev){if(ready())rebuild();return;}
            go.run();
        }).dimensions(width/2-143+x,height/2-105+y,w,18).build());
        if(!shortLabel.equals(label))b.setTooltip(Tooltip.of(Text.literal(label)));
    }
    void act(String op,String actor,String arg){
        send(G.toJson(new Cmd(op,stamp,actor,0,0,0,0,"",arg)));
    }
    void relation(String op,String id){
        if((op.equals("trustDM")||op.equals("blockDM"))&&!confirm.equals(op+id)){
            confirm=op+id;
            note=op.equals("trustDM")?"再按同意授權全部角卡與先攻，取代原 DM":"再按封鎖，撤銷授權與邀請並阻擋模組私訊";
            rebuild();return;
        }
        confirm="";note="";act(op,"",id);
    }
    void desk(int p,Actor a){
        if(a!=null)selected=a.id;
        Desk d=new Desk();mc().setScreen(d);d.go(p);
    }
    void bestiary(){
        key("搜尋 MM / XMM  ·  5etools 書庫",0,47,286,this::catalog);
        key("領霧牙狼  ·  近戰、錐形束縛",0,72,286,()->practice(false));
        key("領燼燈骷髏  ·  遠攻、範圍失明",0,97,286,()->practice(true));
        key("我的怪物",0,125,141,()->jump(3));
        key("回手冊",145,125,141,()->jump(0));
        note="下方兩種為原創練習怪物。領卡後手持卡片，對地面 Shift＋右鍵召喚。";
    }
    void practice(boolean caster){
        actTemplate(G.toJson(Catalog.practice(caster)));close();
    }
    void actTemplate(String json){send(G.toJson(new Cmd("template",stamp,"",0,0,0,0,json,"")));}
    void catalog(){
        Desk d=new Desk();mc().setScreen(d);d.bestiary=true;d.shelf.filter="monster";d.shelf.open(1);
    }
    String name(String id){
        return view.players.getOrDefault(id,view.party.names().getOrDefault(id,id));
    }
    void home(){
        key("怪物圖鑑",0,48,141,()->jump(5));
        key("我的怪物",145,48,141,()->jump(3));
        key("邀請玩家",0,71,141,()->jump(4));
        key("先攻與回合",145,71,141,()->desk(0,null));
        key(view.pending==null?"進階裁定":"待裁定・開啟",0,94,141,()->desk(5,null));
        key("主持手札",145,94,141,()->desk(8,null));
        key("閱讀 DM 手冊",0,117,141,()->Guide.read.accept(Guide.DM.pages));
        key("玩家授權與封鎖",145,117,141,()->jump(2));
        if(view.order.isEmpty())key("開始本團先攻",0,143,286,()->{act("beginLive","","");close();});
        else if(view.party.lead().equals(view.me)){
            key("當前角色",0,143,141,()->QuickActions.open(view.get(view.turn)));
            key(confirm.equals("stop")?"再按結束":"結束本團戰鬥",145,143,141,()->{
                if(!confirm.equals("stop")){confirm="stop";rebuild();}else{act("stop","","");close();}
            });
        }
        if(view.party.lead().isEmpty()||view.party.lead().equals(view.me))
            key("借機攻擊提示 · "+(view.prompts?"開啟":"關閉"),0,163,286,()->act("promptMode","",""));
        note=view.prompts?"跨出近戰觸及時停步，等候反應最多 12 秒。按 B 可重開。":"手冊右鍵點召喚物。開啟提示可在離開觸及前停步。";
    }
    void actors(){
        inventory=mc().player.getInventory().getChangeCount();
        boolean npc=tab==3;
        var list=view.actors.stream().filter(a->npc?a.npc&&view.can(a):!a.npc&&view.me.equals(a.owner)).toList();
        if(list.isEmpty())note=npc?"先到怪物圖鑑領卡，再 Shift＋右鍵召喚":"先領空白卡，拿在手中按右鍵建立";
        paginate(list.size());
        for(int i=page*5;i<Math.min(page*5+5,list.size());i++){
            int y=45+22*(i%5);Actor a=list.get(i);boolean active=a.id.equals(view.playing.get(view.me));
            boolean inPack=mc().player.getInventory().contains(s->a.id.equals(RoleCard.link(s)));
            key((active?"▶ ":"")+a.title()+" · "+a.hp+"/"+a.max,0,y,npc?98:133,()->desk(9,a));
            if(npc){
                key("Skin",101,y,42,()->{selected=a.id;Desk d=new Desk();mc().setScreen(d);d.folio.look.open();});
                key("指揮",146,y,60,()->QuickActions.open(a));
                key(a.body.isEmpty()?"領怪物卡":"收回",209,y,77,()->act(a.body.isEmpty()?"cardPrint":"recall",a.id,""));
            }else if(active&&view.order.contains(a.id)&&!view.party.lead().isEmpty()&&!view.party.books().contains(view.party.lead())){
                key(confirm.equals("exit"+a.id)?"確認退出":"退出先攻",136,y,149,()->{
                    if(!confirm.equals("exit"+a.id)){confirm="exit"+a.id;note="只退出本場，保留角卡與主持授權";rebuild();}
                    else{act("exitHold",a.id,"");close();}
                });
            }else{
                key(active?"恢復本人":inPack?"切換扮演":"補領角卡",136,y,78,()->{
                    act(active?"unplay":inPack?"playPack":"cardPrint",a.id,"");
                    if(active)close();
                });
                key("動作",217,y,69,()->QuickActions.open(a));
            }
        }
        if(!npc)key("＋ 領空白卡",72,156,142,()->{act("cardIssue","","");close();});
        else key("＋ 怪物圖鑑",72,156,142,()->jump(5));
    }
    void paginate(int count){
        int pages=Math.max(1,(count+4)/5);page=Math.min(page,pages-1);
        if(page>0)key("‹ 上頁",0,156,65,()->{page--;confirm="";note="";rebuild();});
        if(page+1<pages)key("下頁 ›",221,156,65,()->{page++;confirm="";note="";rebuild();});
    }
    void people(){
        var p=view.party;
        boolean ask=tab==4;
        var ids=new LinkedHashSet<String>();
        if(!ask){ids.add(p.director());ids.addAll(p.invitations());ids.addAll(p.blocked());}
        ids.addAll(view.players.keySet());ids.remove("");ids.remove(view.me);
        var list=new ArrayList<>(ids);paginate(list.size());
        if(note.isEmpty())note=ask?"收到邀請後，玩家可同意、拒絕或封鎖":"授權涵蓋全部角卡。可隨時撤回，封鎖不影響原版聊天";
        for(int i=page*5;i<Math.min(page*5+5,list.size());i++){
            String id=list.get(i);int y=45+22*(i%5);
            boolean blocked=p.blocked().contains(id),mine=p.director().equals(id),invited=p.invitations().contains(id);
            String status=blocked?"已封鎖":mine?"我的 DM":invited?"邀請":p.members().contains(id)?"已加入":p.books().contains(id)?"持書":"玩家";
            key(name(id)+" · "+status,0,y,112,()->{note=name(id)+" · "+status;});
            if(blocked)key("解除封鎖",115,y,171,()->relation("unblockDM",id));
            else{
                if(ask){
                    if(!p.members().contains(id))key("邀請",115,y,95,()->relation("inviteDM",id));
                }else if(mine)key("撤回授權",115,y,95,()->relation("revokeDM",id));
                else{
                    if(p.books().contains(id))key(confirm.equals("trustDM"+id)?"確認":"同意",115,y,47,()->relation("trustDM",id));
                    if(invited)key("拒絕",164,y,46,()->relation("declineDM",id));
                }
                key(confirm.equals("blockDM"+id)?"確認封鎖":"封鎖",213,y,73,()->relation("blockDM",id));
            }
        }
    }
    protected void init(){
        if(!ready())return;stamp=view.rev;wasGM=view.gm;holders=view.party.books();
        if(!view.gm&&(tab==0||tab>=3))tab=1;
        key("我的角卡",0,20,74,()->jump(1));
        key("DM 與封鎖",76,20,85,()->jump(2));
        if(view.gm)key("主持",163,20,66,()->jump(0));
        key("關閉",231,20,55,this::close);
        if(tab==0)home();else if(tab==5)bestiary();else if(tab==2||tab==4)people();else actors();
    }
    public void render(DrawContext g,int mx,int my,float dt){
        if(!ready())return;
        int x=width/2-150,y=height/2-111;
        g.fill(x,y,x+300,y+222,0xff20232d);g.drawBorder(x,y,300,222,Desk.gold);
        g.fill(x+1,y+1,x+299,y+22,0xff57202b);
        String title=switch(tab){case 0->"城主手冊 · "+view.party.members().size()+" 名授權";case 1->"角色收藏 · 點名稱開卡";case 2->"我的 DM · "+(view.party.director().isEmpty()?"尚未授權":name(view.party.director()));case 3->"怪物清單";case 5->"怪物圖鑑";default->"邀請玩家";};
        g.drawTextWithShadow(textRenderer,textRenderer.trimToWidth(title,286),x+8,y+7,Desk.gold);
        int yy=y+187;
        for(var line:textRenderer.wrapLines(Text.literal(note),284)){
            if(yy>y+207)break;g.drawText(textRenderer,line,x+8,yy,Desk.sea,false);yy+=11;
        }
        super.render(g,mx,my,dt);
    }
}
