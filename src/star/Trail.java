package star;
import java.util.*;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.render.*;
import net.minecraft.entity.Entity;
import net.minecraft.util.hit.*;
import static star.Client.*;
import static star.Table.*;
import static star.Adventure.*;

final class Trail {
    static Trail active;
    final String id,body;
    final boolean flying;
    final Deque<List<Spot>> turns=new ArrayDeque<>();
    List<Spot> fixed,path;
    Spot cachedGoal;
    int tested,reachable;
    String error="";
    static void begin(Actor a){
        if(!near.spots().containsKey(a.id)||a.body.isEmpty()){tell("怪物尚未召喚或距離太遠");return;}
        active=new Trail(a);aim=null;mc().setScreen(null);
    }
    Trail(Actor a){
        id=a.id;body=a.body;flying=a.fly>0&&(a.speed==0||Screen.hasShiftDown());
        fixed=path=List.of(near.spots().get(id));
    }
    boolean valid(){
        return same()&&mc().player!=null&&Summons.controls(view.get(id),view.me,view.gm)&&!view.busy&&view.can(view.get(id))&&body.equals(view.get(id).body)
            &&fixed.getFirst().equals(near.spots().get(id))&&(!view.order.contains(id)||view.turn.equals(id));
    }
    Entity entity(){
        for(var e:mc().world.getEntities())if(e.isAlive()&&body.equals(e.getUuidAsString()))return e;
        return null;
    }
    void update(boolean force){
        var player=mc().player;
        var hit=player.raycast(56,1f,false);
        if(hit.getType()!=HitResult.Type.BLOCK){cachedGoal=null;reachable=0;path=fixed;error="請對準地面";return;}
        var b=(BlockHitResult)hit;var cell=b.getBlockPos().offset(b.getSide());
        Spot goal=new Spot(fixed.getFirst().dim(),cell.getX(),cell.getY(),cell.getZ());
        if(!force&&cachedGoal!=null&&(player.age==tested||goal.equals(cachedGoal)&&player.age-tested<10))return;
        tested=player.age;cachedGoal=goal;reachable=0;path=fixed;error="";
        try{
            Actor a=view.get(id);
            Entity e=entity();
            check(e!=null&&player.squaredDistanceTo(e)<=64*64,"請靠近已載入的怪物");
            check(!flying||a.fly>0,"沒有飛行速度");
            var grid=new WalkGrid(e);
            for(int i=1;i<fixed.size();i++)check(grid.step(fixed.get(i-1),fixed.get(i),flying),"轉角受阻，請撤回");
            path=Route.plan(fixed,goal,grid,flying);
            Route.cost(path);
            reachable=view.order.contains(id)?Route.reachable(a,view.turn.equals(id),flying,path):path.size();
            if(reachable<path.size()){
                String shortcut=mc().options.sneakKey.getBoundKeyLocalizedText().getString()+"+"+aimKey.getBoundKeyLocalizedText().getString();
                error=reachable<=1?"無法移動或速度不足":shortcut+" 只走前 "+(reachable-1)+" 步";
            }
        }catch(IllegalArgumentException bad){error=bad.getMessage();}
    }
    void confirm(boolean submit){
        if(!valid()){active=null;return;}
        if(!submit&&mc().options.sneakKey.isPressed()){
            if(turns.isEmpty()){tell("沒有可撤回的轉角");return;}
            fixed=path=turns.pop();cachedGoal=null;return;
        }
        update(true);
        if(!error.isEmpty()){
            if(submit&&mc().options.sneakKey.isPressed()&&reachable>1&&reachable<path.size())
                path=List.copyOf(path.subList(0,reachable));
            else{tell(error);return;}
        }
        if(!submit){
            if(path.size()>fixed.size()){turns.push(fixed);fixed=path;cachedGoal=null;}
            return;
        }
        send(G.toJson(new Cmd("march",view.rev,id,0,0,0,flying?1:0,G.toJson(path),"")));active=null;
    }
    void draw(WorldRenderContext ctx){
        if(!valid())return;
        update(false);var eye=ctx.camera().getPos();var out=ctx.consumers().getBuffer(RenderLayer.getLines());
        for(int i=0;i<path.size();i++){
            Spot b=path.get(i);
            double x=b.x()-eye.x,y=b.y()-eye.y+.04,z=b.z()-eye.z;
            boolean ok=i<reachable,locked=i<fixed.size();
            WorldRenderer.drawBox(ctx.matrixStack(),out,x+.04,y,z+.04,x+.96,y+(i==path.size()-1?.45:.07),z+.96,
                !ok||locked?1f:.15f,ok?.89f:.22f,locked?.26f:.85f,1f);
        }
    }
    void hud(DrawContext g){
        if(!valid())return;
        int x=g.getScaledWindowWidth()/2;Actor a=view.get(id);
        double cost=path.size()>1?Route.cost(path):0;
        String total=(flying?"飛行 ":"步行 ")+Math.round(cost*5)+" 呎";
        if(reachable>1&&reachable<path.size()){
            cost=Route.cost(path.subList(0,reachable));
            total+=" · 可走 "+Math.round(cost*5)+" 呎";
        }
        String left=view.order.contains(id)?"  走完剩 "+Math.max(0,Math.round(5*(allowance(a,flying,false,false)-a.travel-cost)))+" 呎":"";
        String key=quickKey.getBoundKeyLocalizedText().getString();
        String undo=mc().options.sneakKey.getBoundKeyLocalizedText().getString()+"+"+key;
        String controls=key+" 加轉角   "+undo+" 撤回   "+aimKey.getBoundKeyLocalizedText().getString()+" 出發   "+open.getBoundKeyLocalizedText().getString()+" 取消";
        var font=mc().textRenderer;
        g.fill(x-150,5,x+150,52,0xdf201824);
        g.drawCenteredTextWithShadow(font,font.trimToWidth(a.title(),66)+" · "+total+left,x,10,Desk.sea);
        g.drawCenteredTextWithShadow(font,error.isEmpty()?"已鎖定 "+turns.size()+" 個轉角":error,x,24,error.isEmpty()?Desk.gold:Desk.rose);
        g.drawCenteredTextWithShadow(font,font.trimToWidth(controls,294),x,38,Desk.gold);
    }
}
