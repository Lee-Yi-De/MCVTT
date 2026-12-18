package star;

import java.util.*;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;
import static star.Client.*;
import static star.Table.*;
import static star.Desk.*;

/** Separate input: typing a formula never submits or replaces a chat draft. */
final class FormulaScreen extends Screen {
    static final List<String> recent=new ArrayList<>();
    final Screen parent;
    final String chatDraft;
    final int priorScope;
    final List<Hit> hits=new ArrayList<>();
    TextFieldWidget box;
    int mx,my,cursor=-1;
    String scratch="",error="";
    Formula.Plan plan;
    FormulaScreen(Screen parent){
        super(Text.literal("公式擲骰"));
        this.parent=parent;priorScope=scope;
        chatDraft=parent instanceof ChatScreen?parent.children().stream()
            .filter(TextFieldWidget.class::isInstance).map(TextFieldWidget.class::cast)
            .map(TextFieldWidget::getText).findFirst().orElse(""):"";
    }
    static boolean sendRoll(String raw){
        if(view==null)return false;
        Formula.Plan p;
        try{p=Formula.parse(raw,false);}catch(IllegalArgumentException bad){tell(bad.getMessage());return false;}
        recent.remove(p.text());recent.addFirst(p.text());if(recent.size()>12)recent.removeLast();
        until=0;
        return ZoneChat.submit(new Cmd("roll",view.rev,"",0,0,0,0,p.text(),""+scope));
    }
    static String command(String line){
        String text=line.strip();
        for(String prefix:List.of("/r","/roll")){
            if(text.equalsIgnoreCase(prefix))return "";
            if(text.regionMatches(true,0,prefix+" ",0,prefix.length()+1))return text.substring(prefix.length()).strip();
        }
        return null;
    }
    void update(String raw){
        plan=null;error="";
        if(raw.isBlank())return;
        try{plan=Formula.parse(raw,false);}catch(IllegalArgumentException ex){error=ex.getMessage();}
    }
    protected void init(){
        String keep=box==null?"":box.getText();
        box=addDrawableChild(new TextFieldWidget(textRenderer,width/2-136,height/2-78,272,20,Text.literal("公式")));
        box.setMaxLength(Formula.MAX_LENGTH);
        box.setPlaceholder(Text.literal("例如 1d20 + 5 + 1d4 - 2"));
        box.setChangedListener(this::update);box.setText(keep);
        setInitialFocus(box);
    }
    public boolean shouldPause(){return false;}
    public void renderBackground(DrawContext g,int x,int y,float dt){}
    public void close(){scope=priorScope;back();}
    private void back(){
        if(view==null){mc().setScreen(null);return;}
        if(parent instanceof Desk d){d.tray.expanded=false;d.tray.hits.clear();}
        mc().setScreen(parent instanceof ChatScreen?new ChatScreen(chatDraft):parent);
    }
    void submit(){
        if(plan==null){if(error.isEmpty())error="請先輸入公式";return;}
        String f=plan.text();
        recent.remove(f);recent.addFirst(f);if(recent.size()>12)recent.removeLast();
        var confirm=new RollDialog(parent instanceof ChatScreen?new ChatScreen(chatDraft):parent,"roll","",0,"公式擲骰",f,null);
        scope=priorScope;mc().setScreen(confirm);
    }
    void recall(int step){
        if(recent.isEmpty())return;
        if(cursor<0)scratch=box.getText();
        cursor=Math.clamp(cursor+step,-1,recent.size()-1);
        box.setText(cursor<0?scratch:recent.get(cursor));
    }
    public boolean keyPressed(int key,int scan,int mods){
        switch(key){
            case 257,335 -> submit();
            case 265 -> recall(1);
            case 264 -> recall(-1);
            case 256 -> close();
            default -> {return super.keyPressed(key,scan,mods);}
        }
        return true;
    }
    public boolean mouseClicked(double x,double y,int button){
        if(button==0)for(var h:hits)if(h.at(x,y)){h.task().run();return true;}
        if(box.isMouseOver(x,y))return super.mouseClicked(x,y,button);
        return true;
    }
    void button(DrawContext g,String text,int x,int y,int w,int color,Runnable task){
        Hit hit=new Hit(x,y,w,17,task);hits.add(hit);
        boolean hover=hit.at(mx,my);
        g.fill(x,y,x+w,y+17,hover?0xff38586b:0xff20364a);
        g.drawCenteredTextWithShadow(textRenderer,text,x+w/2,y+5,color);
    }
    void advantage(String keep){
        String s=box.getText().strip();
        var match=java.util.regex.Pattern.compile("(?i)^(?:[12]?d20(?:k[hl]1?)?)(?= *[+*/-]|$)").matcher(s);
        if(match.find())box.setText("2d20"+keep+s.substring(match.end()));
        else box.setText("2d20"+keep+(s.isEmpty()||s.startsWith("-")||s.startsWith("+")?"":"+")+s);
    }
    void addDie(int sides){
        String s=box.getText().substring(0,box.getCursor()).stripTrailing();
        // A bare number can be a quantity. After a complete pool, append a new term.
        boolean plus=s.endsWith(")")||s.endsWith("）")||s.matches(".*[dDｄＤ] *[0-9０-９]+([kK][hHlL][0-9]*)?");
        box.write((plus?"+":"")+"d"+sides);
    }
    public void render(DrawContext g,int x,int y,float dt){
        mx=x;my=y;hits.clear();
        int l=width/2-136,t=height/2-108;
        g.fill(0,0,width,height,0x99040b15);
        g.fill(l-10,t,l+282,t+216,0xff0e1c2e);
        g.drawBorder(l-10,t,292,216,0xffb59353);
        g.drawTextWithShadow(textRenderer,"公式擲骰",l,t+11,gold);
        button(g,ZoneChat.audience(scope)+"  ›",l+169,t+6,103,sea,()->scope=(scope+1)%4);
        String info=plan!=null?"共 "+plan.count()+" 顆  ·  結果範圍 "+plan.root().min()+" ～ "+plan.root().max()
            :error.isEmpty()?"先乘除再加減，除法向下取整":error;
        g.drawTextWithShadow(textRenderer,textRenderer.trimToWidth(info,272),l,t+56,error.isEmpty()?muted:rose);
        for(int i=0;i<Die.SIDES.length;i++){
            int n=Die.SIDES[i];
            button(g,"d"+n,l+i*39,t+72,37,Die.color(n),()->addDie(n));
        }
        String[] ops={"+","-","*","/","(",")"};
        for(int i=0;i<ops.length;i++){
            String op=ops[i];button(g,op,l+32*i,t+93,30,ink,()->box.write(op));
        }
        button(g,"清空",l+192,t+93,80,rose,()->{box.setText("");cursor=-1;});
        button(g,"優勢  2d20kh1",l,t+114,134,sea,()->advantage("kh1"));
        button(g,"劣勢  2d20kl1",l+138,t+114,134,blue,()->advantage("kl1"));
        g.drawTextWithShadow(textRenderer,"最近使用  ·  ↑ ↓ 切換",l,t+140,muted);
        String prev=recent.isEmpty()?"尚無紀錄":recent.get(Math.max(0,cursor));
        button(g,textRenderer.trimToWidth(prev,186),l,t+154,192,recent.isEmpty()?muted:ink,()->{if(!recent.isEmpty())box.setText(prev);});
        button(g,"‹",l+196,t+154,36,ink,()->recall(1));
        button(g,"›",l+236,t+154,36,ink,()->recall(-1));
        button(g,"返回",l,t+186,76,muted,this::close);
        button(g,"擲骰  ·  Enter",l+80,t+186,192,plan==null?muted:gold,this::submit);
        super.render(g,x,y,dt);
    }
}
