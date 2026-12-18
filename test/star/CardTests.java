package star;
import java.nio.file.*;
import java.util.*;
import static star.Table.*;
import static star.Verify.ok;import static star.Verify.fails;
import static star.Artwork.*;

final class CardTests extends CampaignTest {
    void runAll() throws Exception {
        var dm=user("dm");var a=user("a");var b=user("b");var other=user("c");
        dm("demo");hero=t.actors.firstEntry().getKey();
        t.apply(dm,c("owner",hero,0,"","a",0,0));
        String key=t.bindable(a,hero);
        ok(key.equals(hero),"actor link references the same character");
        fails(()->t.bindable(b,key),"cannot bind another user's sheet");
        ok(cardDefault(see("a"),"","").id.equals(hero),"blank role card selects owned character");
        ok(cardDefault(see("b"),"","")==null,"blank card cannot control an unrelated character");
        hero().bio="DM NOTE";t.apply(a,c("cardName",hero,0,"新名字","",0,0));
        t.apply(a,c("cardIntro",hero,0,"公開背景","",0,0));
        Actor guest=cardDefault(see("b"),key,"");
        ok(guest.name.equals("新名字")&&guest.intro.equals("公開背景")&&guest.bio.isEmpty()&&guest.actions.isEmpty(),"copy shows live intro without private biography");
        fails(()->t.apply(b,c("cardIntro",hero,0,"overwrite","",0,0)),"borrower cannot overwrite intro");
        fails(()->t.apply(b,c("cardName",hero,0,"overwrite","",0,0)),"borrower cannot rename");
        fails(()->t.apply(a,c("cardName",hero,0,"x".repeat(25),"",0,0)),"card name bounded");
        t.apply(a,c("cardShare",hero,0,"","",0,0));
        ok(t.log.getLast().channel()==0&&t.log.getLast().body().contains("公開背景"),"share intro in character");
        t.apply(b,c("cardAsk",key,0,"","",0,0));
        ok(see("b").get(key).requester.equals("b")&&see("a").get(key).requester.equals("b")&&see("c").get(key).requester.isEmpty(),"filtered transfer request");
        fails(()->t.apply(other,c("cardAsk",key,0,"","",0,0)),"cannot overwrite a pending request");
        fails(()->t.apply(b,c("cardAccept",key,0,"","b",0,0)),"no self approval");
        fails(()->t.apply(a,c("cardAccept",key,0,"","c",0,0)),"reject switched applicant");
        t.apply(b,c("cardWithdraw",key,0,"","",0,0));ok(hero().requester.isEmpty(),"applicant withdraw");
        t.apply(b,c("cardAsk",key,0,"","",0,0));t.apply(dm,c("cardDecline",key,0,"","b",0,0));
        ok(hero().owner.equals("a")&&hero().requester.isEmpty(),"DM decline");
        t.apply(b,c("cardAsk",key,0,"","",0,0));t.apply(a,c("cardAccept",key,0,"","b",0,0));
        ok(!see("a").can(see("a").get(hero))&&see("b").can(see("b").get(hero)),"handoff rotates control");
        fails(()->t.apply(a,c("cardName",hero,0,"old owner","",0,0)),"former owner locked out");
        fails(()->t.apply(b,c("cardFork",hero,0,"fork","",0,0)),"fork requires GM");
        hero().actions.get(5).left=1;hero().slots[3]=0;
        t.apply(dm,c("cardFork",key,0,"獨立角色","",0,0));
        Actor copy=t.actors.lastEntry().getValue();
        ok(!copy.id.equals(key)&&copy.owner.isEmpty()&&copy.slots[3]==0&&copy.actions.get(5).left==1,"independent copy keeps limited resources");
        copy.actions.get(5).left=0;ok(hero().actions.get(5).left==1,"independent deep copy");
        dm("hide");ok(cardDefault(see("b"),key,"")==null,"hidden card does not fall through to someone else");
        fails(()->t.bindable(b,key),"no binding while hidden");dm("undo");
        t.cardRecipients.add("a");t=Storage.parse(G.toJson(t));ok(t.cardRecipients.contains("a")&&hero().owner.equals("b"),"card issued flag and transfer survive restart");
        var pixels=new int[256];Arrays.fill(pixels,0xff7a5c13);for(int i=0;i<16;i++)pixels[i*16+8]=0;
        fill(pixels,0,0xff001122);
        ok(pixels[247]==0xff001122&&pixels[249]==0xff7a5c13&&pixels[248]==0,"4-neighbor flood respects edge and transparent border");
        ok(Arrays.equals(pixels,decode(encode(pixels))),"icon RGBA round trip");
        pixels[0]=123;fails(()->decode(encode(pixels)),"reject ambiguous alpha");fails(()->decode("bad"),"reject malformed icon");
        byte[] bytes=new byte[LEN];new Random(13).nextBytes(bytes);String encoded=Base64.getEncoder().encodeToString(bytes);
        var up=new Upload();String first=encoded.substring(0,CHUNK);
        fails(()->up.append(key,1,1,first,""),"portrait cannot start with second chunk");
        up.append(key,0,1,first,"");fails(()->up.append("unrelated",1,1,first,""),"prevent cross-actor chunk mix");
        fails(()->up.append(key,1,1,first,"changed"),"cancel outdated portrait");
        fails(()->up.append(key,1,1,"truncated",""),"reject truncated portrait");
        byte[] out=null;
        for(int j=0;j<COUNT;j++)out=up.append(key,j,1,encoded.substring(j*CHUNK,(j+1)*CHUNK),"");
        ok(Arrays.equals(out,bytes),"chunk round trip with random pixels");
        Path dir=Files.createTempDirectory("startable-art");
        try{
            String hash=save(dir,bytes);ok(hash.equals(save(dir,bytes))&&Arrays.equals(read(dir,hash),bytes),"portrait cache and dedup");
            fails(()->t.apply(a,c("portraitPut",key,0,hash,"",0,0)),"no portrait changes by former owner");
            t.apply(b,c("portraitPut",key,1,hash,"",0,0));ok(see("c").get(key).portrait.equals(hash)&&hero().layout==1,"publish right-side portrait");
            t.apply(b,c("portraitSide",key,2,"","",0,0));ok(hero().layout==2,"layout without reupload");
            t.apply(b,c("portraitClear",key,0,"","",0,0));ok(hero().portrait.isEmpty(),"portrait removal");
            dm("undo");ok(hero().portrait.equals(hash),"restore portrait");
            dm("hide");ok(!G.toJson(see("c")).contains(hash),"hidden portrait ID not sent");
            ok(!valid("../foo")&&!valid("x".repeat(64)),"strict portrait digest");
        }finally{try(var walk=Files.walk(dir)){for(var p:walk.sorted(Comparator.reverseOrder()).toList())Files.delete(p);}}
    }
}
