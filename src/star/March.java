package star;
import java.util.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.*;
import static star.Adventure.*;
import static star.Table.*;
import static star.Host.*;
import static star.Survival.*;

/** Validate the full path at submission and recheck each step in the live world. */
final class March {
    record Job(UUID player,String body,List<Spot> cells,boolean combat,boolean flying,double total){}
    private static final Map<String,Job> jobs=new HashMap<>();
    static void reset(){jobs.clear();}
    static boolean busy(String actor){return jobs.containsKey(actor);}
    static boolean conflicts(User u,Cmd cmd){return Route.conflicts(table,u,cmd,jobs.keySet());}
    static void start(ServerPlayerEntity p,Cmd cmd){
        var a=table.actors.get(cmd.actor());
        check(a!=null&&!busy(a.id)&&table.rev==cmd.rev(),"戰局已變更或怪物移動中");
        Entity e=body(p.getServer(),a);
        check(e!=null&&e.getWorld()==p.getWorld()&&p.squaredDistanceTo(e)<=64*64,"請移到召喚物附近");
        check(cmd.mode()==0||cmd.mode()==1,"移動方式錯誤");
        boolean flying=cmd.mode()==1;
        Spot[] raw=G.fromJson(cmd.text(),Spot[].class);
        check(raw!=null&&raw.length<=Route.MAX+1&&Arrays.stream(raw).allMatch(v->v!=null&&v.dim()!=null),"無效的路徑");
        var cells=new ArrayList<>(Arrays.asList(raw));
        Route.validate(table,Persona.user(p,online(p.getServer())),a,cells,spot(e),flying);
        var grid=new WalkGrid(e);
        for(int i=1;i<cells.size();i++)check(grid.step(cells.get(i-1),cells.get(i),flying),"第 "+i+" 格受阻或缺少地面，請重新規劃");
        jobs.put(a.id,new Job(p.getUuid(),a.body,cells,table.order.contains(a.id),flying,Route.cost(cells)));
        table.history.clear();table.fresh.clear();table.rev++;dirty=refresh=true;
    }
    static boolean cancel(ServerPlayerEntity p,Actor a){
        Job job=jobs.get(a.id);
        if(job==null||!job.player().equals(p.getUuid()))return false;
        jobs.remove(a.id);
        finish(p.getServer(),p,a,job,"手動停止");
        return true;
    }
    private static void finish(MinecraftServer s,ServerPlayerEntity p,Actor a,Job job,String why){
        var cells=job.cells();
        double walked=job.total()-(cells.size()>1?Route.cost(cells):0);
        table.issuing=job.player().toString();table.fresh.clear();
        table.info((a==null?"怪物":a.title())+(job.flying()?" 飛行":" 移動")+" "+Math.round(walked*5)+" 呎 · "+why);
        table.rev++;dirty=true;
        record(p);sync(s);table.fresh.clear();
    }
    static void tick(MinecraftServer s){
        if(jobs.isEmpty()||ticks%4!=0)return;
        for(var it=jobs.entrySet().iterator();it.hasNext();){
            var item=it.next();var a=table.actors.get(item.getKey());Job job=item.getValue();
            try(var fight=Fights.user(table,job.player().toString())){
            var p=s.getPlayerManager().getPlayer(job.player());
            Entity e=a==null?null:body(s,a);var path=job.cells();
            Spot from=path.getFirst(),to=path.get(1);double d=from.distance(to);
            String stop=null;
            if(p==null||!Summons.controls(a,p.getUuidAsString(),gm(p))||!table.party.controls(p.getUuidAsString(),a)||table.secret(a))stop="指揮權變更";
            else if(e==null||e.getWorld()!=p.getWorld()||!a.body.equals(job.body())||!spot(e).equals(from))stop="位置變更或區塊未載入";
            else if(job.combat()&&a.id.equals(table.current())&&!table.party.held()&&
                (Opportunity.waiting(table)||table.pending!=null&&table.pending.opportunity))continue;
            else if(Fights.elsewhere(table,a.id)||table.pending!=null||table.party.held()||table.order.contains(a.id)!=job.combat()||job.flying()&&a.fly<=0||
                job.combat()&&!canMove(a,a.id.equals(table.current()),d,allowance(a,job.flying(),false,false)))stop="戰況或速度變更";
            else if(!new WalkGrid(e).step(from,to,job.flying()))stop="前方受阻或地面消失";
            if(stop!=null){
                it.remove();finish(s,p,a,job,"中止 · "+stop);continue;
            }
            if(job.combat()&&Opportunity.step(table,a,from,to)){
                table.live.put(a.id,from);refresh=true;table.fresh.clear();continue;
            }
            Vec3d target=WalkGrid.center(to),delta=target.subtract(WalkGrid.center(from));
            float yaw=delta.x==0&&delta.z==0?e.getYaw():(float)Math.toDegrees(Math.atan2(-delta.x,delta.z));
            e.refreshPositionAndAngles(target.x,target.y,target.z,yaw,0);e.setHeadYaw(yaw);
            if(job.combat())a.travel+=d;
            path.removeFirst();dirty=true;if(job.combat())table.history.clear();
            if(path.size()==1){
                it.remove();finish(s,p,a,job,"完成");
            }
            }
        }
    }
}
