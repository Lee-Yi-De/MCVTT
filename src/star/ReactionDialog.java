package star;

import java.util.List;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;
import static star.Client.*;
import static star.Table.*;

/** Do not replace typing, inventory management or a save prompt. B can reopen. */
final class ReactionDialog extends Screen {
    static String shown="";
    final Opportunity.Notice request;
    final Intent intent;
    static Opportunity.Notice clock;
    static long received;
    static long seconds(){
        var n=view==null?null:view.notice;
        if(n==null)return 0;
        if(n!=clock){clock=n;received=System.nanoTime();}
        long ticks=Math.max(0,n.ticks()-(System.nanoTime()-received)/50000000L);
        return (ticks+19)/20;
    }
    int page;
    ReactionDialog(Opportunity.Notice n){
        super(Text.literal("借機攻擊"));request=n;
        intent=new Intent(view,n.responder(),List.of(n.mover()));

    }
    static boolean show(boolean force){
        var n=view==null?null:view.notice;
        seconds();
        if(n==null||n.responder().isEmpty()){shown="";return false;}
        String key=n.token()+n.responder();
        var screen=mc().currentScreen;
        if(!force&&shown.equals(key)||screen!=null&&!(screen instanceof QuickActions))return false;
        if(view.get(n.responder())==null||view.get(n.mover())==null||n.actions().isEmpty())return false;
        shown=key;mc().setScreen(new ReactionDialog(n));return true;
    }
    boolean current(){return view!=null&&view.notice!=null&&request.token().equals(view.notice.token())&&
        request.responder().equals(view.notice.responder())&&intent.current(view);}
    public void tick(){if(!current())close();}
    public boolean shouldPause(){return false;}
    public void renderBackground(DrawContext g,int mx,int my,float dt){}
    void key(String label,int x,int y,int width,Runnable callback){
        addDrawableChild(ButtonWidget.builder(Text.literal(textRenderer.trimToWidth(label,width-8)),b->{
            if(current())callback.run();else close();
        }).dimensions(this.width/2-130+x,height/2-86+y,width,18).build());
    }
    void more(int dx){page+=dx;clearChildren();init();}
    protected void init(){
        if(!current())return;
        Actor a=view.get(request.responder());
        var choices=request.actions();
        for(int row=0;row<4&&page*4+row<choices.size();row++){
            int i=choices.get(page*4+row);Action f=a.actions.get(i);
            key(f.name+"   "+(f.range*5)+" 呎   命中 "+sign(f.hit)+"   "+f.dice,9,52+row*20,242,()->
                mc().setScreen(new RollDialog(this,"opportunity",a.id,i,"借機攻擊 · "+f.name,"",
                    new Adventure.Cast(request.from(),List.of(request.mover()),"",""))));
        }
        if(page>0)key("‹",9,146,28,()->more(-1));
        key("略過這次反應",42,146,176,()->{
            send(G.toJson(new Cmd("passReaction",view.rev,a.id,0,0,0,0,"",request.token())));
            close();
        });
        if(page*4+4<choices.size())key("›",223,146,28,()->more(1));
    }
    public void render(DrawContext g,int mx,int my,float dt){
        if(!current())return;
        int x=width/2-130,y=height/2-86;
        g.fill(x,y,x+260,y+172,0xff20232d);g.fill(x,y,x+260,y+23,0xff57202b);
        g.drawBorder(x,y,260,172,Desk.gold);
        long left=seconds();
        g.drawCenteredTextWithShadow(textRenderer,"借機攻擊   ·   約 "+left+" 秒",width/2,y+7,Desk.gold);
        String title=view.get(request.responder()).title()+" → "+view.get(request.mover()).title();
        g.drawTextWithShadow(textRenderer,textRenderer.trimToWidth(title,240),x+10,y+28,Desk.ink);
        g.drawTextWithShadow(textRenderer,"對方即將離開觸及。選攻擊後可調整骰式。",x+10,y+40,Desk.sea);
        super.render(g,mx,my,dt);
    }
}
