package star;
import java.util.*;
import static java.lang.Math.*;
import static star.Table.*;

/** Positions are independent of legacy scene cells. World targeting and movement share a 5 ft block. */
final class Adventure {
    record Spot(String dim,int x,int y,int z){
        double distance(Spot b){return dim.equals(b.dim)?hypot(hypot((double)x-b.x,(double)z-b.z),(double)y-b.y):Double.POSITIVE_INFINITY;}
        Spot offset(int dx,int dy,int dz){return new Spot(dim,x+dx,y+dy,z+dz);}
    }
    record Cast(Spot center,List<String> ids,String extra,String damage){}
    static List<String> pick(Map<String,Spot> all,String source,Action f,Spot c){
        Spot a=all.get(source);
        if(a==null||c==null||!a.dim.equals(c.dim))return List.of();
        if(f.shape==5)return List.of(source);
        double d=a.distance(c);
        if(d>max(f.range,f.size)&&f.shape!=2&&f.shape!=3||d>160)return List.of();
        var result=new ArrayList<String>();
        all.forEach((id,b)->{
            if(!a.dim.equals(b.dim))return;
            boolean ok;
            if(f.shape==0)ok=b.equals(c);
            else if(f.shape==1)ok=b.distance(c)<=f.size;
            else if(f.shape==4)ok=max(abs(b.y-c.y),max(abs(b.x-c.x),abs(b.z-c.z)))<=f.size;
            else{
                double along=((double)(c.x-a.x)*(b.x-a.x)+(double)(c.z-a.z)*(b.z-a.z)+(double)(c.y-a.y)*(b.y-a.y))/d;
                double side=sqrt(max(0,pow(a.distance(b),2)-along*along));
                ok=along>0&&along<=f.size+1e-7&&side<=(f.shape==2?along/2:.5)+1e-7;
            }
            if(ok)result.add(id);
        });
        return result;
    }
    static List<String> participants(Map<String,Spot> all,String source,Action f,Spot center,List<String> order){
        var result=pick(all,source,f,center);
        if(order.isEmpty())return result;
        boolean fighting=order.contains(source);
        return result.stream().filter(id->order.contains(id)==fighting).toList();
    }
    static List<Actor> verify(Table t,Actor a,Action f,Cast cast){
        Spot from=t.live.get(a.id);
        check(from!=null&&cast!=null&&cast.center!=null,"請先扮演角色或召喚 NPC");
        double distance=from.distance(cast.center);
        check(switch(f.shape){case 5->distance==0;case 2,3->distance>0&&distance<=160;default->distance<=f.range;},"距離或維度不符");
        var ids=participants(t.live,a.id,f,cast.center,t.order);
        if(t.party!=null)ids=ids.stream().filter(k->t.party.target(t,a,t.actors.get(k))).toList();
        if(f.shape==0){
            check(cast.ids!=null&&cast.ids.size()==1&&ids.contains(cast.ids.getFirst()),"單體目標已移動，請重新選擇");
            return List.of(t.actors.get(cast.ids.getFirst()));
        }
        check(!ids.isEmpty()&&cast.ids!=null&&ids.size()==cast.ids.size()&&ids.containsAll(cast.ids)&&cast.ids.containsAll(ids),"目標已移動，請重新瞄準");
        check(ids.stream().allMatch(id->t.order.contains(a.id)==t.order.contains(id)),"交戰與未參戰角色分開結算");
        return ids.stream().map(t.actors::get).toList();
    }
    static Actor blank(String name,String owner){
        Actor a=new Actor();a.name=name;a.owner=owner;a.hp=a.max=a.speed=0;a.ac=10;
        Arrays.fill(a.scores,10);a.mod=new int[6];a.saves=new int[6];a.skills=new int[18];a.slots=new int[10];a.cap=new int[10];
        return a;
    }
    static void edit(Actor a,String key,int i,String value,boolean gm){
        switch(key){
            case "max"->{int m=n(value,0,9999);a.hp=a.max==0?m:min(m,a.hp);a.max=m;}
            case "hp"->a.hp=n(value,0,a.max);
            case "temp"->a.temp=n(value,0,9999);
            case "ac"->a.ac=n(value,0,60);
            case "speed","fly","swim","climb","burrow"->{
                int feet=n(value,0,500);check(feet%5==0,"速度請填 5 的倍數（呎）");
                switch(key){
                    case "speed"->a.speed=feet/5;
                    case "fly"->{a.fly=feet/5;}
                    case "climb"->a.climb=feet/5;
                    case "burrow"->a.burrow=feet/5;
                    default->a.swim=feet/5;
                }
            }
            case "level"->Profession.level(a,n(value,0,20));
            case "profession"->Profession.apply(a,value);
            case "casting"->a.casting=n(value,-1,5);
            case "training"->a.training=value.isBlank()?"":clean(value,120);
            case "bio"->a.bio=value.isEmpty()?"":clean(value,160);
            case "save"->a.saves[i]=n(value,-30,50);
            case "skill"->a.skills[i]=n(value,-30,50);
            case "score"->{
                int num=n(value,1,30),mod=floorDiv(num-10,2),diff=mod-a.mod[i];
                a.mod[i]=mod;a.scores[i]=num;a.saves[i]+=diff;
                for(int j=0;j<18;j++)if(ATTR[j]==i)a.skills[j]+=diff;
            }
            case "slot"->{
                check(i>=1&&i<=9,"環位錯誤");int[] v=nums(value,2,0,99);check(v[0]<=v[1],"剩餘超過上限");
                if(a.cap[i]!=v[1])Profession.manual(a);
                a.slots[i]=v[0];a.cap[i]=v[1];
            }
            case "res"->{String type=TYPES[i];if(a.res.remove(type))a.immune.add(type);else if(a.immune.remove(type))a.weak.add(type);else if(!a.weak.remove(type))a.res.add(type);}
            default->throw new IllegalArgumentException("不支援此欄位");
        }
        if(key.equals("hp")||key.equals("max")){
            if(a.hp>0){a.resetDeath();a.states.remove("昏迷");}else a.focusOff();
        }
        for(int[] arr:List.of(a.skills,a.saves))for(int v:arr)check(v>=-30&&v<=99,"加值超出範圍");
    }
    static String free(String formula,int mode,String add){
        if(mode!=0){
            var match=java.util.regex.Pattern.compile("^(?:1)?d([0-9]+)(?=$|[-+*/])").matcher(formula);
            check(match.find(),"優劣勢適用首顆單骰，例如 d20+5");
            formula="2d"+match.group(1)+(mode>0?"kh1":"kl1")+formula.substring(match.end());
        }
        return Formula.parse(add.isBlank()?formula:"("+formula+")+("+add+")",false).text();
    }
    static Roll plus(Roll base,String bonus){
        if(bonus==null||bonus.isBlank())return base;
        check(bonus.length()<=48,"額外骰式最多 48 字");
        Roll b=roll(bonus,false);
        return new Roll(base.total()+b.total(),base.desc()+"  額外 ("+b.desc()+") → "+(base.total()+b.total()));
    }
    static double distance(double dx,double dy,double dz,boolean fly,boolean swim,boolean climb){
        double h=hypot(dx,dz);
        if(fly||swim)return hypot(h,dy);
        return max(h,climb?abs(dy):max(0,dy));
    }
    static double allowance(Actor a,boolean fly,boolean swim,boolean climb){
        return (a.dashing?2:1)*baseSpeed(a,fly,swim,climb);
    }
    private static double baseSpeed(Actor a,boolean fly,boolean swim,boolean climb){
        if(fly)return a.fly;
        if(swim)return a.swim>0?a.swim:a.speed/2d;
        if(climb)return a.climb>0?a.climb:a.speed/2d;
        return a.speed;
    }
    // Unpowered falls can still land a waiting player.
    record Step(double dx,double dy,double dz,double spent,boolean clipped){}
    static Step limitStep(Actor a,boolean turn,double dx,double dy,double dz,boolean fly,boolean swim,boolean climb){
        double length=distance(dx,dy,dz,fly,swim,climb);
        double left=turn&&a.conscious()&&!a.has("受束縛")?max(0,allowance(a,fly,swim,climb)-a.travel):0;
        if(length<=left)return new Step(dx,dy,dz,length,false);
        double ratio=left/length;
        return new Step(dx*ratio,dy<0&&!fly&&!swim&&!climb?dy:dy*ratio,dz*ratio,left,true);
    }
    static boolean canMove(Actor a,boolean turn,double cost,double budget){
        return turn&&a.conscious()&&!a.has("受束縛")&&a.travel+cost<=budget+.000001;
    }
}
