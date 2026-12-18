package star;
import java.util.*;
import static star.Table.*;
import static star.Tumble.*;
import static star.Verify.ok;
import static star.Verify.fails;
import org.joml.Vector3f;

class DiceTests extends CampaignTest{
    Actor add(String name,String owner,int x,int z){
        Actor a=Catalog.hero(name,owner);t.add(a,x,z);return a;
    }
    void checksDice(){
        var a=user("a");var b=user("b");var g=user("dm");
        Actor caster=add("caster","dm",-6,0);hero=caster.id;
        String alice=add("Alice","a",1,0).id,bob=add("Bob","b",0,1).id;
        String offline=add("out","offline",0,0).id;
        t.apply(g,c("use",hero,1,"","",0,0));
        ok(t.pending.waiting()&&see("a").waitingSaves==2&&hero().slots[3]==2,"online PCs prompted before any payment");
        ok(see("a").ask.target().equals(alice)&&see("b").ask.target().equals(bob)&&see("c").ask==null&&see("a").pending==null,"each player sees only own request");
        ok(!t.pending.outcomes.stream().filter(r->r.target.equals(offline)).findFirst().orElseThrow().waiting,"offline actors resolve without deadlock");
        String token=t.pending.token;
        Cmd first=c("saveAnswer",alice,0,"",token,0,0),second=c("saveAnswer",bob,0,"",token,0,0);
        fails(()->t.apply(b,first),"no player can answer another PC");
        fails(()->t.apply(g,c("commit",hero,0,"","",0,0)),"no GM commit before saves");
        fails(()->t.apply(a,c("saveAll",hero,0,"",token,0,0)),"no unauthorized bulk saves");
        t.apply(a,first);
        ok(see("a").ask==null&&see("b").ask!=null&&hero().slots[3]==2,"one answer leaves others pending");
        fails(()->t.apply(a,first),"save replay rejected");
        t=Storage.parse(G.toJson(t));ok(see("b").ask.token().equals(token),"request survives save/load");
        t.apply(b,second);
        ok(t.pending==null&&hero().slots[3]==1&&hero().used==1,"same-revision answers both accepted, exactly one commit");
        dm("undo");ok(t.pending==null&&hero().slots[3]==2&&t.actors.get(alice).hp==32,"undo after restart restores pre-save state");
        dm("review");t.apply(g,c("use",hero,1,"","",0,0));
        fails(()->t.apply(b,second),"previous cast ticket rejected");
        t.apply(g,c("saveAll",hero,0,"",t.pending.token,0,0));
        ok(!t.pending.waiting()&&hero().slots[3]==2&&t.pending.outcomes.getFirst().detail.contains("代擲"),"GM proxy proceeds to review");
        dm("reject");ok(hero().slots[3]==2&&see("a").ask==null,"cancellation clears all prompts");
        dm("autoSave");dm("review");t.apply(g,c("use",hero,1,"","",0,0));
        ok(t.pending==null&&hero().slots[3]==1,"automatic saves opt out");
        Random rng=new Random(3214);
        for(int n:new int[]{4,6,8,10,12,20}){
            Face[] faces=MODELS.get(n);
            boolean flat=Arrays.stream(faces).allMatch(f->Arrays.stream(f.corners()).allMatch(p->Math.abs(f.normal().dot(p)-f.normal().dot(f.center()))<.0001));
            ok(flat&&faces.length==n,"planar faces d"+n);
            Set<Integer> rolled=new HashSet<>();boolean correct=true;
            for(int k=0;k<350;k++){
                Body die=new Body(n,0,1.45,0,.28,.10,.17,rng);int hits=0;
                for(int i=0;i<120&&!die.done();i++){
                    die.step((x,y,z,dx,dy,dz)->new Tumble.Delta(Math.min(2.0-x,dx),Math.max(R-y,dy),dz));
                    if(die.bounced)hits++;
                }
                if(!die.done()||die.face<1||die.face>n||hits==0||die.x>=2||Math.abs(die.y-R)>.0001)correct=false;
                else{
                    var normal=die.rot.transform(faces[die.face-1].normal(),new Vector3f());
                    if(Math.abs(normal.y-(n==4?-1:1))>.0001)correct=false;
                }
                rolled.add(die.face);
            }
            ok(correct&&rolled.size()==n,"350 throws with wall, bounce, rest, alignment, all outcomes d"+n);
        }
        var set=new HashSet<Integer>();for(int i=1;i<=10;i++)for(int j=1;j<=10;j++)set.add(percent(i,j));
        ok(set.size()==100&&percent(10,10)==100&&percent(5,10)==50&&percent(10,5)==5,"two percentile dice give 1–100");
    }
}
