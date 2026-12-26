package star;

import java.util.*;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.text.Text;
import static star.Client.*;
import static star.Table.*;

/** World shortcuts share the sheet's action pipeline and the server's turn checks. */
final class QuickActions extends Screen {
    final String id;
    int page;
    long stamp;
    Intent intent;
    boolean confirm,react;
    QuickActions(Actor a){super(Text.literal("隨身動作"));id=a.id;}
    static void open(Actor a){
        if(view==null){send("?");return;}
        Actor current=view.get(view.turn);
        if(a==null&&view.can(current)&&Summons.controls(current,view.me,view.gm))a=current;
        if(a==null)a=view.get(view.playing.get(view.me));
        if(a==null&&view.gm)a=view.get(selected);
        if(!view.can(a)){mc().setScreen(new StartScreen());tell("先開啟角卡，按「扮演角色」");return;}
        selected=a.id;mc().setScreen(new QuickActions(a));
    }
    static String pin(Actor a,int i){var f=a.actions.get(i);return a.id+"|"+f.name+"|"+CharBuilder.section(f);}
    static boolean favorite(Actor a,int i){return prefs.pins!=null&&prefs.pins.contains(pin(a,i));}
    void button(String label,String tip,int dx,int dy,int w,boolean enabled,Runnable action){
        var name=Text.literal(textRenderer.trimToWidth(label,w-10));
        var b=addDrawableChild(ButtonWidget.builder(name,k->{
            if(intent==null||!intent.current(view)){confirm=react=false;refresh();tell("角色或戰況已更新，請重新選擇");return;}
            stamp=view.rev;
            action.run();
        }).dimensions(width/2-138+dx,height/2-101+dy,w,19).build());
        b.active=enabled;b.setTooltip(Tooltip.of(Text.literal(tip)));
    }
    void command(String op){
        send(G.toJson(new Cmd(op,stamp,id,0,0,0,0,"","")));close();
    }
    void sheet(boolean edit,boolean hp){
        selected=id;
        Desk d=new Desk();mc().setScreen(d);d.go(9);
        d.sheet.forId=id;d.sheet.editing=edit;d.sheet.setupHP=hp;
    }
    static String blocked(Actor a){
        if(a.enrolled)return "";
        if(!a.conscious())return a.hp<=0?"需要 HP":"無法行動";
        if(!view.gm&&!Summons.owned(a,view.me)&&!a.id.equals(view.playing.get(view.me)))return "尚未扮演";
        if(!near.spots().containsKey(a.id)&&a.body.isEmpty()&&!view.playing.containsValue(a.id))
            return a.npc?"尚未召喚":"尚未扮演";
        return "";
    }
    static void rest(Screen parent,Actor a){
        if(view.busy||view.order.contains(a.id)||a.dead){tell("請先結束戰鬥、完成裁定或復活角色");return;}
        Intent seen=new Intent(view,a.id,List.of());
        mc().setScreen(new net.minecraft.client.gui.screen.ConfirmScreen(yes->{
            if(yes&&seen.current(view))send(G.toJson(new Cmd("rest",view.rev,a.id,0,0,0,0,"","")));
            else if(yes)tell("角色狀態已改變，請重新確認");
            mc().setScreen(view==null?null:parent);
        },Text.literal(a.title()+" 要長休嗎？"),
        Text.literal("回滿生命、法術位與有環法術次數。清除臨時生命、專注和所有狀態。召喚物需另行收回。"),
        Text.literal("確認長休"),Text.literal("取消")));
    }
    void refresh(){clearChildren();init();}
    public boolean shouldPause(){return false;}
    public void tick(){
        if(view==null||!view.can(view.get(id)))close();
        else if(stamp!=view.rev){
            if(intent!=null&&intent.current(view))stamp=view.rev;
            else {confirm=react=false;refresh();}
        }
    }
    protected void init(){
        if(view==null||!view.can(view.get(id)))return;
        stamp=view.rev;
        intent=new Intent(view,id,view.get(view.turn)==null?List.of():List.of(view.turn));
        Actor a=view.get(id);
        boolean turn=id.equals(view.turn),in=view.order.contains(id);
        boolean free=turn&&!view.busy&&a.conscious()&&!a.spent(0)&&!a.has("受束縛")&&(a.speed+a.fly+a.swim+a.climb)>0;
        Actor enemy=view.get(view.turn);
        if(in){
            button("疾走","使用動作，這回合各種速度的移動額度加倍。",0,49,65,free,()->command("dash"));
            button("閃避","使用動作，到下回合前使來襲攻擊有劣勢，敏捷豁免有優勢。",69,49,65,free,()->command("dodge"));
            boolean ready=!view.prompts&&in&&!turn&&enemy!=null&&enemy.team!=a.team&&enemy.conscious()&&!enemy.disengaged&&
                a.conscious()&&!a.has("失明")&&!a.reaction&&!view.busy&&view.target(id,enemy.id);
            if(!ready)react=false;
            if(turn)button("撤離","消耗動作，本回合不受借機攻擊。",138,49,65,free,()->command("disengage"));
            else if(view.prompts)button("自動提示","有借機攻擊機會時會彈出選擇。",138,49,65,false,()->{});
            else button(react?"返回動作":"借機攻擊","敵人主動離開觸及前，先請對方停步。選擇觸及範圍內的近戰攻擊，消耗反應。",138,49,65,ready,()->{react=!react;page=0;refresh();});
            button(confirm?"確認結束":"結束回合","再按一次確認交棒。",207,49,69,turn&&!view.busy,()->{if(confirm)command("next");else{confirm=true;refresh();}});
        }else{
            react=false;
            button("技能檢定","開啟角卡總覽，點選技能擲骰。",0,49,65,true,()->sheet(false,false));
            button("公式擲骰","手動輸入骰式與加減值。",69,49,65,true,()->mc().setScreen(new FormulaScreen(this)));
            button("編輯角卡","直接在角卡上修改數值。",138,49,65,true,()->sheet(true,false));
            button("長休","戰鬥外回滿生命與法術位，清除狀態。",207,49,69,!view.busy&&!a.dead&&(!a.npc||view.gm),()->rest(this,a));
        }
        var list=new ArrayList<Integer>();
        for(boolean star:List.of(true,false))for(int i=0;i<a.actions.size();i++)if(favorite(a,i)==star&&(!react||melee(a.actions.get(i))))list.add(i);
        int pages=Math.max(1,(list.size()+7)/8);
        page=Math.min(page,pages-1);
        for(int j=0;j<8&&page*8+j<list.size();j++){
            int i=list.get(page*8+j);Action f=a.actions.get(i);
            var origin=near.spots().get(id);
            var dest=near.spots().get(view.turn);
            if(react){
                boolean reaches=origin!=null&&dest!=null&&origin.distance(dest)<=f.range;
                button(f.name+" · "+(reaches?f.dice:"距離不足"),"借機攻擊 "+enemy.title()+" · 觸及 "+(5*f.range)+" 呎",
                    j%2*140,80+j/2*22,136,reaches&&f.left!=0&&!f.unprepared(),
                    ()->mc().setScreen(new RollDialog(this,"opportunity",id,i,"借機攻擊 · "+f.name,"",new Adventure.Cast(dest,List.of(enemy.id),"",""))));
                continue;
            }
            boolean usable=!view.busy&&(!in||a.conscious()&&(turn||f.cost==2)&&!a.spent(f.cost))&&!f.unprepared()&&Casting.ready(a,f);
            button((favorite(a,i)?"★ ":"")+f.label(),f.name+" · "+COSTS[f.cost]+" · "+(Summons.recognizes(f)?"召喚夥伴":f.kind==5?"敘事":f.dice+f.rider())+"\n"+f.note,
                (j%2)*140,80+j/2*22,136,usable,()->CharacterSheet.useAction(a,i));
        }
        button("‹","上一頁",0,177,26,page>0,()->{page--;confirm=false;refresh();});
        button("角卡 "+(page+1)+"/"+pages,"打開完整角色卡。星號收藏會排在前面。",29,177,82,true,()->{
            selected=id;Desk d=new Desk();mc().setScreen(d);d.go(9);
        });
        button("›","下一頁",114,177,26,page+1<pages,()->{page++;confirm=false;refresh();});
        if(!in&&view.order.isEmpty()){
            String block=blocked(a);
            if(!a.enrolled&&!a.npc&&a.max==0)
                button("設定生命","輸入 HP 上限，按 Enter 會一併填滿目前 HP。",145,177,76,true,()->sheet(false,true));
            else button(!block.isEmpty()?block:a.enrolled?"取消登記":"骰先攻",block.isEmpty()?"登記後由 DM 開始先攻。":"先扮演有 HP 的角色或召喚怪物。",145,177,76,!view.busy&&block.isEmpty(),()->{
                if(a.enrolled)command("enroll");
                else mc().setScreen(new RollDialog(null,"enroll",id,0,a.title()+" · 先攻","1d20"+sign(a.mod[1]),null));
            });
        }else button("先攻順序","查看先攻、主持工具與其他角色。",145,177,76,true,()->{Desk d=new Desk();d.battleOnly=true;d.home=this;mc().setScreen(d);d.go(0);});
        if(Summons.controls(a,view.me,view.gm))button("移動","自動繞路 · 潛行＋B 撤回轉角 · 行進中用手冊點怪物停步"+(a.fly>0?"\n按住 Shift 點移動可飛行":""),225,177,51,!view.busy&&(!in||turn),()->Trail.begin(a));
        else if(!a.npc&&a.owner.equals(view.me))button("召喚物","召喚、領卡、指揮與收回自己的夥伴。",225,177,51,true,()->mc().setScreen(new SummonScreen(this,a,-1)));
        else button("返回","回到世界",225,177,51,true,this::close);
    }
    void line(DrawContext g,String msg,int y,int color){
        g.drawTextWithShadow(textRenderer,textRenderer.trimToWidth(msg,272),width/2-136,height/2-101+y,color);
    }
    public void render(DrawContext g,int mx,int my,float dt){
        Actor a=view==null?null:view.get(id);if(a==null)return;
        int x=width/2-145,y=height/2-106;
        g.fill(x,y,x+290,y+211,0xffb59c72);g.fill(x+1,y+1,x+289,y+210,0xff20232d);
        g.fill(x+2,y+2,x+288,y+23,0xff55202a);
        String turn=!view.order.contains(id)?"自由活動":view.turn.equals(id)?"你的回合":"等待回合";
        line(g,turn+"   "+a.title()+"   HP "+a.hp+"/"+a.max+"    AC "+a.ac,3,Desk.gold);
        String motion=id.equals(near.actor())?near.movement()+" "+near.left()+" 呎":"步速 "+a.speed*5+" 呎";
        line(g,motion+"   "+(a.dashing?"疾走  ":"")+(a.dodging?"閃避  ":"")+(a.disengaged?"撤離  ":"")+a.statusText(),21,Desk.sea);
        if(!react)line(g,view.busy?"等待豁免或 DM 裁定":!view.order.contains(id)?!a.npc&&a.max==0&&view.order.isEmpty()?"先設定生命，即可登記先攻":"★ 角卡收藏優先顯示":"動作"+(a.used>0?"已用":"可用")+"    附贈"+(a.bonus?"已用":"可用")+"    反應"+(a.reaction?"已用":"可用"),35,Desk.ink);
        if(react)line(g,"對 "+view.get(view.turn).title()+" · 請在離開觸及前擲骰",35,Desk.ink);
        if(react&&a.actions.stream().noneMatch(Table::melee))line(g,"需要可用的單體近戰攻擊",108,Desk.gold);
        else if(!react&&a.actions.isEmpty())line(g,"打開角卡，用 ＋ 新增物品、法術或特性。",108,Desk.gold);
        super.render(g,mx,my,dt);
    }
    public void renderBackground(DrawContext g,int x,int y,float dt){}
}
