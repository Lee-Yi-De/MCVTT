package star;
import java.util.*;
import static star.Table.*;
import static star.Verify.ok;
import static star.Verify.fails;
import java.nio.file.*;
import com.google.gson.*;
import java.nio.charset.StandardCharsets;

class CampaignTest {
    static final Map<String,String> names=Map.of("dm","DM","a","Alice","b","Bob","c","Claude","d","Dusk","e","Eric");
    User user(String id){return new User(id,names.get(id),id.equals("dm"),"overworld",5,70,-5,names);}
    Table t=new Table();
    String hero="";
    Cmd c(String op,String actor,int i,String text,String arg,int x,int z){return new Cmd(op,t.rev,actor,x,z,i,0,text,arg);}
    void dm(String op){t.apply(user("dm"),c(op,hero,0,"","",0,0));}
    void paint(int type,int x,int z,int u,int v){t.apply(user("dm"),c("paint",hero,type,x+" "+z,"",u,v));}
    Actor hero(){return t.actors.get(hero);}
    View see(String id){return t.view(id,id.equals("dm"),names);}
    void put(String op,String label){t.apply(user("dm"),c(op,hero,0,label,"",0,0));}
    static int bytes(String s){return s.getBytes(StandardCharsets.UTF_8).length;}
    void checks()throws Exception{
        User gm=user("dm"),a=user("a"),b=user("b");
        dm("admission");
        ok(see("b").requireApproval,"require GM for new PCs");
        fails(()->t.apply(a,c("hero","",0,"new","",0,0)),"cannot bypass approval");
        dm("undo");ok(!see("b").requireApproval,"reopen creation");
        fails(()->t.apply(a,c("adventure","",0,"","",0,0)),"adventure GM only");
        dm("adventure");
        ok(t.actors.size()==10&&see("b").actors.size()==9,"adventure fog");
        ok(see("a").pages.size()==1&&t.journal.pages.size()==4,"adventure drafts");
        String publicView=G.toJson(see("a"));
        ok(!publicView.contains("彌爾")&&!publicView.contains("三段求救")&&!publicView.contains("壺底的刻字"),"no adventure spoilers");
        fails(()->dm("adventure"),"adventure cannot overwrite");
        paint(3,4,-5,8,1);
        ok(see("b").actors.size()==10,"rescue revealed");
        dm("start");
        String now=t.current();int priorCount=t.order.size();
        var npc=t.actors.values().stream().filter(x->x.npc).findFirst().orElseThrow();
        t.apply(gm,c("copyNpc",npc.id,0,"幕後增援","",0,0));
        Actor reinforcement=new ArrayList<>(t.actors.values()).getLast();
        ok(reinforcement.hidden&&reinforcement.npc&&reinforcement.owner.isEmpty()&&!G.toJson(see("b")).contains("幕後增援"),"hidden fresh NPC copy");
        fails(()->t.apply(gm,c("joinCombat",reinforcement.id,0,"","",0,0)),"hidden initiative denied");
        t.apply(gm,c("hide",reinforcement.id,0,"","",0,0));
        t.apply(gm,c("joinCombat",reinforcement.id,0,"","",0,0));
        ok(t.current().equals(now)&&t.order.size()==priorCount+1&&t.round==1,"reinforcement preserves active turn");
        fails(()->t.apply(gm,c("joinCombat",reinforcement.id,0,"","",0,0)),"no duplicate initiative");
        dm("undo");dm("undo");dm("undo");dm("undo");
        dm("undo");dm("undo");
        ok(t.actors.isEmpty()&&t.journal.pages.isEmpty()&&t.terrain.wall.isEmpty(),"adventure undo");
        paint(0,0,0,0,0);
        fails(()->dm("adventure"),"preserve existing terrain");
        dm("undo");
        t.apply(gm,c("demo","",0,"","",0,0));hero=t.actors.keySet().iterator().next();
        t.apply(gm,c("owner",hero,0,"","a",0,0));
        ok(see("b").get(hero).actions.isEmpty()&&see("a").get(hero).actions.size()==10,"non-owner limited sheet");
        hero().bio="PRIVATE_BIO";
        ok(!G.toJson(see("b")).contains("PRIVATE_BIO"),"biography not transmitted to non-owner");
        for(int mode=0;mode<4;mode++){
            t.apply(a,c("check",hero,12,"",""+mode,0,0));
            var e=t.fresh.getFirst();
            ok(e.visible("a",false)==(mode!=3)&&e.visible("b",false)==(mode==0)&&e.visible("dm",true)==(mode!=1),"roll audience mode "+mode);
        }
        fails(()->t.apply(b,c("check",hero,0,"","2",0,0)),"private check requires ownership");
        put("newPage","SECRET_TITLE");String key=t.journal.pages.getFirst().id();
        t.apply(gm,c("pageSecret",hero,0,"DO_NOT_SEND",key,0,0));
        t.apply(gm,c("pageBody",hero,0,"PUBLIC_TEXT",key,0,0));
        ok(!G.toJson(see("a")).contains("SECRET_TITLE"),"draft never transmitted");
        t.apply(gm,c("publish",hero,0,"",key,0,0));
        ok(G.toJson(see("b")).contains("PUBLIC_TEXT")&&!G.toJson(see("b")).contains("DO_NOT_SEND"),"published notes scrub GM text");
        fails(()->t.apply(b,c("publish",hero,0,"",key,0,0)),"unprivileged publication denied");
        t.apply(gm,c("stage",hero,0,"HIDDEN_NPC","",9,4));
        Actor spy=t.actors.values().stream().filter(v->v.hidden).findFirst().get();
        t.apply(gm,c("check",spy.id,1,"","0",0,0));
        ok(!G.toJson(see("a")).contains("HIDDEN_NPC")&&G.toJson(see("dm")).contains("HIDDEN_NPC"),"staged NPC and roll hidden from initial snapshot");
        paint(0,2,-2,2,2);
        ok(!t.terrain.clear(0,0,4,0)&&!t.terrain.clear(4,0,0,0),"symmetric wall intersection");
        fails(()->t.apply(a,c("move",hero,0,"","",3,0)),"cannot move through wall");
        fails(()->t.apply(a,c("use",hero,1,"","",5,0)),"cannot place spell beyond wall");
        ok(t.terrain.pick(t.actors.values(),hero(),hero().actions.get(1),1,0).size()==1,"explosion blocked by wall");
        paint(2,2,-2,6,1);
        ok(!see("a").terrain.blocked(2,1)&&see("dm").terrain.blocked(2,1)&&see("a").actors.size()==2,"fog hides walls and tokens");
        fails(()->t.apply(a,c("move",hero,0,"","",3,0)),"movement through dark area rejected");
        paint(3,2,-2,6,1);paint(1,2,-2,2,2);
        ok(see("b").actors.size()==5&&t.terrain.clear(0,0,5,0),"erase fog then wall restores path");
        fails(()->paint(0,0,0,0,0),"painting on a token rolls back");
        dm("review");
        t.apply(a,c("use",hero,1,"","",7,-1));long v=t.rev;
        ok(t.pending!=null&&hero().slots[3]==2&&t.pending.outcomes.size()==3,"provisional outcomes consume nothing");
        ok(see("a").busy&&see("a").pending==null&&see("dm").pending!=null,"adjudication details restricted to GM");
        fails(()->t.apply(b,c("commit",hero,0,"","",0,0)),"players cannot confirm");
        fails(()->t.apply(a,c("use",hero,1,"","",7,-1)),"second action during review denied");
        fails(()->dm("next"),"turn lock during review");
        String provisional=G.toJson(t.pending);Table reloaded=Storage.parse(G.toJson(t));
        ok(G.toJson(reloaded.pending).equals(provisional),"save/load does not reroll pending damage");
        Result row=t.pending.outcomes.getFirst();String target=row.target;
        int initial=t.actors.get(target).hp,amount=row.amount;
        dm("decide");ok(row.adjusted()==amount/2&&t.rev>v,"adjudicated half rounded down");
        dm("decide");Cmd confirm=c("commit",hero,0,"","",0,0);t.apply(gm,confirm);
        ok(t.actors.get(target).hp==initial&&hero().slots[3]==1&&t.pending==null,"immunity override + one slot");
        fails(()->t.apply(gm,confirm),"no duplicate approval");
        dm("undo");ok(t.pending==null&&hero().slots[3]==2,"undo restores entire reviewed action");
        t.apply(a,c("use",hero,1,"","",7,-1));dm("reject");
        ok(hero().slots[3]==2&&hero().used==0,"rejection does not consume action");
        dm("review");
        t.apply(gm,c("hp",hero,0,"-6","",0,0));paint(0,8,8,9,8);
        put("newScene","Forest");
        ok(t.actors.size()==1&&hero().hp==26&&!t.terrain.blocked(8,8)&&t.history.isEmpty(),"scene transition carries public PCs only");
        ok(see("b").scenes.isEmpty(),"inactive scenes invisible to players");
        t.apply(gm,c("hp",hero,0,"-5","",0,0));t.apply(a,c("move",hero,0,"","",3,2));
        put("scene","初始場景");ok(hero().x==0&&hero().hp==21&&t.terrain.blocked(8,8)&&t.actors.size()==6,"return restores local positions, updated HP and walls");
        fails(()->put("newScene","Forest"),"scene duplicate blocked");
        fails(()->t.apply(b,c("scene",hero,0,"Forest","",0,0)),"player cannot switch scene");
        int previous=hero().hp;
        t=Storage.parse(G.toJson(t));ok(hero().hp==previous&&t.scenes.containsKey("Forest")&&t.journal.pages.size()==1,"scene and handout round trip");
        deathTests();syncTests();migration();groupTests();submissions();
    }
    void deathTests(){
        Actor a=new Actor();a.hurt(33);ok(a.hp==0&&a.has("昏迷"),"PC falls unconscious");
        a.death(1);ok(a.failed==2,"natural 1 counts for two failures");
        a.death(20);ok(a.hp==1&&!a.has("昏迷")&&a.failed==0,"natural 20 restores one HP");
        a.hurt(1);a.death(10);a.death(12);a.death(19);ok(a.stable&&!a.dead,"three successful death saves stabilize");
        a.hurt(1,true);ok(!a.stable&&a.failed==2,"critical damage destabilizes");
        a.hurt(1);a.heal(10);ok(a.dead&&a.hp==0,"death blocks ordinary healing");
        Actor b=new Actor();b.hurt(65);ok(b.dead,"massive damage");
        b.resetTurn();b.spend(0);b.spend(2);
        ok(b.spent(0)&&b.spent(2)&&!b.spent(1)&&!b.spent(3),"independent action budgets");
        b.resetTurn();ok(!b.spent(0)&&!b.spent(2),"budget refresh");
    }
    void syncTests(){
        t=new Table();User gm=user("dm");
        for(int k=0;k<5;k++){
            String id="abcde".substring(k,k+1);
            t.apply(user(id),c("hero","",0,"Hero"+id,"",k*3,-4));
        }
        hero=t.actors.keySet().iterator().next();
        for(int k=0;k<35;k++)t.apply(gm,c("npc",hero,0,"NPC"+k,"",k%9,k/9+2));
        Map<String,View> clients=new HashMap<>();Map<String,Delta.Cache> caches=new HashMap<>();
        for(String id:names.keySet()){
            var ca=new Delta.Cache();caches.put(id,ca);
            clients.put(id,G.fromJson(ca.packet(see(id),List.of(),true).substring(1),View.class));
        }
        long full=0,delta=0;int packets=0;
        for(int n=0;n<50;n++){
            Cmd move=c("move",hero,0,"","",(n+1)%2,-4);
            t.apply(user("a"),move);
            for(String id:names.keySet()){
                View truth=see(id),old=clients.get(id);
                String msg=caches.get(id).packet(truth,t.fresh,false);
                if(!msg.startsWith("D"))throw new AssertionError("unnecessary full sync");
                var patch=G.fromJson(msg.substring(1),Delta.Patch.class);
                View updated=Delta.merge(old,patch);clients.put(id,updated);
                if(!G.toJsonTree(updated).equals(G.toJsonTree(truth)))throw new AssertionError("drift "+id+" / "+n);
                if(n==1&&id.equals("b"))fails(()->Delta.merge(updated,patch),"duplicate patch requires resync");
                delta+=bytes(msg);full+=bytes("V"+G.toJson(truth));packets++;
            }
            if(n==2)fails(()->t.apply(user("a"),move),"simultaneous stale move rejected");
        }
        ok(packets==300&&delta<full/2,"six views match authoritative state across fifty moves");
        System.out.printf(Locale.ROOT,"BENCH views=6 tokens=40 moves=50 packets=%d full=%d delta=%d saved=%.2f%%%n",packets,full,delta,100d*(full-delta)/full);
        var cb=caches.get("b");
        String demotion=cb.packet(t.view("b",true,names),List.of(),false);
        ok(demotion.startsWith("V")&&cb.packet(see("b"),List.of(),false).startsWith("V"),"permission changes rebuild from scratch");
        t.apply(user("a"),c("chat",hero,3,"secret","b",0,0));
        ok(Delta.lines(t.fresh,"c",false).isEmpty()&&Delta.lines(t.fresh,"dm",true).isEmpty()&&Delta.lines(t.fresh,"b",false).size()==1,"private chat delta restricted");
        t.apply(user("a"),c("roll",hero,0,"1d20","3",0,0));
        ok(Delta.lines(t.fresh,"a",false).isEmpty()&&Delta.lines(t.fresh,"dm",true).size()==1,"blind roll invisible to sender");
        var reconnect=new Delta.Cache();
        ok(!reconnect.packet(see("d"),List.of(),true).contains("secret"),"reconnect filters whispers");
        ok(!reconnect.packet(see("d"),List.of(),true).contains("暗骰"),"reconnect filters blind results");
        t.apply(gm,c("hide",t.actors.values().stream().filter(z->z.npc).findFirst().get().id,0,"","",0,0));
        var removed=G.fromJson(reconnect.packet(see("d"),t.fresh,false).substring(1),Delta.Patch.class);
        ok(Delta.merge(clients.get("d"),removed).actors.size()==39,"removal patch prunes concealed actor");
    }
    void submissions(){
        t=new Table();hero="";
        Actor template=Catalog.hero("PlayerSecret","forged");template.skin="not_a_skin";template.x=100;template.hidden=true;
        String payload=G.toJson(template);
        t.apply(user("a"),c("submit","",0,payload,"",0,0));
        String token=see("dm").inbox.getFirst().key();
        ok(t.actors.isEmpty()&&see("a").inbox.size()==1&&!G.toJson(see("b")).contains("PlayerSecret"),"card request waiting, filtered by sender");
        fails(()->t.apply(user("a"),c("submit","",0,payload,"",0,0)),"only one active request");
        fails(()->t.apply(user("a"),c("approve","",0,"",token,2,2)),"player cannot self approve");
        fails(()->t.apply(user("b"),c("withdraw","",0,"",token,2,2)),"other player cannot withdraw");
        t=Storage.parse(G.toJson(t));
        t.apply(user("dm"),c("approve","",0,"",token,2,2));
        Actor pc=t.actors.values().iterator().next();
        ok(pc.owner.equals("a")&&!pc.hidden&&!pc.id.equals(template.id)&&pc.skin.isEmpty()&&pc.x==2&&pc.z==2,"GM approval assigns real submitter and selected location");
        fails(()->t.apply(user("dm"),c("approve","",0,"",token,2,2)),"ticket cannot be reused");
        dm("undo");ok(t.actors.isEmpty()&&t.inbox.size()==1,"undo approval returns card to queue");
        t.apply(user("a"),c("withdraw","",0,"",token,0,0));ok(t.inbox.isEmpty(),"sender withdrawal");
        fails(()->t.apply(user("a"),c("submit","",0,G.toJson(Catalog.npc("No")),"",0,0)),"reject player NPC submissions");
    }
    void groupTests(){
        t=new Table();t.apply(user("dm"),c("demo","",0,"","",0,0));
        List<Actor> team=t.actors.values().stream().filter(a->a.team==0).toList();
        hero=team.getFirst().id;String ids=hero+","+team.getLast().id;
        Cmd q=c("group",hero,20,ids,"50 0 0",0,0);
        fails(()->t.apply(user("b"),q),"party check GM only");
        t.apply(user("dm"),q);
        ok(t.actors.values().stream().allMatch(a->a.has("中毒")==(a.team==0)),"apply poison only to selected failed saves");
        dm("undo");ok(t.actors.values().stream().noneMatch(a->a.has("中毒")),"one undo reverts party condition");
        t.apply(user("dm"),c("group",hero,12,ids,"12 -1 1",0,0));
        ok(Delta.lines(t.fresh,"a",false).isEmpty()&&Delta.lines(t.fresh,"dm",true).size()==3,"secret party check private including summary");
        fails(()->t.apply(user("dm"),c("group",hero,12,ids,"12 1 1",0,0)),"blind party check cannot expose status");
        fails(()->t.apply(user("dm"),c("group",hero,12,hero+","+hero,"12 0 0",0,0)),"duplicate party target denied");
        t.apply(user("dm"),c("owner",hero,0,"","a",0,0));
        Action react=Catalog.act("reaction",3,5,0,1,"1d6",0,0,-1);react.cost=2;
        t.apply(user("dm"),c("give",hero,0,G.toJson(react),"",0,0));
        int idx=hero().actions.size()-1;
        dm("start");dm("strict");if(t.current().equals(hero))dm("next");
        t.apply(user("a"),c("use",hero,idx,"","",0,0));
        ok(hero().reaction&&hero().used==0,"reaction out of turn");
        fails(()->t.apply(user("a"),c("use",hero,idx,"","",0,0)),"second reaction rejected");
        while(!t.current().equals(hero))dm("next");
        ok(!hero().reaction,"reaction resets on new turn");
    }
    void migration()throws Exception{
        Table legacy=Storage.parse(Files.readString(Path.of("test/legacy-v010.json")));
        Actor old=legacy.actors.values().iterator().next();
        ok(legacy.strict&&legacy.rev==17&&legacy.ox==42&&legacy.actors.size()==5,"real 0.1.0 serialized file: world and actors");
        ok(old.hp==11&&old.slots[3]==1&&old.actions.get(5).left==1&&old.owner.equals("legacy"),"real 0.1.0 resources and controller");
        ok(legacy.view("legacy",false,names).get(old.id).actions.size()==10,"real 0.1.0 permissions preserved");
        JsonObject doc=G.toJsonTree(t).getAsJsonObject();
        for(String k:List.of("schema","terrain","scene","scenes","journal","review","pending"))doc.remove(k);
        for(var actor:doc.getAsJsonObject("actors").entrySet()){
            for(String k:List.of("bonus","reaction","deathRolled","stable","passed","failed","dead","concentrating"))actor.getValue().getAsJsonObject().remove(k);
        }
        Path dir=Files.createTempDirectory("star-migrate-");String original=doc.toString();
        try{
            Files.writeString(dir.resolve("campaign.json"),original);
            Table migrated=Storage.load(dir);
            ok(migrated.schema==10&&migrated.terrain!=null&&migrated.actors.size()==40,"legacy migration");
            Storage.save(dir,migrated);Storage.save(dir,migrated);
            ok(Files.readString(dir.resolve("campaign-v010.original.json")).equals(original),"preserve original v0.1 bytes");
            ok(Storage.load(dir).actors.size()==40,"read saved schema 10");
            var older=G.toJsonTree(t).getAsJsonObject();older.addProperty("schema",2);
            older.remove("cardRecipients");
            for(var item:older.getAsJsonObject("actors").entrySet()){
                var actor=item.getValue().getAsJsonObject();
                for(String name:List.of("intro","requester","layout","portrait"))actor.remove(name);
            }
            String v2=older.toString();Files.writeString(dir.resolve("campaign.json"),v2);
            Table upgraded=Storage.load(dir);
            ok(upgraded.schema==10&&upgraded.cardRecipients.isEmpty()&&upgraded.actors.firstEntry().getValue().portrait.isEmpty(),"v2 saves get blank card fields");
            Storage.save(dir,upgraded);
            ok(Files.readString(dir.resolve("campaign-v020.original.json")).equals(v2),"v2 backup preserved byte-for-byte");
            doc.addProperty("schema",99);
            fails(()->Storage.parse(doc.toString()),"refuse future schema");
            fails(()->Storage.parse("{}"),"refuse empty JSON");
        }finally{
            try(var files=Files.list(dir)){for(Path path:files.toList())Files.delete(path);}
            Files.delete(dir);
        }
    }
}
