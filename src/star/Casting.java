package star;

import static star.Table.*;
import java.util.regex.*;
import com.google.gson.JsonObject;

/** Shared slot selection and dice preview. Only the slot number crosses the wire. */
final class Casting {
    private Casting(){}
    private static final Pattern DIE=Pattern.compile("([1-9][0-9]?)d([1-9][0-9]{0,2})");
    private static final Pattern SIMPLE=Pattern.compile("([1-9][0-9]?)d([1-9][0-9]{0,2})([+-][0-9]+)?");
    private static final Pattern TAG=Pattern.compile("\\{@scale(damage|dice) ([1-9][0-9]?d[1-9][0-9]{0,2})\\|([1-8])-9\\|([1-9][0-9]?d[1-9][0-9]{0,2})\\}");
    static void infer(Action f, JsonObject spell){
        if(f.slot<=0||f.slot>=9||f.kind==5||!spell.has("entriesHigherLevel"))return;
        String data=spell.get("entriesHigherLevel").toString();
        if(data.length()>12000)return;
        Matcher tag=TAG.matcher(data);
        if(!tag.find()||data.indexOf("{@scale")!=data.lastIndexOf("{@scale"))return;
        if((f.kind==3)!=tag.group(1).equals("dice")||f.slot!=Integer.parseInt(tag.group(3)))return;
        Matcher base=SIMPLE.matcher(f.dice);
        if(!base.matches()||!tag.group(2).equals(base.group(1)+"d"+base.group(2)))return;
        f.perLevel=tag.group(4);
        try{validate(f);}catch(IllegalArgumentException invalid){f.perLevel=null;}
    }
    static void validate(Action f){
        if(f.perLevel==null)return;
        check(f.slot>0&&f.slot<9&&f.kind!=5&&DIE.matcher(f.perLevel).matches(),"升環增量請填 1d6 等骰式，僅限 1–8 環數值法術");
        Formula.action(dice(f,9),f.kind==0);
    }
    static int parse(Action f,String arg){
        if(arg.isEmpty())return f.slot;
        check(arg.length()==1&&arg.charAt(0)>='1'&&arg.charAt(0)<='9',"施法環級錯誤");
        int level=arg.charAt(0)-'0';
        check(f.slot>0&&level>=f.slot,"不可降環或為無環位動作指定環級");
        return level;
    }
    static int first(Actor a,Action f){
        if(f.slot>0)for(int i=f.slot;i<=9;i++)if(a.slots[i]>0)return i;
        return f.slot;
    }
    static boolean ready(Actor a,Action f){
        return !f.unprepared()&&f.left!=0&&(f.slot==0||a.slots[first(a,f)]>0);
    }
    static int cycle(Actor a,Action f,int level,int step){
        if(f.slot==0)return 0;
        int count=10-f.slot;
        for(int i=1;i<=count;i++){
            int k=f.slot+Math.floorMod(level-f.slot+i*step,count);
            if(a.slots[k]>0)return k;
        }
        return level;
    }
    static String dice(Action f,int level){
        if(level==f.slot||f.perLevel==null)return f.dice;
        Matcher die=DIE.matcher(f.perLevel);check(die.matches(),"無效升環骰式");
        int count=(level-f.slot)*Integer.parseInt(die.group(1));
        Matcher base=SIMPLE.matcher(f.dice);
        if(base.matches()&&base.group(2).equals(die.group(2)))
            return (count+Integer.parseInt(base.group(1)))+"d"+die.group(2)+(base.group(3)==null?"":base.group(3));
        return "("+f.dice+")+"+count+"d"+die.group(2);
    }
    static String suffix(Action f,int level){
        return level<=f.slot?"":" ↑"+level+"環"+(f.perLevel==null?"（升環效果另判）":"");
    }
}
