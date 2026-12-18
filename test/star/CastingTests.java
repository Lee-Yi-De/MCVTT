package star;
import java.nio.file.*;
import java.util.*;
import com.google.gson.*;
import static star.Table.*;
import static star.Verify.ok;
import static star.Verify.fails;

class CastingTests extends CampaignTest {
    public static void main(String[] args)throws Exception{new CastingTests().run();}
    Action spell(){return hero().actions.get(0);}
    void cast(String slot){t.apply(user("a"),c("use",hero,0,"",slot,0,0));}
    static Action synthetic(String tag)throws Exception{
        var b=SourceBook.read(Path.of("examples/sky-sample.json"));
        var row=b.find("spell","2環").getFirst();
        var x=new JsonArray();x.add(tag);row.json().add("entriesHigherLevel",x);
        return CharBuilder.action(row,3,3,5);
    }
    void run()throws Exception{
        var f=synthetic("{@scaledamage 4d6|2-9|1d6}");
        ok("1d6".equals(f.perLevel)&&Casting.dice(f,5).equals("7d6"),"book scaling without changing source formula");
        ok(synthetic("{@scaledamage 5d6|2-9|1d6}").perLevel==null,"base mismatch never guessed");
        ok(synthetic("{@scaledamage 4d6|1-9|1d6}").perLevel==null,"slot mismatch never guessed");
        ok(synthetic("{@scaledamage 4d6|2,4,6,8|1d6}").perLevel==null,"nonlinear progression stays manual");
        ok(synthetic("{@scaledamage 4d6|2-9|1d6} {@scaledamage 4d6|2-9|1d6}").perLevel==null,"multiple progressions stay manual");
        var h=Catalog.act("月輝",3,0,12,1,"2d8+3",5,1,-1);
        JsonObject obj=new JsonObject();obj.addProperty("entriesHigherLevel","{@scaledice 2d8|1-9|2d8}");
        Casting.infer(h,obj);
        ok("6d8+3".equals(Casting.dice(h,3)),"healing modifier applied only once");
        h.dice="2d8-2";ok("4d8-2".equals(Casting.dice(h,2)),"negative healing modifier preserved");
        h.dice="1d6+1d4";ok("(1d6+1d4)+2d8".equals(Casting.dice(h,2)),"custom formula precedence preserved");
        h.kind=0;ok(Formula.parse(Casting.dice(h,2),true).root().min()==8,"critical doubles extra dice");
        h.perLevel="10d8";fails(h::validate,"oversized critical rejected before assignment");
        var actor=Catalog.hero("雪莉","a");actor.actions.clear();
        f.shape=1;f.range=30;f.size=2;f.uses=2;actor.actions.add(f);
        actor.cap[5]=1;
        t.apply(user("a"),c("submit","",0,G.toJson(actor),"",-6,0));
        var ticket=t.inbox.get("a").key();
        ok(see("b").inbox.isEmpty()&&see("dm").inbox.getFirst().sheet().actions.getFirst().perLevel.equals("1d6"),"only GM and owner see submitted scaling");
        t.apply(user("dm"),c("approve","",0,"",ticket,-6,0));
        hero=t.actors.firstEntry().getKey();
        Actor target=Catalog.hero("守衛","b");t.add(target,0,0);
        var second=Catalog.hero("守衛二","c");t.add(second,0,1);
        ok(hero().owner.equals("a")&&spell().left==2,"submitted spell survives approval");
        fails(()->t.apply(user("a"),c("slotEdit",hero,2,"4 4","",0,0)),"no player slot refill");
        fails(()->t.apply(user("dm"),c("slotEdit",hero,2,"3 2","",0,0)),"cannot refill above capacity");
        t.apply(user("dm"),c("slotEdit",hero,2,"0 3","",0,0));
        ok(hero().slots[2]==0&&hero().slots[3]==2&&hero().slots[5]==1,"ring correction preserves other resources");
        ok(Casting.ready(hero(),spell())&&Casting.first(hero(),spell())==3,"spent base spell remains available");
        ok(Casting.cycle(hero(),spell(),3,1)==5&&Casting.cycle(hero(),spell(),3,-1)==5&&Casting.cycle(hero(),spell(),5,1)==3,"selector skips empty rings in both directions");
        for(String k:List.of("","0","1","2","4","10","-1","3+4","3.0","abc"))
            fails(()->cast(k),"reject invalid or spent slot ["+k+"]");
        ok(hero().slots[5]==1&&spell().left==2&&t.pending==null,"rejections consume nothing");
        var free=Catalog.act("戲法",0,0,10,1,"1d6",1,0,-1);
        fails(()->Casting.parse(free,"1"),"cannot raise a cantrip");
        dm("review");
        var cache=new Delta.Cache();
        var v=G.fromJson(cache.packet(see("b"),List.of(),true).substring(1),View.class);
        cast("5");
        var delta=cache.packet(see("b"),t.fresh,false);
        var projected=Delta.merge(v,G.fromJson(delta.substring(1),Delta.Patch.class));
        ok(projected.ask.spell().contains("5環")&&projected.pending==null,"target sees level, never GM outcomes");
        ok(t.pending.shared.contains("7d6")&&t.pending.outcomes.size()==2&&t.pending.waiting(),"all targets share scaled damage");
        ok(t.pending.outcomes.get(0).amount==t.pending.outcomes.get(1).amount,"same pending roll for each save");
        ok(hero().slots[5]==1&&spell().left==2,"no payment while waiting");
        fails(()->dm("commit"),"cannot commit before saves");
        fails(()->t.apply(user("dm"),c("slotEdit",hero,5,"0 1","",0,0)),"no slot mutation during saves");
        String token=t.pending.token;
        var one=c("saveAnswer",target.id,0,"",token,0,0);
        var two=c("saveAnswer",second.id,0,"",token,0,0);
        t.apply(user("b"),one);
        Table restored=Storage.parse(G.toJson(t));
        ok(restored.pending.castSlot==5&&restored.pending.shared.equals(t.pending.shared),"restart keeps selected ring and already rolled effects");
        var broken=G.toJsonTree(t).getAsJsonObject();broken.getAsJsonObject("pending").addProperty("castSlot",1);
        fails(()->Storage.parse(broken.toString()),"malformed saved payment blocked");
        t=restored;t.apply(user("c"),two);
        ok(!t.pending.waiting()&&hero().slots[5]==1,"second concurrent save leads to unpaid review");
        dm("commit");
        ok(hero().slots[5]==0&&hero().slots[3]==2&&hero().slots[2]==0&&spell().left==1&&spell().dice.equals("4d6"),"one ring and one use spent, base unchanged");
        ok(t.fresh.stream().anyMatch(e->e.body().contains("5環剩 0")),"log records actual payment");
        fails(()->dm("commit"),"duplicate commit blocked");
        dm("undo");ok(hero().slots[5]==1&&hero().slots[2]==0&&spell().left==2&&t.pending==null,"undo after restart refunds correct slot");
        cast("3");dm("reject");
        ok(hero().slots[3]==2&&hero().slots[5]==1&&spell().left==2&&t.pending==null,"cancel before saving refunds everything");
        fails(()->t.apply(user("b"),c("spellStep",hero,0,"2d4",spell().name,0,0)),"GM only edits upcast formula");
        fails(()->t.apply(user("dm"),c("spellStep",hero,0,"1d8","過期",0,0)),"stale action name blocked");
        fails(()->t.apply(user("dm"),c("spellStep",hero,0,"3d6+1",spell().name,0,0)),"invalid progression blocked");
        ok(spell().perLevel.equals("1d6"),"bad edit restores previous formula");
        spell().left=1;
        t.apply(user("dm"),c("spellStep",hero,0,"0",spell().name,0,0));
        cast("3");ok(t.pending.shared.contains("4d6")&&t.pending.heading.contains("另判"),"legacy manual fallback shows explicit warning");
        dm("reject");
        t.apply(user("dm"),c("spellStep",hero,0,"2D6",spell().name,0,0));
        ok(Casting.dice(spell(),3).equals("6d6")&&spell().left==1,"GM adds scaling to existing spell without recharge");
        dm("autoSave");dm("review");cast("3");
        ok(hero().slots[3]==1&&spell().left==0&&!Casting.ready(hero(),spell()),"limited uses still block casting with spare slots");
        dm("undo");
        dm("review");cast("3");
        var old=G.toJsonTree(t).getAsJsonObject();old.addProperty("schema",3);old.getAsJsonObject("pending").remove("castSlot");
        var actions=old.getAsJsonObject("actors").getAsJsonObject(hero).getAsJsonArray("actions");
        actions.get(0).getAsJsonObject().remove("perLevel");
        actions.get(0).getAsJsonObject().addProperty("slot",3);
        var dir=Files.createTempDirectory("mcvtt-schema3");
        try{
            Files.writeString(dir.resolve("campaign.json"),old.toString());
            t=Storage.load(dir);
            ok(t.schema==10&&t.pending.castSlot==3&&spell().perLevel==null,"schema 3 pending resumes at original ring");
            ok(Files.readString(dir.resolve("campaign-schema3.original.json")).equals(old.toString()),"legacy world file byte-for-byte preserved");
            dm("commit");Storage.save(dir,t);t=Storage.load(dir);
            ok(hero().slots[3]==1&&hero().slots[2]==0,"migrated payment persists on reload");
        }finally{
            try(var files=Files.list(dir)){for(var p:files.toList())Files.delete(p);}
            Files.delete(dir);
        }
    }
}
