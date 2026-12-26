package star;
import java.util.*;
import static star.Adventure.*;
import static star.Table.*;

/** Grid centres, including the start. Segment expansion is bounded before allocation. */
final class Route {
    static final int MAX=48;
    static List<Spot> extend(List<Spot> path,Spot goal){
        Spot from=path.getLast();
        check(from.distance(goal)<=MAX,"落點過遠");
        int x=goal.x()-from.x(),y=goal.y()-from.y(),z=goal.z()-from.z();
        int n=Math.max(Math.abs(x),Math.max(Math.abs(y),Math.abs(z)));
        check(n+path.size()<=MAX+1,"單次最多 48 格");
        var out=new ArrayList<>(path);
        for(int i=1;i<=n;i++){
            double f=(double)i/n;
            out.add(from.offset((int)Math.round(x*f),(int)Math.round(y*f),(int)Math.round(z*f)));
        }
        return out;
    }
    // A client-side search. The server never searches on behalf of an untrusted client.
    static final int LIMIT=384;
    interface Grid {
        boolean stand(Spot pos);
        boolean sweep(Spot from,Spot to);
        default boolean step(Spot from,Spot to,boolean flying){
            double length=from.distance(to);
            if(length==0||length>Math.sqrt(3)+1e-8)return false;
            if(flying)return sweep(from,to);
            if(from.x()==to.x()&&from.z()==to.z()||!stand(to))return false;
            // Move horizontally at the higher of the two foot levels.
            if(from.y()==to.y())return sweep(from,to);
            if(from.y()<to.y()){
                Spot high=from.offset(0,1,0);
                return sweep(from,high)&&sweep(high,to);
            }
            Spot high=to.offset(0,1,0);
            return sweep(from,high)&&sweep(high,to);
        }
    }
    record Node(Spot at,Node parent,int depth,double spent,double rank,long seq){}
    static List<Spot> plan(List<Spot> fixed,Spot goal,Grid grid,boolean flying){
        Spot start=fixed.getLast();
        if(start.equals(goal))return fixed;
        var line=extend(fixed,goal);
        if(flying){
            for(int i=fixed.size();i<line.size();i++)
                check(grid.step(line.get(i-1),line.get(i),true),"飛行路線受阻，請加轉角");
            return line;
        }
        check(grid.stand(goal),"落點沒有完整地面");
        int left=MAX+1-fixed.size();
        var queue=new PriorityQueue<Node>(Comparator.comparingDouble(Node::rank).thenComparingLong(Node::seq));
        var best=new HashMap<Spot,Double>();
        long seq=0;
        queue.add(new Node(start,null,0,0,start.distance(goal),seq++));
        best.put(start,0d);
        int expanded=0;
        while(!queue.isEmpty()&&expanded<LIMIT){
            var n=queue.remove();
            if(n.spent()>best.get(n.at()))continue;
            if(n.at().equals(goal)){
                var result=new ArrayList<>(fixed);
                var suffix=new ArrayDeque<Spot>();
                for(Node p=n;p.parent()!=null;p=p.parent())suffix.addFirst(p.at());
                result.addAll(suffix);
                return result;
            }
            expanded++;
            int remain=left-n.depth()-1;
            if(remain<0)continue;
            for(int dx=-1;dx<=1;dx++)for(int dz=-1;dz<=1;dz++){
                if(dx==0&&dz==0)continue;
                for(int dy=-1;dy<=1;dy++){
                    var b=n.at().offset(dx,dy,dz);
                    if(Math.abs(b.x()-goal.x())>remain||Math.abs(b.z()-goal.z())>remain||Math.abs(b.y()-goal.y())>remain)continue;
                    double spent=n.spent()+n.at().distance(b);
                    if(spent>=best.getOrDefault(b,Double.POSITIVE_INFINITY)-1e-8||!grid.step(n.at(),b,false))continue;
                    best.put(b,spent);
                    queue.add(new Node(b,n,n.depth()+1,spent,spent+b.distance(goal),seq++));
                }
            }
        }
        throw new IllegalArgumentException("找不到路，請分段或換落點");
    }
    static boolean conflicts(Table t,User u,Cmd cmd,Set<String> moving){
        if(moving.isEmpty())return false;
        if(moving.contains(cmd.actor()))return true;
        return switch(cmd.op()){
            case "undo" -> true; // snapshots span all parties
            case "next" -> moving.contains(t.current());
            case "beginLive" -> t.actors.values().stream().anyMatch(a->a.enrolled&&moving.contains(a.id)&&t.party.controls(u.id(),a));
            case "castLive","opportunity" -> {
                Cast cast=G.fromJson(cmd.text(),Cast.class);
                // Independently verified against actual positions in Adventure.verify.
                yield cast!=null&&cast.ids()!=null&&cast.ids().stream().anyMatch(moving::contains);
            }
            default -> false;
        };
    }
    /** Number of cells in the affordable prefix, counting the origin. */
    static int reachable(Actor a,boolean turn,boolean flying,List<Spot> path){
        double limit=allowance(a,flying,false,false),spent=0;
        for(int i=1;i<path.size();i++){
            spent+=path.get(i-1).distance(path.get(i));
            if(!canMove(a,turn,spent,limit))return i;
        }
        return path.size();
    }
    static double cost(List<Spot> path){
        check(path!=null&&path.size()>1&&path.size()<=MAX+1,"請指定 1–48 格");
        double cost=0;
        for(int i=1;i<path.size();i++){
            double d=path.get(i-1).distance(path.get(i));
            check(d>0&&d<=Math.sqrt(3)+1e-8,"每次只能走相鄰一格");cost+=d;
        }
        return cost;
    }
    static void validate(Table t,User u,Actor a,List<Spot> path,Spot actual){
        validate(t,u,a,path,actual,false);
    }
    static void validate(Table t,User u,Actor a,List<Spot> path,Spot actual,boolean flying){
        check(Summons.controls(a,u.id(),u.gm())&&t.party.controls(u.id(),a)&&!t.secret(a)&&!a.body.isEmpty(),"只能指揮自己召喚的怪物");
        check(t.pending==null&&path!=null&&!path.isEmpty()&&actual.equals(path.getFirst())&&actual.dim().equals(u.dim()),"怪物位置已改變或等待裁定");
        check(!flying||a.fly>0,"這隻怪物沒有飛行速度");
        double d=cost(path);
        if(t.order.contains(a.id))check(canMove(a,t.current().equals(a.id),d,allowance(a,flying,false,false)),"非本回合、無法移動或剩餘速度不足");
    }
}
