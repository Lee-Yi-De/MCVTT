package star;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Objects;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.text.Text;
import static star.Client.*;
import static star.Profession.*;
import static star.Table.*;

/** A local draft until Apply. The server independently derives every slot. */
final class ProfessionScreen extends Screen {
    private final Screen parent;
    private final Actor original;
    private final ArrayList<Career> entries=new ArrayList<>();
    private boolean modern=true,automatic,confirm;
    private int freeLevel,x,y,w,h,page,selected;
    private String error="";
    private enum Page {EDIT,JOBS,LEVELS}
    private Page mode=Page.EDIT;

    ProfessionScreen(Screen parent,Actor actor){
        super(Text.literal("職業與等級"));
        this.parent=parent;original=actor;freeLevel=actor.level;
        if(!actor.profession.isEmpty()){
            Plan p=decode(actor.profession);
            modern=p.modern();automatic=p.automatic();entries.addAll(p.classes());
        }
    }
    @Override public boolean shouldPause(){return false;}
    @Override public void renderBackground(DrawContext g,int mx,int my,float dt){}
    @Override public void close(){
        if(mode!=Page.EDIT)show(Page.EDIT);
        else mc().setScreen(parent);
    }
    private void show(Page next){
        mode=next;error="";confirm=false;
        setFocused(null);clearChildren();init();
    }
    private int total(){return entries.isEmpty()?freeLevel:entries.stream().mapToInt(Career::level).sum();}
    private boolean supported(){return !entries.isEmpty()&&entries.stream().noneMatch(c->c.job().rate==Rate.MANUAL);}
    private int level(int i){return entries.isEmpty()?freeLevel:i<entries.size()?entries.get(i).level():0;}
    private int minimum(int i){return entries.isEmpty()?0:entries.get(i).job().minimum();}
    private int limit(int i){return 20-total()+level(i);}
    private void setLevel(int i,int value){
        if(entries.isEmpty())freeLevel=value;
        else entries.set(i,new Career(entries.get(i).job(),value));
        show(Page.EDIT);
    }
    private void pick(Page next,int i){selected=i;show(next);}
    private boolean available(Job job){
        if(limit(selected)<job.minimum())return false;
        for(int i=0;i<entries.size();i++)
            if(i!=selected&&entries.get(i).job().base()==job.base())return false;
        return true;
    }
    private void choose(Job job){
        boolean first=entries.isEmpty();
        Career c=new Career(job,Math.max(job.minimum(),level(selected)));
        if(selected==entries.size())entries.add(c);else entries.set(selected,c);
        // A legacy card only changes after explicit review. Default a newly
        // chosen normal caster to automatic, preserving manual-only choices.
        if(first)automatic=job.rate!=Rate.NONE||Arrays.stream(original.cap).allMatch(v->v==0);
        automatic&=supported();
        page=selected/3;show(Page.EDIT);
    }
    private void remove(int i){
        freeLevel=total();entries.remove(i);
        if(entries.isEmpty())automatic=false;
        page=Math.min(page,Math.max(0,entries.size()-1)/3);show(Page.EDIT);
    }
    private Plan plan(){return new Plan(modern,automatic,entries);}
    private int[] preview(){return automatic?plan().capacity():original.cap;}
    private boolean overwrite(){
        return automatic&&!original.profession.startsWith("A")&&Arrays.stream(original.cap).anyMatch(v->v!=0)
            &&!Arrays.equals(preview(),original.cap);
    }
    private void save(){
        try{
            Actor current=view==null?null:view.get(original.id);
            check(current!=null&&view.can(current),"沒有這名角色的編輯權限");
            check(view.gm||!view.requireApproval&&!view.order.contains(current.id),"先攻或審核期間請由 DM 修改");
            check(Objects.equals(current.profession,original.profession)&&current.level==original.level
                &&Arrays.equals(current.cap,original.cap)&&Arrays.equals(current.slots,original.slots),"資料已變更，請回角卡重新開啟");
            if(!confirm&&overwrite()){
                confirm=true;setFocused(null);clearChildren();init();return;
            }
            String data=entries.isEmpty()?"none:"+freeLevel:plan().encode();
            ZoneChat.submit(new Cmd("inline",view.rev,current.id,0,0,0,0,data,"profession"));
            mc().setScreen(parent);
        }catch(IllegalArgumentException e){error=e.getMessage();}
    }
    private final class Choice extends ButtonWidget {
        final boolean strong;
        Choice(String label,int dx,int dy,int width,boolean strong,Runnable action){
            super(ProfessionScreen.this.x+dx,ProfessionScreen.this.y+dy,width,19,Text.literal(label),b->action.run(),DEFAULT_NARRATION_SUPPLIER);
            this.strong=strong;
            addDrawableChild(this);
        }
        Choice tip(String value){setTooltip(Tooltip.of(Text.literal(value)));return this;}
        @Override protected void renderWidget(DrawContext g,int mx,int my,float dt){
            boolean hot=active&&(isHovered()||isFocused());
            int l=getX(),t=getY(),wide=getWidth();
            int bg=strong&&active?(hot?0xfff3d69f:0xffdeb977):hot?0xff55404b:0xff302f39;
            int ink=!active?0xff918b94:strong?0xff302024:0xfff3e6d9;
            g.fill(l,t,l+wide,t+19,bg);
            g.drawBorder(l,t,wide,19,hot?0xffffdf9e:strong&&active?0xfff1cb85:0xff554d50);
            String label=textRenderer.trimToWidth(getMessage().getString(),wide-4);
            g.drawText(textRenderer,label,l+(wide-textRenderer.getWidth(label))/2,t+5,ink,false);
        }
    }
    @Override protected void init(){
        w=Math.min(width-16,388);h=Math.min(height-12,244);x=(width-w)/2;y=(height-h)/2;
        if(mode!=Page.EDIT){
            if(mode==Page.JOBS){
                int i=0,col=(w-17)/2;
                for(Job j:Job.values()){
                    boolean chosen=selected<entries.size()&&entries.get(selected).job()==j;
                    String tip=switch(j.rate){
                        case FULL->"完整施法進度";
                        case HALF->"半施法進度，dnd5e 從 2 級開始，dnd2024 從 1 級開始";
                        case THIRD->"選擇此子職會佔用本職，至少 3 級";
                        case NONE->"不增加法術位";
                        case ARTIFICER->"1 級開始，兼職時折半進位";
                        case MANUAL->"需手動設定環位，魔契位不獨立計算";
                    };
                    new Choice(j.label,7+i%2*(col+3),29+i/2*21,col,chosen,()->choose(j))
                        .tip(available(j)?tip:"同一職業只能選一次，並須有足夠等級").active=available(j);
                    i++;
                }
            }else{
                int col=(w-12)/5;
                for(int i=1;i<=20;i++){
                    int n=i;
                    new Choice(""+i,7+(i-1)%5*col,55+(i-1)/5*26,col-3,i==level(selected),()->setLevel(selected,n))
                        .active=i>=minimum(selected)&&i<=limit(selected);
                }
                if(entries.isEmpty())new Choice("設為 0 級",7,166,92,false,()->setLevel(0,0));
            }
            new Choice("‹ 返回",7,h-25,72,false,this::close);
            return;
        }
        int count=Math.max(1,entries.size());
        for(int k=page*3;k<Math.min(count,page*3+3);k++){
            int i=k,top=29+22*(k%3),lv=level(i);
            String job=entries.isEmpty()?"選擇職業":entries.get(i).job().label;
            new Choice(job+" ›",7,top,w-169,entries.isEmpty(),()->pick(Page.JOBS,i)).tip("點選職業或改職");
            new Choice("−",w-159,top,23,false,()->setLevel(i,lv-1)).active=lv>minimum(i);
            new Choice(lv+" 級",w-133,top,50,false,()->pick(Page.LEVELS,i)).tip("直接選擇等級");
            new Choice("＋",w-80,top,23,false,()->setLevel(i,lv+1)).active=total()<20;
            if(!entries.isEmpty())new Choice("移除",w-54,top,47,false,()->remove(i)).tip("移除此職業。移除最後一個職業會保留總等級及法術位");
        }
        new Choice("＋ 兼職",7,95,80,false,()->pick(Page.JOBS,entries.size())).active=!entries.isEmpty()&&total()<20;
        if(entries.size()>3){
            new Choice("‹ 上頁",91,95,54,false,()->{page--;show(Page.EDIT);}).active=page>0;
            new Choice("下頁 ›",148,95,54,false,()->{page++;show(Page.EDIT);}).active=(page+1)*3<entries.size();
        }
        int last=(w-137)/2;
        new Choice("dnd5e",7,118,51,!modern,()->{modern=false;show(Page.EDIT);}).active=!entries.isEmpty();
        new Choice("dnd2024",61,118,62,modern,()->{modern=true;show(Page.EDIT);}).active=!entries.isEmpty();
        new Choice("自動法術位",128,118,last,automatic,()->{automatic=true;show(Page.EDIT);}).active=supported();
        new Choice("保留手填",131+last,118,last,!automatic,()->{automatic=false;show(Page.EDIT);}).active=!entries.isEmpty();
        new Choice("取消",7,h-25,72,false,this::close);
        new Choice(confirm?"確認改用自動":"套用",w-102,h-25,95,true,this::save);
    }
    private void line(DrawContext g,String value,int dx,int dy,int wide,int color){
        g.drawTextWithShadow(textRenderer,textRenderer.trimToWidth(value,wide),x+dx,y+dy,color);
    }
    @Override public void render(DrawContext g,int mx,int my,float dt){
        g.fill(0,0,width,height,0x80090b10);
        g.fill(x,y,x+w,y+h,0xff1f1f27);g.fill(x,y,x+w,y+24,0xff5c1d2c);
        g.drawBorder(x,y,w,h,0xffb89966);
        String title=switch(mode){
            case JOBS->!entries.isEmpty()&&selected==entries.size()?"選擇兼職":"選擇職業";
            case LEVELS->"選擇等級";
            default->"職業與等級";
        };
        line(g,title+"  ·  "+original.title(),9,8,w-120,Desk.ink);
        line(g,"總等級  "+total()+" / 20",w-100,8,95,Desk.gold);
        if(mode==Page.EDIT){
            if(entries.isEmpty()){
                line(g,"先選職業，或只點等級數字。",9,58,w-18,Desk.ink);
                line(g,"沒有指定職業時會保留目前法術位。",9,75,w-18,Desk.muted);
            }else if(entries.size()==1){
                line(g,"點等級數字可直接跳級，按 ＋ 升一級。",9,58,w-18,Desk.ink);
                line(g,"生命、技能、職業特性及新法術請另外填寫。",9,75,w-18,Desk.muted);
            }
            if(entries.size()<=3)line(g,total()==20?"調低一個職業的等級後可兼職。":"合計最多 20 級",94,100,w-100,Desk.muted);
            else line(g,(page+1)+" / "+((entries.size()+2)/3),w-58,100,54,Desk.muted);
            int[] cap=preview();
            line(g,"法術位  ·  套用後剩餘／上限",8,142,w-16,Desk.gold);
            int cell=(w-14)/9;
            for(int i=1;i<=9;i++){
                int left=remaining(original.cap[i],original.slots[i],cap[i]),l=x+7+(i-1)*cell;
                boolean change=cap[i]!=original.cap[i];
                g.fill(l,y+154,l+cell-1,y+180,change?0xff493942:0xff2f2b33);
                g.drawCenteredTextWithShadow(textRenderer,i+"環",l+cell/2,y+157,Desk.muted);
                String value=cap[i]==0?"—":left+"/"+cap[i];
                g.drawCenteredTextWithShadow(textRenderer,value,l+cell/2,y+169,change?Desk.gold:Desk.ink);
            }
            String hint=confirm?"將替換舊上限，請再次確認或選「保留手填」。":
                !entries.isEmpty()&&!supported()?"魔契師或自訂職業請在法術頁手填環位。":
                automatic?"自動調整上限，保留已用次數。":"保留目前法術位，升級時不自動增加。";
            line(g,error.isEmpty()?hint:error,8,186,w-16,error.isEmpty()&&!confirm?Desk.muted:Desk.rose);
        }else if(mode==Page.LEVELS){
            line(g,"這個職業可調至 "+limit(selected)+" 級。",8,34,w-16,Desk.ink);
        }else line(g,"奧法騎士、詭術師從 3 級起。",87,h-20,w-94,Desk.muted);
        super.render(g,mx,my,dt);
    }
}
