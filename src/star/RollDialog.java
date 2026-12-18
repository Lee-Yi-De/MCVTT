package star;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.gui.widget.*;
import net.minecraft.text.Text;
import java.util.*;
import static star.Client.*;
import static star.Table.*;
import static star.Adventure.*;

/** A choice belongs to a single throw. The server derives the base roll from the sheet. */
final class RollDialog extends Screen {
    final Screen parent;
    final String op,actor,label,formula;
    final long rev;final Intent intent;
    final int index;
    final Cast area;
    final Action action;
    final String chat;
    int level,visibility;String groupIds,options;
    String error="";
    TextFieldWidget bonus,damage;
    RollDialog(Screen p,String op,String id,int index,String label,String formula,Cast cast){
        super(Text.literal(label));parent=p;this.op=op;actor=id;this.index=index;this.label=label;this.formula=formula;area=cast;
        rev=view.rev;
        intent=cast!=null||Set.of("check","death","enroll","joinCombat").contains(op)?
            new Intent(view,actor,cast==null?List.of():cast.ids()):null;
        visibility=scope;action=cast==null?null:view.get(actor).actions.get(index);
        if(action!=null)level=Casting.first(view.get(actor),action);
        chat=p instanceof ChatScreen?p.children().stream().filter(TextFieldWidget.class::isInstance).map(TextFieldWidget.class::cast).map(TextFieldWidget::getText).findFirst().orElse(""):"";
    }
    static void ask(Desk d,String op,int k){
        Actor a=d.a;if(a==null)return;
        String name=op.equals("death")?"死亡豁免":(op.equals("enroll")||op.equals("joinCombat"))?"先攻":k<18?SK[k]:AB[k%6]+(k<24?"豁免":"檢定");
        int mod=op.equals("death")?0:(op.equals("enroll")||op.equals("joinCombat"))?a.mod[1]:k<18?a.skills[k]:k<24?a.saves[k%6]:a.mod[k%6];
        mc().setScreen(new RollDialog(d,op,a.id,k,a.title()+" · "+name,"1d20"+sign(mod),null));
    }
    static void cast(String actor,int i,Spot c,List<String> ids){
        Action f=view.get(actor).actions.get(i);
        mc().setScreen(new RollDialog(null,"castLive",actor,i,f.name,"",new Cast(c,List.copyOf(ids),"","")));
    }
    void button(String s,int x,int y,int w,Runnable click){
        addDrawableChild(ButtonWidget.builder(Text.literal(s),b->click.run()).dimensions(x,y,w,19).build());
    }
    TextFieldWidget input(int x,int y,String prev){
        var b=addDrawableChild(new TextFieldWidget(textRenderer,x,y,160,16,Text.literal("額外骰式")));
        b.setPlaceholder(Text.literal("例如 1d4-2 或 +3"));b.setMaxLength(48);b.setText(prev);return b;
    }
    boolean attack(){return action!=null&&action.kind==0;}
    boolean free(){return op.equals("roll");}
    protected void init(){
        int x=width/2-144,y=height/2-99;
        if(action==null||attack())bonus=input(x+113,y+65,bonus==null?"":bonus.getText());
        if(action!=null&&action.kind!=5)damage=input(x+113,y+88,damage==null?"":damage.getText());
        if(action!=null&&action.slot>0)button("切換環位",x+184,y+108,89,()->{
            Actor a=view.get(actor);if(a==null)return;
            for(int n=1;n<=9;n++){int j=(level+n-1)%9+1;if(j>=action.slot&&a.slots[j]>0){level=j;return;}}
        });
        if(op.equals("check")||free())button("擲骰對象 ›",x+184,y+108,89,()->visibility=(visibility+1)%4);
        if(action==null||attack()){
            button("優勢",x+13,y+134,84,()->submit(1));button("普通",x+101,y+134,84,()->submit(0));button("劣勢",x+189,y+134,84,()->submit(-1));
        }else button(action.kind==5?"確認使用":"擲骰並結算",x+13,y+134,260,()->submit(0));
        button("取消",x+13,y+158,66,this::close);
        if(area!=null&&action.shape!=5&&!op.equals("opportunity"))button("重新瞄準",x+84,y+158,86,()->{
            if(intent.current(view)){aim=new Aim(view.get(actor),index,0,level);mc().setScreen(null);}else close();
        });
        if(bonus!=null)setInitialFocus(bonus);else if(damage!=null)setInitialFocus(damage);
    }
    static String extra(TextFieldWidget field){
        String s=field==null?"":field.getText().strip();
        if(!s.isEmpty())Formula.parse(s,false);return s;
    }
    void submit(int mode){
        if(view==null){close();return;}
        try{
            String add=extra(bonus),dmg=extra(damage);
            check(free()||(intent==null?rev==view.rev:intent.current(view)),"狀態已變更，請重新選擇");
            String text=add,arg=op.equals("check")||free()?""+visibility:"";
            if(op.equals("throw")&&ZoneChat.active()){
                check(ZoneChat.inside(),"已離區，未投擲。請重新選台");
                arg=(ZoneChat.ooc?"o":"r")+ZoneChat.selectedZone;
            }
            if(free()){
                text=Adventure.free(formula,mode,add);
                mode=0;
            }else if(op.equals("group")){
                text=groupIds;arg=options+"|"+add;
            }else if(area!=null){
                text=G.toJson(new Cast(area.center(),area.ids(),add,dmg));arg=level==0?"":""+level;
            }
            if(op.equals("opportunity")&&view.notice!=null)arg=view.notice.token();
            if(!ZoneChat.submit(new Cmd(op,view.rev,actor,0,0,index,mode,text,arg))){error="已離區，未擲骰。請取消並重新選台";return;}
            close();
        }catch(Exception e){error=e instanceof IllegalArgumentException?e.getMessage():"請檢查骰式";}
    }
    public void close(){mc().setScreen(view==null?null:parent instanceof ChatScreen?new ChatScreen(chat):parent);}
    public boolean shouldPause(){return false;}
    public void tick(){
        if(parent instanceof ReactionDialog box&&!box.current()){mc().setScreen(null);tell("借機攻擊等候已結束");}
    }
    public boolean keyPressed(int k,int scan,int flags){if(k==257||k==335){submit(0);return true;}return super.keyPressed(k,scan,flags);}
    public void renderBackground(DrawContext g,int x,int y,float dt){}
    public void render(DrawContext g,int mx,int my,float dt){
        if(view==null)return;
        int x=width/2-144,y=height/2-99;
        g.fill(0,0,width,height,0x990a0910);g.fill(x,y,x+288,y+197,0xff24232a);g.fill(x,y,x+288,y+25,0xff641a2b);g.drawBorder(x,y,288,197,0xffb39b67);
        String heading=parent instanceof ReactionDialog?"約 "+ReactionDialog.seconds()+" 秒 · "+label:label;
        g.drawCenteredTextWithShadow(textRenderer,textRenderer.trimToWidth(heading,266),width/2,y+9,Desk.gold);
        String desc=action==null?formula:KINDS[action.kind]+"   "+(attack()?"1d20"+sign(action.hit)+"   ":"")+(action.kind==5?action.note:Casting.dice(action,level));
        g.drawTextWithShadow(textRenderer,textRenderer.trimToWidth(desc,266),x+14,y+33,Desk.ink);
        String target=area==null?"額外加值只套用這一次":area.ids().size()+" 名"+action.rider()+" · "+String.join("、",area.ids().stream().map(view::get).filter(Objects::nonNull).map(Actor::title).toList());
        g.drawTextWithShadow(textRenderer,textRenderer.trimToWidth(target,266),x+14,y+49,Desk.sea);
        if(bonus!=null)g.drawTextWithShadow(textRenderer,attack()?"命中加值":"額外加值",x+14,y+69,Desk.ink);
        if(damage!=null)g.drawTextWithShadow(textRenderer,action.kind==3?"額外治療":"額外傷害",x+14,y+92,Desk.ink);
        g.drawTextWithShadow(textRenderer,op.equals("check")||free()?ZoneChat.audience(visibility):op.equals("throw")?ZoneChat.audience(0):op.equals("group")&&options.endsWith(" 1")?"僅 DM":"公開"+(level>0?" · "+level+" 環":""),x+14,y+113,Desk.gold);
        if(!error.isEmpty())g.drawTextWithShadow(textRenderer,textRenderer.trimToWidth(error,265),x+14,y+182,Desk.rose);
        super.render(g,mx,my,dt);
    }
}
