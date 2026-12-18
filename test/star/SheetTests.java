package star;
import static star.Table.*;
import static star.Verify.ok;
import static star.Verify.fails;
import java.util.*;
import java.nio.file.*;
class SheetTests extends CampaignTest{
 void run()throws Exception{
    ok(ChatRoute.parse("/tp @s 1 2 3",0,true).channel()==-1,"vanilla commands unaffected");
    ok(ChatRoute.parse("/w Bob hello",1,false).channel()==-1,"vanilla whisper unaffected");
    ok(ChatRoute.parse("vanilla",-1,true).channel()==-1,"vanilla chat untouched");
    ok(ChatRoute.parse(" /ic 我走進去  ",1,false).equals(new ChatRoute(0,"我走進去")),"IC override");
    ok(ChatRoute.parse("/ooc 今天幾點結束",0,false).channel()==1,"OOC override");
    ok(ChatRoute.parse("/r 2d6-1",0,false).channel()==2,"formula shortcut");
    ok(ChatRoute.parse("/narrate test",0,false).channel()==-1&&ChatRoute.parse("/narrate test",1,true).channel()==4,"narration restricted");
    ok(!ChatRoute.visible(0,1)&&ChatRoute.visible(0,4)&&ChatRoute.visible(0,3)&&ChatRoute.visible(-1,2),"display filter independent from send mode");
    Actor test=Catalog.hero("伊拉","a");hero=test.id;t.add(test,0,0);
    t.apply(user("dm"),c("sheetLevel",hero,4,"9","",0,0));ok(hero().level==9&&hero().casting==4,"DM edits caster level");
    ok(ChatRoute.actor(see("b"),hero).isEmpty(),"cannot use other PC");
    t.play(user("a"),hero,hero);ok(ChatRoute.actor(see("a"),"").equals(hero),"active role takes precedence");
    hero().hidden=true;ok(ChatRoute.actor(see("a"),hero).isBlank(),"cannot chat while hidden");hero().hidden=false;
    var book=SourceBook.read(Path.of("examples/sky-sample.json"));
    var b=new CharBuilder();b.configure("5 10 15 14 16 12 8");b.mastery[3]=2;
    for(var row:book.rows)b.toggle(row);
    var clone=G.fromJson(G.toJson(b),CharBuilder.class);
    Actor a=clone.build();
    ok(a.level==5&&a.scores[1]==15&&a.casting==3&&a.skills[3]==8,"saved draft keeps original scores and expertise");
    ok(a.actions.stream().filter(f->CharBuilder.section(f).equals("spell")).count()==2,"cantrips and levelled spells categorized");
    ok(a.actions.stream().filter(f->CharBuilder.section(f).equals("feature")).count()==3,"traits categorized");
    t.add(a,2,1);hero=a.id;
    int oldSave=hero().saves[1];
    fails(()->t.apply(user("b"),c("sheetScore",hero,1,"16","",0,0)),"no player stat escalation");
    t.apply(user("dm"),c("sheetScore",hero,1,"16","",0,0));
    ok(hero().skills[3]==9&&hero().saves[1]==oldSave+1&&hero().scores[1]==16,"editing score preserves proficiency offset");
    fails(()->t.apply(user("dm"),c("sheetScore",hero,6,"15","",0,0)),"reject unknown score");
    ok(Storage.parse(G.toJson(t)).actors.get(hero).scores[1]==16,"world round trip");
    var legacy=G.fromJson("{\"name\":\"古卡\"}",Actor.class);legacy.validate();
    ok(legacy.level==0&&legacy.casting==-1&&legacy.scores[0]==0,"old actor does not invent raw scores");
    var custom=new SourceBook();
    custom.parse(com.google.gson.JsonParser.parseString("""
      {"class":[{"name":"海潮","source":"North"}],"classFeature":[{"name":"潮聲","className":"海潮","classSource":"North","level":3},{"name":"迴響","className":"海潮","classSource":"South","level":3},{"name":"波浪","className":"海潮","classSource":"North","level":5}]}
    """).getAsJsonObject());
    ok(custom.find("classFeature","").stream().filter(r->CharBuilder.fits(r,custom.rows.getFirst(),null,3)).count()==1,"class feature gated by edition and level");
    ok(!ChatRoute.visible(1,0)&&ChatRoute.visible(2,2),"OOC hides IC, system visible under rolls");
 }
}
