package star;

import java.util.*;
import static star.Table.*;

/** A region spans complete X/Z chunks, inclusive. Recent speech is memory-only and is never saved in a campaign. */
final class Zones {
    static final int SIDE=32, PER_USER=12, MAX=256, RECENT=20;
    static final long RECENT_MS=30*60*1000L;
    record Cell(String dim,int x,int z){
        static Cell of(String dim,int bx,int bz){return new Cell(dim,Math.floorDiv(bx,16),Math.floorDiv(bz,16));}
    }
    record Zone(String id,String owner,String by,String name,String dim,int x,int z,int endX,int endZ){
        boolean contains(Cell p){return dim.equals(p.dim)&&p.x>=x&&p.x<=endX&&p.z>=z&&p.z<=endZ;}
        int area(){return (endX-x+1)*(endZ-z+1);}
        String dimensions(){return (endX-x+1)+" × "+(endZ-z+1);}
        boolean hears(Cell sender,String who,Cell dest,String other,Party party){
            return contains(sender)&&contains(dest)&&!party.apart(who,other);
        }
    }
    static boolean retired(String op){
        return Set.of("scene","newScene","paint","anchor","demo","adventure").contains(op);
    }
    // Map previews do not disclose creator identities or confer channel membership.
    record Area(String name,int x,int z,int endX,int endZ){
        boolean has(int i,int j){return i>=x&&i<=endX&&j>=z&&j<=endZ;}
        int size(){return (endX-x+1)*(endZ-z+1);}
    }
    record Pin(String actor,Adventure.Spot spot,boolean live){}
    record Atlas(String dim,List<Area> areas,List<Pin> pins){}
    static Atlas atlas(Table t,String id,boolean gm,Cell at,boolean preview){
        List<Area> areas=new ArrayList<>();
        if(preview)for(Zone r:t.zones.all.values()){
            if(!r.dim.equals(at.dim)||r.endX<at.x-12||r.x>at.x+12||r.endZ<at.z-12||r.z>at.z+12)continue;
            areas.add(new Area(r.name,r.x,r.z,r.endX,r.endZ));
        }
        areas.sort(Comparator.comparingInt(Area::size).reversed());
        List<Pin> pins=new ArrayList<>();
        for(Actor a:t.actors.values()){
            if(!a.npc||a.body.isEmpty()||t.secret(a))continue;
            if(!id.equals(a.owner)&&!(gm&&(t.party==null||t.party.controls(id,a))))continue;
            Adventure.Spot pos=t.live.get(a.id);
            boolean live=pos!=null;
            if(!live&&t.lastSummons!=null)pos=t.lastSummons.get(a.body);
            if(pos!=null)pins.add(new Pin(a.id,pos,live));
        }
        return new Atlas(at.dim,areas,pins);
    }
    static String bearing(double dx,double dz,float yaw){
        if(Math.hypot(dx,dz)<.8)return "原地";
        int n=(int)Math.round((Math.toDegrees(Math.atan2(-dx,dz))-yaw)/45.0);
        return new String[]{"正前","右前","右側","右後","後方","左後","左側","左前"}[Math.floorMod(n,8)];
    }
    record Request(String op,String id,String text,Cell pos,Cell first){}
    record Member(String account,String character){
        String label(){return character==null||character.isBlank()?account:character+" ("+account+")";}
    }
    record ListView(List<Zone> zones,Set<String> here,Cell first,Map<String,List<String>> members){
        ListView(List<Zone> zones,Set<String> here,Cell first){this(zones,here,first,Map.of());}
        List<String> people(String id){return members==null?List.of():members.getOrDefault(id,List.of());}
    }
    /** Explicit in/out of character commands also stay in the selected region. */
    record Post(boolean side,String body){}
    static Post parse(String raw,boolean side){
        String text=raw.strip(),low=text.toLowerCase(Locale.ROOT);
        for(String prefix:List.of("/ic","/ooc"))if(low.equals(prefix)||low.startsWith(prefix+" "))
            return new Post(prefix.equals("/ooc"),text.substring(prefix.length()).strip());
        return text.startsWith("/")?null:new Post(side,text);
    }
    record Message(String zone,boolean ooc,String text,boolean die){
        Message(String id,boolean side,String text){this(id,side,text,false);}
    }
    record Channel(String zone,boolean ooc){}
    static Channel nextUnread(ListView view,Map<Channel,Integer> unread,Channel current){
        var channels=new ArrayList<Channel>();
        for(var zone:view.zones())if(view.here().contains(zone.id()))
            for(boolean side:new boolean[]{false,true})channels.add(new Channel(zone.id(),side));
        int start=channels.indexOf(current);
        for(int step=1;step<=channels.size();step++){
            var channel=channels.get(Math.floorMod(start+step,channels.size()));
            if(unread.getOrDefault(channel,0)>0)return channel;
        }
        return null;
    }
    /** Client unread counters are deliberately bounded so a noisy room cannot overflow or dominate the HUD. */
    static int bumpUnread(int count){return Math.min(99,Math.max(0,count)+1);}
    static int totalUnread(Collection<Integer> counts){
        int total=0;for(Integer count:counts)if(count!=null)total=Math.min(999,total+Math.max(0,count));return total;
    }
    record Recent(String sender,Cell origin,Message message,long time){}
    /** A physical die belongs to the page and location where the server accepted the throw. */
    record ThrowRoom(String id,boolean side,Cell origin){
        boolean reaches(Zones zones,Party party,String who,String other,Cell destination){
            Zone zone=zones.all.get(id);
            return zone!=null&&zone.hears(origin,who,destination,other,party);
        }
        Message settled(Zones zones,String text){
            Zone z=zones.get(id);
            return new Message(id,side,"["+z.name()+" · "+(side?"場外":"場內")+" · 實體骰] "+text,true);
        }
    }
    ThrowRoom capture(String arg,Cell origin){
        if("".equals(arg))return null;
        check(arg!=null&&arg.length()==37&&(arg.startsWith("r")||arg.startsWith("o")),"骰子頻道格式錯誤");
        var z=get(arg.substring(1));
        check(z.contains(origin),"已離開RP 空間，未投擲");
        return new ThrowRoom(z.id(),arg.startsWith("o"),origin);
    }
    static Message rollHere(Table t,User u,Zone zone,boolean side,Cmd q){
        check(zone.contains(Cell.of(u.dim(),u.x(),u.z())),"已離開RP 空間，沒有擲骰");
        check(q!=null&&"0".equals(q.arg())&&q.text()!=null,"RP 空間只接受公開骰");
        String result;
        if("roll".equals(q.op())){
            Actor role=t.role(u.id(),u.gm());
            String who=!side&&role!=null?role.title()+" ("+u.name()+")":u.name();
            result=who+"  "+Table.roll(q.text(),false).desc();
        }else{
            check("check".equals(q.op())&&q.rev()==t.rev,"角卡已變更，請重新檢定");
            Actor a=t.actors.get(q.actor());
            check(a!=null&&!t.secret(a)&&(u.id().equals(a.owner)||t.governs(u,a)),"請選擇可操作的公開角色");
            result=t.checkResult(a,q.index(),q.mode(),q.text().strip())+" ("+u.name()+")";
        }
        return new Message(zone.id(),side,"["+zone.name()+" · "+(side?"場外":"場內")+" · 骰] "+result,true);
    }
    Map<String,Zone> all=new LinkedHashMap<>();
    transient Map<Channel,ArrayDeque<Recent>> speech;
    Map<Channel,ArrayDeque<Recent>> speech(){return speech==null?(speech=new HashMap<>()):speech;}
    void remember(String sender,Cell origin,Message message,long now){
        if(message.die())return;
        var lines=speech().computeIfAbsent(new Channel(message.zone(),message.ooc()),k->new ArrayDeque<>());
        lines.addLast(new Recent(sender,origin,message,now));
        while(lines.size()>RECENT)lines.removeFirst();
    }
    List<Message> recent(String id,boolean side,Cell destination,String recipient,Party party,long now){
        var zone=get(id);var lines=speech().get(new Channel(id,side));
        if(lines==null)return List.of();
        while(!lines.isEmpty()&&now-lines.getFirst().time()>RECENT_MS)lines.removeFirst();
        return lines.stream().filter(line->zone.hears(line.origin(),line.sender(),destination,recipient,party)).map(Recent::message).toList();
    }
    static Zone rectangle(String id,String owner,String by,String name,Cell a,Cell b){
        check(a!=null&&b!=null&&a.dim!=null&&a.dim.equals(b.dim),"請在同一維度標記兩角");
        check(Math.abs((long)a.x-b.x)<SIDE&&Math.abs((long)a.z-b.z)<SIDE,"每邊最多 32 個區塊");
        return new Zone(id,owner,by,clean(name,18),a.dim,Math.min(a.x,b.x),Math.min(a.z,b.z),Math.max(a.x,b.x),Math.max(a.z,b.z));
    }
    void store(Zone zone){
        for(var r:all.values())if(!r.id.equals(zone.id)&&r.dim.equals(zone.dim)&&r.name.equalsIgnoreCase(zone.name)&&
           r.x<=zone.endX&&zone.x<=r.endX&&r.z<=zone.endZ&&zone.z<=r.endZ)throw new IllegalArgumentException("重疊RP 空間請使用不同名稱");
        all.put(zone.id,zone);
    }
    Zone create(String user,String by,String name,Cell a,Cell b){
        check(all.size()<MAX&&all.values().stream().filter(r->user.equals(r.owner)).count()<PER_USER,"已達個人 12 或世界 256 個RP 空間上限");
        Zone r=rectangle(UUID.randomUUID().toString(),user,by,name,a,b);
        store(r);return r;
    }
    Zone get(String id){
        var z=all.get(id);check(z!=null,"RP 空間已不存在");return z;
    }
    void edit(String user,String id,String name,boolean remove){
        var r=get(id);check(r.owner.equals(user),"只有建立者可管理RP 空間");
        if(remove){all.remove(id);if(speech!=null)speech.keySet().removeIf(k->k.zone().equals(id));}
        else store(new Zone(id,user,r.by,clean(name,18),r.dim,r.x,r.z,r.endX,r.endZ));
    }
    ListView list(String user,Cell p,Cell first){
        var here=new HashSet<String>();
        var shown=new ArrayList<Zone>();
        for(var r:all.values()){
            if(r.contains(p))here.add(r.id);
            if(here.contains(r.id)||r.owner.equals(user))shown.add(r);
        }
        shown.sort(Comparator.comparing((Zone z)->!here.contains(z.id)).thenComparingInt(Zone::area));
        return new ListView(shown,here,first);
    }
    static ListView presence(ListView base,String viewer,Map<String,Cell> positions,Map<String,Member> users,Party party){
        var members=new LinkedHashMap<String,List<String>>();
        for(var zone:base.zones())if(base.here().contains(zone.id())){
            var people=new ArrayList<String>();
            for(var e:users.entrySet()){
                Cell at=positions.get(e.getKey());
                if(at!=null&&zone.contains(at)&&(party==null||!party.apart(viewer,e.getKey())))people.add(e.getValue().label());
            }
            people.sort(String.CASE_INSENSITIVE_ORDER);
            if(people.size()>32)people.subList(32,people.size()).clear();
            members.put(zone.id(),List.copyOf(people));
        }
        return new ListView(base.zones(),base.here(),base.first(),members);
    }
    void validate(){
        check(all!=null&&all.size()<=MAX,"RP 空間數量錯誤");
        for(var e:all.entrySet()){
            var z=e.getValue();
            check(z!=null&&e.getKey().equals(z.id)&&!z.owner.isBlank()&&!z.by.isBlank()&&
              z.equals(rectangle(z.id,z.owner,z.by,z.name,new Cell(z.dim,z.x,z.z),new Cell(z.dim,z.endX,z.endZ))),"RP 空間資料錯誤");
        }
    }
}
