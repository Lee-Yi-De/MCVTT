package star;
import static star.Table.*;
import static star.Verify.*;

final class ActionFormTests {
    static void run(){
        Action source=new Action();source.name="自訂法術";source.slot=2;source.uses=3;source.left=1;source.perLevel="1d6";
        ActionForm form=new ActionForm(source);
        ok(form.text.get("射程／觸及（呎）").equals("60")&&form.build().range==12,"editor feet round trip");
        form.text.put("射程／觸及（呎）","35");form.text.put("範圍尺寸（呎）","15");
        ok(form.build().range==7&&form.build().size==3,"separate feet fields become exact block distances");
        form.text.put("射程／觸及（呎）","32");fails(form::build,"reject fractional block distance instead of silent rounding");
        ok(source.range==12&&source.left==1&&form.draft.range==12,"invalid editing never changes source or resets charges");
        form.text.put("射程／觸及（呎）","35");form.text.put("命中加值","-4");form.text.put("骰式","2d6+1d4-2");
        ok(form.build().hit==-4&&form.build().dice.equals("2d6+1d4-2"),"independent hit modifier and damage dice");
        form.text.put("次數上限","no");fails(form::build,"finite charges require a valid integer");
        form.unlimited=true;ok(form.build().uses==-1,"unlimited charges ignore dormant finite field");
        form.text.put("每升一環增加","");ok(form.build().perLevel==null,"blank scaling removes optional scaling");
        form.text.put("豁免 DC","51");fails(form::build,"named DC field bounds");form.text.put("豁免 DC","12");
        ok(form.unchanged(source),"draft changes do not invalidate original item comparison");
        source.left=0;ok(!form.unchanged(source),"concurrent item use invalidates editor save");
        source.left=1;source.note="DM 更改";ok(!form.unchanged(source),"concurrent DM item edit cannot be overwritten");
        ok(!form.unchanged(null),"deleted action cannot be edited");
        form.level(0);
        ok("spell".equals(CharBuilder.section(form.build())),"legacy spell stays in its tab after conversion to a cantrip");
        customSpells();
    }
    private static void customSpells(){
        CampaignTest campaign=new CampaignTest();
        var player=campaign.user("a");
        campaign.t.apply(player,campaign.c("hero","",0,"光羽","",0,0));
        campaign.hero=campaign.t.actors.firstEntry().getKey();
        Actor actor=campaign.hero();
        Action source=new Action();source.name="霜箭";source.section="spell";source.dice="2d6+3";
        ActionForm form=new ActionForm(source);
        form.text.put("每升一環增加","1d6");
        for(int level=0;level<=9;level++){
            form.level(level);
            Action f=form.build();
            ok(form.spell()&&f.slot==level&&f.preparable()==(level>0),"explicit spell level "+level);
            ok(level>0&&level<9?"1d6".equals(f.perLevel):f.perLevel==null,"apply only relevant increment "+level);
            ok(!form.levelLabel(level,actor).isBlank()&&form.costHint(actor).contains(level==0?"戲法":"可先儲存"),"no slot hint "+level);
            campaign.t.apply(player,campaign.c("custom",actor.id,-1,G.toJson(f),"",0,0));
            Action saved=campaign.hero().actions.get(level);
            ok(saved.slot==level&&saved.section.equals("spell")&&Casting.ready(campaign.hero(),saved)==(level==0),"save without slots, enforce cost on use "+level);
        }
        fails(()->form.level(-1),"reject negative level");fails(()->form.level(10),"reject level above nine");
        ok(form.draft.slot==9&&source.slot==0,"invalid levels leave original and draft unchanged");
        form.level(3);actor=campaign.hero();actor.slots[5]=actor.cap[5]=2;
        ok(form.costHint(actor).contains("可用 5 環")&&Casting.dice(form.build(),5).equals("4d6+3"),"higher slots usable and increment preserved across level changes");
        form.text.put("每升一環增加","1d6+3");fails(form::build,"reject complex increment");
        form.text.put("每升一環增加","1d6");form.draft.trigger=1;form.text.put("效果回合數","2");
        form.draft.kind=5;form.text.put("備註","[召喚]");form.text.put("骰式","");
        Action story=form.build();
        ok(story.dice.equals("0")&&story.note.equals("[召喚]")&&story.slot==3&&story.perLevel==null&&story.trigger==0,"narrative retains level and note without dice or automatic state");
        form.draft.kind=3;fails(form::build,"numeric effects restore validation");
        form.text.put("骰式","1d8");ok(form.build().trigger==0,"healing ignores dormant state");
        form.draft.kind=0;
        ok(form.build().trigger==1&&form.build().duration==2&&form.build().perLevel.equals("1d6"),"restore state, duration and increment after switching effects");
        Action spent=new Action();spent.uses=0;spent.left=0;
        ok(new ActionForm(spent).build().uses==0,"editing zero charges cannot create a charge");
    }
}
