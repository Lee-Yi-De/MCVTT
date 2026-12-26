package star;

import java.util.*;
import java.util.function.IntConsumer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ConfirmScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.text.Text;
import static star.Client.*;
import static star.Table.*;

/** Character-sheet editor: separate fields, explicit choices and preserved drafts. */
final class ActionEditor extends Screen {
    final Screen parent;
    final String id,originalName,initial;
    final int index;
    final ActionForm form;
    final Map<String,TextFieldWidget> fields=new LinkedHashMap<>();
    int page,x,w;
    int levelX,levelY;
    ButtonWidget levelControl;
    Actor lastOwner;
    String error="";
    ActionEditor(Screen parent,Actor actor,int index,int section){
        super(Text.literal(index<0?"新增自訂項目":"編輯項目"));
        this.parent=parent;this.id=actor.id;this.index=index;
        originalName=index<0?"":actor.actions.get(index).name;
        Action source=index<0?new Action():actor.actions.get(index);
        if(index<0){source.name="";source.hit=0;source.dice="1d6";source.section=new String[]{"","gear","feature","spell"}[section];}
        form=new ActionForm(source);initial=form.snapshot();
    }
    public boolean shouldPause(){return false;}
    public void renderBackground(DrawContext g,int mx,int my,float dt){}
    ButtonWidget button(String label,int px,int py,int width,Runnable run){
        var b=addDrawableChild(ButtonWidget.builder(Text.literal(textRenderer.trimToWidth(label,width-10)),v->run.run()).dimensions(px,py,width,20).build());
        b.setTooltip(Tooltip.of(Text.literal(label)));
        return b;
    }
    void refresh(){setFocused(null);clearChildren();init();}
    void field(String name,String tip,int col,int row){
        int fw=(w-8)/2,px=x+col*(fw+8),py=65+row*39;
        var f=new TextFieldWidget(textRenderer,px,py,fw,18,Text.literal(name));
        f.setMaxLength(name.equals("備註")?240:128);f.setText(form.text.get(name));
        f.setChangedListener(v->{form.text.put(name,v);error="";});f.setTooltip(Tooltip.of(Text.literal(tip)));
        fields.put(name,f);addDrawableChild(f);
    }
    private Actor owner(){return view==null?null:view.get(id);}
    @Override public void tick(){
        if(levelControl==null)return;
        Actor current=owner();
        if(lastOwner==current)return;
        lastOwner=current;
        Text label=Text.literal(form.levelLabel(form.draft.slot,current)+"  ›");
        levelControl.setMessage(label);levelControl.setTooltip(Tooltip.of(label));
    }
    private void levelButton(int col,int row){
        int bw=(w-8)/2;
        levelX=x+col*(bw+8);levelY=64+row*39;
        lastOwner=owner();
        levelControl=button(form.levelLabel(form.draft.slot,lastOwner)+"  ›",levelX,levelY,bw,()->{
            String[] options=new String[10];
            Actor current=owner();
            for(int i=0;i<options.length;i++)options[i]=(form.draft.slot==i?"● ":"")+form.levelLabel(i,current);
            mc().setScreen(new Choices("法術環級",options,form::level));
        });
    }
    void choice(String label,String[] choices,int selected,int col,int row,IntConsumer select){
        int bw=(w-8)/2;
        button(label+"："+choices[selected],x+col*(bw+8),144+row*23,bw,()->mc().setScreen(new Choices(label,choices,select)));
    }
    protected void init(){
        w=Math.min(420,width-20);x=(width-w)/2;fields.clear();levelY=0;levelControl=null;
        String[] tabs={"基本資料","目標與判定","資源與效果"};
        for(int i=0;i<tabs.length;i++){int tab=i;button((page==i?"● ":"")+tabs[i],x+i*(w/3),26,w/3-2,()->{page=tab;refresh();});}
        Action a=form.draft;
        if(page==0){
            field("名稱","為物品、法術或能力命名（最多 32 字）",0,0);
            if(a.kind!=5)field("骰式","例如 2d6+3、1d8+1d4-2；實際擲骰前仍可追加加值",1,0);
            field("備註",form.spell()&&a.kind==5?"輸入敘事說明。若要召喚夥伴，加入 [召喚]。":"自訂敘述與需手動裁定的規則（最多 240 字）",0,1);
            if(form.spell()||a.slot>0)levelButton(1,1);
            choice("效果",KINDS,a.kind,0,0,v->a.kind=v);
            choice("消耗",COSTS,a.cost,1,0,v->a.cost=v);
            String[] keys={"gear","feature","spell"};int section=Arrays.asList(keys).indexOf(a.section);
            choice("分類",new String[]{"物品","特性","法術"},Math.max(0,section),0,1,v->a.section=keys[v]);
        }else if(page==1){
            field("射程／觸及（呎）","1 格 = 5 呎；近戰在此填觸及距離",0,0);
            field("範圍尺寸（呎）","圓形為半徑；錐形、直線為長度。單體／自身不使用此值",1,0);
            field("命中加值","攻擊骰的加值；不含在傷害骰式內",0,1);
            field("豁免 DC","使用豁免類效果時的難度",1,1);
            choice("形狀",SHAPES,a.shape,0,0,v->a.shape=v);
            choice("傷害類型",TYPES,a.type,1,0,v->a.type=v);
            choice("豁免屬性",AB,a.save,0,1,v->a.save=v);
            choice("攻擊方式",new String[]{"自動","近戰","遠程"},a.strike,1,1,v->a.strike=v);
        }else{
            levelButton(0,0);
            field("次數上限","不限次數時忽略；編輯既有項目不會補滿已消耗次數",1,0);
            fields.get("次數上限").setEditable(!form.unlimited);
            if(form.scaling()){
                field("每升一環增加","每升一環額外擲的骰子。只填 1d6 等單組骰式，留空時交給 DM 裁定",0,1);
                fields.get("每升一環增加").setPlaceholder(Text.literal("可留空，例如 1d6"));
            }
            if(form.supportsTrigger()&&a.trigger!=0)field("效果回合數","附加狀態的持續回合數（1～10）",1,1);
            int bw=(w-8)/2;
            button("次數："+(form.unlimited?"不限次數":"有限"),x,144,bw,()->{form.unlimited=!form.unlimited;refresh();});
            button("專注："+(a.focus?"需要":"不需要"),x+bw+8,144,bw,()->{a.focus=!a.focus;refresh();});
            if(form.supportsTrigger())choice("附加狀態",TRIGGERS,a.trigger,0,1,v->a.trigger=v);
        }
        button("取消",x,height-25,80,this::close);
        button("儲存項目",x+w-100,height-25,100,this::save);
    }
    void save(){
        try{
            Action result=form.build();
            Actor current=view==null?null:view.get(id);
            check(current!=null&&view.can(current),"角色不存在或目前沒有編輯權限；內容尚未送出");
            check(index<0||(index<current.actions.size()&&form.unchanged(current.actions.get(index))),"原項目已被修改或使用；請取消後重新開啟，避免覆蓋變更");
            boolean ask=!view.gm&&(view.requireApproval||view.order.contains(id));
            check(!ask||index<0,"戰鬥與審核模式由 DM 修改既有項目；目前內容尚未送出");
            ZoneChat.submit(new Cmd(ask?"requestAction":"custom",view.rev,id,0,0,index,0,G.toJson(result),originalName));
            if(parent instanceof Desk d&&form.spell()){
                d.sheet.ready=false;
                if(index<0)d.sheet.change(3);
            }
            mc().setScreen(parent);tell(ask?"已送交 DM 審核":"已送出項目");
        }catch(IllegalArgumentException e){
            error=e.getMessage();
            for(String key:form.text.keySet())if(error.startsWith(key+"：")){
                page=Set.of("名稱","骰式","備註").contains(key)?0:Set.of("射程／觸及（呎）","範圍尺寸（呎）","命中加值","豁免 DC").contains(key)?1:2;
                refresh();setFocused(fields.get(key));break;
            }
        }
    }
    public void close(){
        if(initial.equals(form.snapshot())){mc().setScreen(parent);return;}
        mc().setScreen(new ConfirmScreen(discard->mc().setScreen(discard?parent:this),Text.literal("放棄未儲存的修改？"),Text.literal("選擇取消即可繼續編輯，切換分頁不會丟失內容。")));
    }
    private void line(DrawContext g,String s,int px,int py,int width,int color){
        g.drawTextWithShadow(textRenderer,textRenderer.trimToWidth(s,width),px,py,color);
    }
    public void render(DrawContext g,int mx,int my,float dt){
        g.fill(0,0,width,height,0xf01b1d24);g.drawCenteredTextWithShadow(textRenderer,title,width/2,10,0xe8d6a0);
        Action a=form.draft;
        Actor current=levelY==0?null:owner();
        int bw=(w-8)/2,right=x+bw+8;
        for(var entry:fields.entrySet()){
            String label=entry.getKey();
            if(label.equals("骰式"))label=a.kind==3?"治療骰式":"傷害骰式";
            if(label.equals("備註")&&a.kind==5)label="敘事效果（DM 裁定）";
            line(g,label,entry.getValue().getX(),entry.getValue().getY()-11,bw,0xd8d5cc);
        }
        if(levelY!=0){
            line(g,"法術環級",levelX,levelY-11,bw,Desk.gold);
            line(g,form.costHint(current),x,129,w,Desk.sea);
        }
        if(page==0&&a.kind==5){
            line(g,"敘事效果不需骰式",right,57,bw,Desk.sea);
            if(form.spell())line(g,"召喚夥伴可寫 [召喚]",right,72,bw,Desk.gold);
        }
        if(page==2){
            if(!form.scaling())line(g,a.kind==5?"敘事升環由 DM 裁定":a.slot==9?"9 環已是最高環級":form.spell()?"戲法不能升環":"無環位消耗，不升環",x,107,bw,Desk.muted);
            if(!form.supportsTrigger())line(g,"此效果不附加狀態",right,107,bw,Desk.muted);
            else if(a.trigger==0)line(g,"選附加狀態後可填回合",right,107,bw,Desk.muted);
        }
        if(error.isEmpty()&&a.slot>0&&current!=null&&current.slots[Casting.first(current,a)]==0)
            line(g,"設定環位可按「職業 Lv」或編輯 → 法術 → 調環位",x,height-38,w,Desk.gold);
        if(!error.isEmpty())g.drawTextWithShadow(textRenderer,textRenderer.trimToWidth(error,w),x,height-38,0xff9999);
        super.render(g,mx,my,dt);
        if(!error.isEmpty()&&my>=height-40&&my<height-26)g.drawTooltip(textRenderer,Text.literal(error),mx,my);
    }
    final class Choices extends Screen {
        final String[] choices;final IntConsumer select;
        Choices(String label,String[] choices,IntConsumer select){super(Text.literal(label));this.choices=choices;this.select=select;}
        public boolean shouldPause(){return false;}
        public void renderBackground(DrawContext g,int mx,int my,float dt){}
        protected void init(){
            int bw=Math.min(180,(width-30)/2);
            for(int i=0;i<choices.length;i++){int value=i;
                addDrawableChild(ButtonWidget.builder(Text.literal(choices[i]),b->{select.accept(value);error="";mc().setScreen(ActionEditor.this);}).dimensions(width/2-bw-3+(i%2)*(bw+6),34+(i/2)*23,bw,20).build());
            }
            addDrawableChild(ButtonWidget.builder(Text.literal("返回"),b->close()).dimensions(width/2-40,height-25,80,20).build());
        }
        public void close(){mc().setScreen(ActionEditor.this);}
        public void render(DrawContext g,int mx,int my,float dt){
            g.fill(0,0,width,height,0xf01b1d24);
            g.drawCenteredTextWithShadow(textRenderer,title,width/2,12,0xe8d6a0);
            if(title.getString().equals("法術環級")){
                g.drawCenteredTextWithShadow(textRenderer,"數字為法術位剩餘／上限，沒有環位也能寫卡。",width/2,160,Desk.sea);
                g.drawCenteredTextWithShadow(textRenderer,"實際使用才會消耗 1 格同環或更高環位。",width/2,176,Desk.muted);
            }
            super.render(g,mx,my,dt);
        }
    }
}
