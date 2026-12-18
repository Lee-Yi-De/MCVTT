package star;
import java.util.*;
import static star.Adventure.*;
import static star.Verify.*;

final class RouteTests {
    static final Spot O=new Spot("world",0,64,0);
    static Spot p(int x,int z){return O.offset(x,0,z);}
    static class Floor implements Route.Grid {
        Map<Spot,Integer> levels=new HashMap<>();
        Set<Spot> blocks=new HashSet<>();
        int calls;
        public boolean stand(Spot s){
            calls++;return levels.getOrDefault(p(s.x(),s.z()),64)==s.y();
        }
        public boolean sweep(Spot from,Spot to){
            for(int x=Math.min(from.x(),to.x());x<=Math.max(from.x(),to.x());x++)
                for(int z=Math.min(from.z(),to.z());z<=Math.max(from.z(),to.z());z++){
                    if(levels.getOrDefault(p(x,z),64)>Math.min(from.y(),to.y()))return false;
                    for(int y=Math.min(from.y(),to.y());y<=Math.max(from.y(),to.y())+1;y++)
                        if(blocks.contains(new Spot("world",x,y,z)))return false;
                }
            return true;
        }
    }
    static void run(){
        var start=List.of(O);var end=p(4,0);var grid=new Floor();
        var flat=Route.plan(start,end,grid,false);
        ok(flat.equals(Route.extend(start,end)),"straight path when clear");
        var actor=new Table.Actor();
        actor.speed=3;actor.fly=4;actor.travel=1;
        ok(Route.reachable(actor,true,false,flat)==3&&Route.reachable(actor,true,true,flat)==4,"reachable prefix uses remaining speed by mode");
        ok(Route.reachable(actor,false,false,flat)==1,"no shortcut outside turn");
        ok(Route.reachable(actor,true,false,List.of(O,p(1,1),p(2,2)))==2,"no free diagonal on partial move");
        actor.dashing=true;
        ok(Route.reachable(actor,true,false,flat)==flat.size(),"dash unlocks full route");
        actor.hp=0;
        ok(Route.reachable(actor,true,true,flat)==1,"unconscious cannot use partial flight");
        grid.blocks.add(p(2,0));
        var around=Route.plan(start,end,grid,false);
        ok(!around.contains(p(2,0))&&around.getLast().equals(end)&&Route.cost(around)>4,"wall detour");
        ok(around.equals(Route.plan(start,end,grid,false)),"stable detour on repeated preview");
        ok(!grid.step(p(1,0),p(2,1),false),"blocked diagonal corner");
        ok(!grid.step(p(1,0),p(2,1),true),"flight cannot clip corners");
        fails(()->Route.plan(start,end,grid,true),"flight path blocked");
        var corner=Route.plan(start,p(0,2),grid,false);
        var turns=Route.plan(corner,end,grid,false);
        ok(turns.subList(0,corner.size()).equals(corner)&&corner.size()==3,"fixed turn stays intact for undo");
        ok(Route.plan(corner,corner.getLast(),grid,false)==corner,"repeat waypoint does not add a step");
        grid.blocks.clear();grid.levels.put(p(1,0),65);
        var up=p(1,0).offset(0,1,0);
        ok(Route.plan(start,p(2,0),grid,false).equals(List.of(O,up,p(2,0))),"one-block ledge up and down");
        grid.blocks.add(O.offset(0,2,0));
        ok(!grid.step(O,up,false)&&!grid.step(up,O,false),"headroom checked on ascent and descent");
        grid.blocks.clear();grid.levels.put(p(1,0),-99);
        ok(!grid.step(O,p(1,0),false)&&!Route.plan(start,end,grid,false).contains(p(1,0)),"ground detours around void");
        fails(()->Route.plan(start,p(1,0),grid,false),"no unsupported destination");
        ok(Route.plan(start,end,grid,true).equals(flat),"flying crosses void");
        ok(grid.step(O,O.offset(0,1,0),true)&&!grid.step(O,O.offset(0,1,0),false),"vertical flight only");
        ok(!grid.step(O,p(2,0),true),"reject nonlocal step even in flight");
        fails(()->Route.plan(start,new Spot("nether",0,64,0),grid,false),"no cross-dimension search");
        grid.levels.clear();
        ok(Route.plan(start,p(48,0),grid,false).size()==49,"48 steps including final cell");
        fails(()->Route.plan(corner,p(48,2),grid,false),"waypoints share a single path limit");
        grid.blocks.add(end);grid.calls=0;
        fails(()->Route.plan(start,end,grid,false),"enclosed target fails safely");
        ok(grid.calls<=1+24*Route.LIMIT,"bounded search in open world");
        var random=new Random(120);
        int tested=0;
        for(int sample=0;sample<80;sample++){
            grid.blocks.clear();
            for(int x=1;x<6;x++)for(int z=-4;z<=4;z++)if(random.nextInt(3)==0)grid.blocks.add(p(x,z));
            var route=Route.plan(start,p(6,0),grid,false);
            if(!route.getFirst().equals(O)||!route.getLast().equals(p(6,0)))throw new AssertionError("bad endpoints");
            for(int i=1;i<route.size();i++){
                if(!grid.step(route.get(i-1),route.get(i),false))throw new AssertionError("invalid step");
                tested++;
            }
        }
        ok(tested>=480,"80 seeded maps, "+tested+" validated steps");
    }
}
