package star;
import static star.Table.*;
import static star.Verify.ok;
import static star.Verify.fails;

class PersonaTests extends CampaignTest {
    void run(){
        Actor a=Catalog.hero("旅人","a");hero=a.id;t.add(a,0,0);
        t.dim="overworld";t.ox=5;t.oz=-5;
        fails(()->t.play(user("b"),hero,hero),"card copy grants no role permission");
        fails(()->t.play(user("a"),hero,"wrong"),"require matching held card");
        fails(()->t.play(user("dm"),hero,hero),"DM cannot assume assigned PC");
        hero().hidden=true;
        fails(()->t.play(user("a"),hero,hero),"hidden role rejected");
        hero().hidden=false;
        t.play(user("a"),hero,hero);
        ok(hero.equals(see("b").playing.get("a")),"other client sees active PC");
        t.apply(user("a"),c("chat",hero,0,"你好","",0,0));
        ok(t.log.getLast().body().startsWith("旅人 (Alice)"),"IC character and account label");
        t.apply(user("a"),c("chat",hero,1,"稍等","",0,0));
        ok(t.log.getLast().body().startsWith("Alice "),"OOC retains account");
        fails(()->t.step(user("a")),"walking is opt in");
        t.walking.add("a");
        ok(t.step(user("a"))==null,"standing still has no cost");
        User moved=new User("a","Alice",false,"overworld",6,70,-5,names);
        t.apply(moved,t.step(moved));
        ok(hero().x==1&&hero().z==0,"player moves in board coordinates");
        fails(()->t.step(new User("a","Alice",false,"nether",7,70,-5,names)),"no cross dimension moves");
        t.apply(user("a"),c("look",hero,-1,"","",0,0));
        ok(see("b").actors.getFirst().stature==-1&&factor(-1)==0.72,"public small scale");
        fails(()->t.apply(user("a"),c("look",hero,4,"","",0,0)),"size upper bound");
        fails(()->t.apply(user("b"),c("look",hero,1,"","",0,0)),"appearance owner check");
        Table saved=Storage.parse(G.toJson(t));
        ok(saved.actors.get(hero).stature==-1&&saved.playing.isEmpty()&&saved.walking.isEmpty(),"save stature without live player bindings");
        hero().owner="b";
        ok(t.role("a",false)==null&&see("b").playing.isEmpty(),"reassignment revokes role");
        t.leave("a");
        ok(t.playing.isEmpty()&&t.walking.isEmpty(),"leave clears walking and role");
        hero().owner="";hero().npc=true;
        t.play(user("dm"),hero,hero);
        ok(t.role("dm",true)==hero()&&t.role("dm",false)==null,"unassigned NPC requires DM");
    }
}
