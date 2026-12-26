package star;

import java.util.*;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.text.Text;
import static star.Client.*;
import static star.Table.*;

/** Show either the current companion's controls or the spell needed to summon one. */
final class SummonScreen extends Screen {
    final Screen parent;
    final String id;
    int x,y,spell,form,level=-1;
    Intent seen;
    Actor ally;
    String hint="",detail="";
    SummonScreen(Screen parent,Actor a,int index){
        super(Text.literal("我的召喚物"));this.parent=parent;id=a.id;spell=index;
    }
    public boolean shouldPause(){return false;}
    public void renderBackground(DrawContext g,int mx,int my,float dt){}
    public void close(){mc().setScreen(view==null?null:parent);}
    void refresh(){clearChildren();init();}
    void button(String name,int dx,int dy,int w,boolean enabled,Runnable fn){
        var b=addDrawableChild(ButtonWidget.builder(Text.literal(textRenderer.trimToWidth(name,w-10)),v->{
            if(seen!=null&&seen.current(view))fn.run();
            else{tell("角色資料已更新，請重新確認");refresh();}
        }).dimensions(x+dx,y+dy,w,20).build());
        b.active=enabled;
        if(textRenderer.getWidth(name)>w-10)b.setTooltip(Tooltip.of(Text.literal(name)));
    }
    void submit(String op,String target){
        send(G.toJson(new Cmd(op,view.rev,target,0,0,0,0,"","")));
        mc().setScreen(null);
    }
    public void tick(){
        if(view==null||!view.can(view.get(id))){mc().setScreen(null);return;}
        if(seen==null||!seen.current(view)||ally!=Summons.find(view.actors,view.me))refresh();
    }
    void create(Actor a){
        var editor=new ActionEditor(this,a,-1,3);
        editor.form.draft.kind=5;editor.form.draft.shape=5;editor.form.level(1);
        editor.form.text.put("名稱","召喚夥伴");editor.form.text.put("備註","[召喚]");
        mc().setScreen(editor);
    }
    protected void init(){
        x=width/2-139;y=height/2-96;
        if(view==null||!view.can(view.get(id)))return;
        Actor a=view.get(id);
        ally=Summons.find(view.actors,view.me);
        seen=new Intent(view,id,ally==null?List.of():List.of(ally.id));
        boolean active=ally!=null&&!ally.body.isEmpty();
        boolean playing=id.equals(view.playing.get(view.me));
        boolean free=!view.busy&&(!view.order.contains(id)?view.order.isEmpty():
            a.conscious()&&id.equals(view.turn));
        button("返回",0,162,68,true,this::close);
        if(active){
            hint=ally.title()+"   HP "+ally.hp+" / "+ally.max+"    AC "+ally.ac;
            boolean busy=view.busy||!view.can(ally);
            boolean fight=view.order.contains(ally.id);
            detail=fight?"退出先攻後才能收回。":"想換外形或重新施法，請先收回。";
            button("指揮夥伴",0,67,136,!busy,()->QuickActions.open(ally));
            button("移動",142,67,136,!busy&&(!fight||ally.id.equals(view.turn)),()->Trail.begin(ally));
            button("領夥伴卡",0,95,136,!busy,()->submit("cardPrint",ally.id));
            button("收回",142,95,136,!busy&&!fight,()->submit("recall",ally.id));
            return;
        }
        var options=new ArrayList<Integer>();
        for(int i=0;i<a.actions.size();i++)if(Summons.recognizes(a.actions.get(i)))options.add(i);
        if(!options.contains(spell)){
            spell=options.stream().filter(i->Casting.ready(a,a.actions.get(i))).findFirst().orElse(options.isEmpty()?-1:options.getFirst());
            level=-1;
        }
        if(spell>=0)button("新增法術",73,162,84,true,()->create(a));
        if(ally!=null)button("領夥伴卡",162,162,116,view.can(ally),()->submit("cardPrint",ally.id));
        if(spell<0){
            hint="還沒有召喚法術";detail="或在敘事法術的備註寫上 [召喚]。";
            button("建立召喚法術",0,72,278,true,()->create(a));
            return;
        }
        Action f=a.actions.get(spell);
        if(level<0||level<f.slot||f.slot==0||a.slots[level]==0)level=Casting.first(a,f);
        hint=!playing?"請先扮演這張角卡":f.unprepared()?"先到法術頁準備此法術":!Casting.ready(a,f)?"資源不足，戰鬥外可先長休":"先瞄準 12 格內的地面，再開此頁。";
        detail="範例 HP 8 · AC 12 · "+(form==3?"飛行":"步行")+" 30 呎，時限自行判定";
        button(f.name+(options.size()>1?"  ›":""),0,48,171,options.size()>1,()->{
            spell=options.get((options.indexOf(spell)+1)%options.size());level=-1;refresh();
        });
        button(level==0?"戲法":level+" 環 · 剩 "+a.slots[level]+" ›",176,48,102,level>0,()->{
            level=Casting.cycle(a,f,level,1);refresh();
        });
        for(int i=0;i<Summons.FORMS.length;i++){
            int n=i;button((form==i?"● ":"")+Summons.FORMS[i],i*70,76,68,true,()->{form=n;refresh();});
        }
        boolean possible=playing&&Casting.ready(a,f)&&!a.dead&&!a.has("昏迷")&&(free||!view.busy&&view.order.contains(id)&&a.conscious()&&f.cost==2)&&(!view.order.contains(id)||!a.spent(f.cost));
        if(!possible&&playing&&Casting.ready(a,f))hint=view.busy?"請先完成目前的裁定":"請確認角色可行動，且有本回合的動作。";
        button("召喚 "+Summons.FORMS[form]+(level>0?" · 使用 1 格 "+level+" 環位":""),0,132,278,possible,()->{
            send(G.toJson(new Cmd("companion",view.rev,id,form,0,spell,0,f.name,level==0?"":""+level)));
            mc().setScreen(null);
        });
    }
    void line(DrawContext g,String s,int dy,int color){g.drawTextWithShadow(textRenderer,textRenderer.trimToWidth(s,278),x,y+dy,color);}
    public void render(DrawContext g,int mx,int my,float dt){
        g.fill(x-10,y-8,x+288,y+193,0xf21a1921);
        g.fill(x-10,y-8,x+288,y+18,0xff642637);
        line(g,"我的召喚物",2,0xfff7dd9c);line(g,hint,28,0xfff7e4c4);
        boolean active=ally!=null&&!ally.body.isEmpty();
        line(g,detail,active?128:109,0xffcbd0dc);
        if(!active&&spell<0)line(g,"從下方按鈕開始，選好環級後儲存。",49,0xffdbdfe5);
        if(active)line(g,"手持夥伴卡，潛行＋右鍵可重新放置。",47,0xffdbdfe5);
        super.render(g,mx,my,dt);
    }
}
