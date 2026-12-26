package star;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;
import static star.Client.*;
import static star.Table.*;

/** Modal opened only for a real outstanding save on this player's character. */
final class SaveDialog extends Screen {
    net.minecraft.client.gui.widget.TextFieldWidget extra;
    static String deferred="";
    final Screen parent;final SaveAsk request;int mode;boolean sent;
    SaveDialog(Screen parent,SaveAsk req){
        super(Text.literal("豁免檢定"));this.parent=parent;request=req;
    }
    static String key(SaveAsk q){return q.token()+q.target();}
    static void show(boolean forced){
        Screen current=mc().currentScreen;
        SaveAsk ask=view==null?null:view.ask;
        if(current instanceof SaveDialog box){
            if(ask==null||!ask.equals(box.request)){
                if(box.parent instanceof Desk d)d.updated(null,true);
                mc().setScreen(box.parent);
            }
            return;
        }
        if(ask==null){deferred="";return;}
        if(!forced&&deferred.equals(key(ask)))return;
        if(current!=null&&!(current instanceof Desk)&&!(current instanceof QuickActions))return;
        mc().setScreen(new SaveDialog(current,ask));
    }
    void button(String label,int x,int y,int w,Runnable action){
        addDrawableChild(ButtonWidget.builder(Text.literal(label),b->action.run()).dimensions(x,y,w,18).build());
    }
    protected void init(){
        int x=width/2-130,y=height/2-94;
        String draft=extra==null?"":extra.getText();
        extra=addDrawableChild(new net.minecraft.client.gui.widget.TextFieldWidget(textRenderer,x+12,y+81,236,17,Text.literal("額外骰式")));
        extra.setMaxLength(48);extra.setPlaceholder(Text.literal("本次額外加值，例如 1d4-2"));
        extra.setText(draft);
        for(int i=0;i<3;i++){
            int k=i==0?0:i==1?1:-1;
            button(new String[]{"普通","優勢","劣勢"}[i],x+12+80*i,y+106,76,()->mode=k);
        }
        button("稍後",x+12,y+133,66,this::close);
        button("擲 d20 豁免",x+82,y+133,166,()->{
            if(sent||view==null||!request.equals(view.ask))return;
            try{RollDialog.extra(extra);}catch(Exception bad){tell("請檢查額外骰式");return;}
            sent=true;send(G.toJson(new Cmd("saveAnswer",view.rev,request.target(),0,0,0,mode,extra.getText().strip(),request.token())));
        });
    }
    @Override public void close(){deferred=key(request);mc().setScreen(parent);tell("回到世界按 "+quickKey.getBoundKeyLocalizedText().getString()+" 可繼續豁免擲骰");}
    public boolean shouldPause(){return false;}
    public void renderBackground(DrawContext g,int x,int y,float tick){}
    public void render(DrawContext g,int mx,int my,float dt){
        if(view==null)return;
        int x=width/2-130,y=height/2-94;
        g.fill(0,0,width,height,0x99030b19);g.fill(x,y,x+260,y+180,0xff262329);g.fill(x+1,y+1,x+259,y+29,0xff641a2b);g.drawBorder(x,y,260,180,0xffceab66);
        g.drawCenteredTextWithShadow(textRenderer,(request.focusDamage()>0?"專注豁免   ·   ":"豁免檢定   ·   ")+AB[request.ability()]+"   DC "+request.dc(),width/2,y+14,Desk.gold);
        g.drawCenteredTextWithShadow(textRenderer,textRenderer.trimToWidth(request.name()+"  /  "+request.spell(),236),width/2,y+35,Desk.ink);
        int how=request.mode(mode);
        String status=(request.advantage()?"優勢 ":"")+(request.disadvantage()?"劣勢":"");
        if(!status.isBlank())g.drawCenteredTextWithShadow(textRenderer,"狀態 "+status,width/2,y+68,Desk.muted);
        String roll=how==0?"1d20":how>0?"2d20 取高":"2d20 取低";
        g.drawCenteredTextWithShadow(textRenderer,roll+"  "+sign(request.bonus())+(request.focusDamage()>0?"   承傷 "+request.focusDamage():request.restrained()?"   受束縛":""),width/2,y+56,Desk.sea);
        g.drawCenteredTextWithShadow(textRenderer,sent?"已送出，等待回應":"全桌尚有 "+view.waitingSaves+" 名角色待擲",width/2,y+160,Desk.muted);
        super.render(g,mx,my,dt);
    }
}
