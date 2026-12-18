package star;
import java.util.*;
import static star.Table.*;
import static star.Verify.*;

final class FormulaTests extends CampaignTest {
    static class Fixed extends Random {
        final int[] faces;int count;
        Fixed(int... values){faces=values;}
        public int nextInt(int bound){
            int x=faces[count++];
            if(x<1||x>bound)throw new AssertionError("invalid die face");
            return x-1;
        }
    }
    static int eval(String expr,int... rolls){return Formula.parse(expr,false).run(new Fixed(rolls)).total();}
    void run(){
        var preview=Formula.parse("1d20 + 5 + d4 - 2",false);
        ok(preview.root().min()==5&&preview.root().max()==27&&preview.count()==2,"preview bounds for mixed dice");
        Roll r=preview.run(new Fixed(4,3));
        ok(r.total()==10&&r.desc().contains("1d20[4]")&&r.desc().contains("1d4[3]"),"each group logged separately");
        ok(eval("2d6+3-d4-1",6,2,3)==7,"subtract a die and a flat adjustment");
        ok(eval("10-3-2")==5&&eval("16/4/2")==2,"left associativity");
        ok(eval("1+2*3")==7&&eval("(1+2)*3")==9,"precedence and parentheses");
        ok(eval("-7/2")==-4&&eval("9/-2")==-5&&eval("-3*-2")==6,"floor division and unary negatives");
        ok(eval("（２Ｄ６＋２）×３÷２−１",3,4)==12,"full-width symbols and numbers");
        ok(eval("2d20kh1+4",3,19)==23&&eval("2D20KL1+4",19,3)==7,"advantage and disadvantage");
        ok(eval("4d6kh3",6,5,2,6)==17&&eval("4d6kl2",6,5,2,6)==7,"multiple kept dice and ties");
        ok(eval("-(d4+3)+d8",1,7)==3&&eval("10/(d4+1)",2)==3,"unary group and positive random divisor");
        ok(Formula.parse("1d8+1d4+3",true).run(new Fixed(8,1,4,2)).total()==18,"crit rolls each pool twice, constant once");
        ok(Formula.parse("2d6kh1+5",true).run(new Fixed(6,5,4,3)).total()==15,"crit keeps independently per copy");
        ok(Formula.parse("40d100+999",true).root().max()==8999,"compatible with previous maximum");
        ok(Formula.parse("20d4+20d6",false).count()==40,"40 dice allowed across pools");
        for(String bad:List.of("","d","d0","1d1","0d6","d101","40d6+d4","1d6+","1 2","1d6d4","2(d6)","()","3+()","(d6","d4)","8/0","8/(d6-3)","8/(d4*0)","2d6kh0","2d6kl3","d6k","1d6+*2","3.4","d6;2","x","d6\n+1","d6\u0000","999999*999999","1000001","1000000+d4","(".repeat(9)+"d6"+")".repeat(9),"1".repeat(129)))
            fails(()->Formula.parse(bad,false),"reject invalid formula #"+(++invalid));
        fails(()->Formula.action("d4*200000",true),"guard critical interval during action save");
        Random random=new Random(5421);
        for(String expr:List.of("d6-3*d10+(d8-4)*(-d4)","(2d6-9)/(d8-10)","-2d20kh1*d8+1","4d6kl3/(-d6)")){
            var plan=Formula.parse(expr,false);
            for(int i=0;i<500;i++){
                int v=plan.run(random).total();
                if(v<plan.root().min()||v>plan.root().max())throw new AssertionError(expr);
            }
        }
        ok(true,"2000 evaluated rolls respect preview intervals");
        t.apply(user("a"),c("roll","",0,"d20+d4-2","3",0,0));
        ok(see("dm").log.size()==1&&see("a").log.isEmpty()&&see("b").log.isEmpty(),"blind formula visible to GM alone");
        t.apply(user("a"),c("roll","",0,"d8+4-2","1",0,0));
        ok(see("a").log.size()==1&&see("dm").log.size()==1&&see("b").log.isEmpty(),"self formula stays private");
        fails(()->t.apply(user("b"),c("roll","",0,"1/(d6-4)","0",0,0)),"server rejects possible zero");
        ok(t.log.size()==2&&t.fresh.isEmpty(),"invalid formula adds no log");
        Actor actor=Catalog.hero("mage","a");t.add(actor,0,0);hero=actor.id;
        Action potion=Catalog.act("warmth",3,5,0,1,"(d4+d6)*0+7",5,0,1);
        t.apply(user("dm"),c("give",hero,0,G.toJson(potion),"",0,0));
        hero().hp=10;t=Storage.parse(G.toJson(t));
        t.apply(user("a"),c("use",hero,hero().actions.size()-1,"","",0,0));
        ok(hero().hp==17&&hero().actions.getLast().left==0,"formula item saves, reloads and consumes one use");
        int prev=hero().actions.size();potion.dice="1d8/0";
        fails(()->t.apply(user("dm"),c("give",hero,0,G.toJson(potion),"",0,0)),"reject invalid formula item");
        ok(hero().actions.size()==prev&&hero().hp==17,"failed item import leaves character intact");
    }
    int invalid;
}
