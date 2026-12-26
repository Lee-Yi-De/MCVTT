package star;

import com.google.gson.*;
import java.util.*;
import java.util.regex.*;
import static star.Table.*;
import static star.Catalog.*;
import static star.SourceBook.*;
import static java.lang.Math.*;

/** Player-selected source rows, with conservative automation for simple effects. */
final class CharBuilder {
    static final List<String> SKILL=List.of("athletics","acrobatics","sleight of hand","stealth","arcana","history","investigation","nature","religion","animal handling","insight","medicine","perception","survival","deception","intimidation","performance","persuasion");
    static final List<String> SAVE=List.of("strength","dexterity","constitution","intelligence","wisdom","charisma");
    static final Pattern TAG=Pattern.compile("\\{@(\\w+) ([^{}]*)}");
    static final Pattern DAMAGE=Pattern.compile("\\{@damage (\\d+d\\d+(?:\\s*[+-]\\s*\\d+)?)(?:\\|[^}]*)?}");
    static final Pattern HEAL=Pattern.compile("\\{@dice (\\d+d\\d+)}");
    static final Pattern RADIUS=Pattern.compile("(\\d+)[- ]foot[- ]radius",Pattern.CASE_INSENSITIVE);
    static String flatten(JsonElement e){
        StringBuilder b=new StringBuilder();flatten(e,b,0);
        String t=b.toString().replaceAll("[\\p{Cntrl}§\\u202a-\\u202e]+"," ").replaceAll(" +"," ").strip();
        for(int i=0;i<3;i++)t=TAG.matcher(t).replaceAll(m->{
            String[] a=m.group(2).split("\\|",-1);
            return Matcher.quoteReplacement(a.length>2&&!a[2].isBlank()?a[2]:a[0]);
        });
        return t;
    }
    static void flatten(JsonElement e,StringBuilder b,int depth){
        if(e==null||depth>20||b.length()>6000)return;
        if(e.isJsonPrimitive())b.append(shortText(e.getAsString(),6000)).append(' ');
        if(e.isJsonArray())for(var item:e.getAsJsonArray())flatten(item,b,depth+1);
        if(e.isJsonObject())for(String k:List.of("name","entry","entries","items","rows","text"))flatten(e.getAsJsonObject().get(k),b,depth+1);
    }
    static String detail(Row r){
        var o=r.json();var t=flatten(o.get("entries"));
        if(o.has("entriesHigherLevel"))t+="  "+flatten(o.get("entriesHigherLevel"));
        if(t.isBlank())t=switch(r.kind()){
            case "class" -> "生命骰 d"+num(o,"hd.faces",0)+" · 豁免 "+flatten(o.get("proficiency"))+" · 施法 "+str(o,"spellcastingAbility","—")+" · 特性請從職業特性選取";
            case "subclass" -> "選擇後可搜尋 "+str(o,"shortName",r.name())+" 加入子職特性";
            default -> str(o,"rarity","")+" "+str(o,"type","")+" "+str(o,"dmg1","")+" "+str(o,"dmgType","")+" "+str(o,"ac","");
        };
        return t.isBlank()?"此項只有索引，請由主持人核對。":shortText(t,6000);
    }
    static Action action(Row r,int mod,int pb,int level){
        var o=r.json();String title=shortText(r.name(),32);
        Action f=act(title,5,5,0,1,"1d4",0,0,-1);
        f.section=switch(r.kind()){case "spell"->"spell";case "item","baseitem"->"gear";default->"feature";};
        f.note=shortText("["+TYPES5.get(r.kind())+" "+r.source()+"] "+detail(r),180);
        if(!r.kind().equals("spell")){f.cost=3;return f;}
        int slot=num(o,"level",-1);
        if(slot<0||slot>9)return f;
        f.slot=slot;f.focus="true".equals(str(o,"duration.0.concentration",""));
        String unit=str(o,"time.0.unit","");
        f.cost=switch(unit){case "bonus"->1;case "reaction"->2;default->0;};
        if(!Set.of("action","bonus","reaction").contains(unit)||num(o,"time.0.number",1)!=1)return f;
        String shape=str(o,"range.type",""),dist=str(o,"range.distance.type","");
        int feet=dist.equals("touch")?5:dist.equals("feet")?num(o,"range.distance.amount",-1):-1;
        if(feet<5||feet>500||feet%5!=0)return f;
        int size=1,range=feet/5,form=0;
        String tags=str(o,"areaTags.0","");
        String raw=String.valueOf(o.get("entries"));
        if(raw.length()>30000)return f;
        if(shape.equals("cone")||shape.equals("line")){
            if(shape.equals("line")&&!raw.toLowerCase(Locale.ROOT).matches(".*\\b5[- ](?:foot|feet)[- ]wide.*"))return f;
            form=shape.equals("cone")?2:3;size=range;range=0;
        }else if(!shape.equals("point"))return f;
        else if(tags.equals("S")&&exactlyOne(o.get("areaTags"))){
            var rad=RADIUS.matcher(raw);if(!rad.find()||rad.group(1).length()>3)return f;
            int n=Integer.parseInt(rad.group(1));if(n%5!=0)return f;
            size=n/5;form=1;
        }else if(!tags.equals("ST")||!exactlyOne(o.get("areaTags")))return f;
        // One initial roll only. The advantage rider still needs DM adjudication.
        boolean bolt=r.name().equals("Guiding Bolt")&&Set.of("PHB","XPHB").contains(r.book())
                &&form==0&&!f.focus&&str(o,"duration.0.type","").equals("timed")
                &&str(o,"duration.0.duration.type","").equals("round")&&num(o,"duration.0.duration.amount",0)==1;
        if(size<1||size>30||!bolt&&!"instant".equals(str(o,"duration.0.type","")))return f;
        String low=raw.toLowerCase(Locale.ROOT);
        boolean heals=Set.of("Cure Wounds","Healing Word").contains(r.name())&&low.contains("spellcasting ability modifier")&&!o.has("damageInflict");
        Matcher dice=(heals?HEAL:DAMAGE).matcher(raw);if(!dice.find())return f;
        String formula=dice.group(1).replaceAll("\\s+","");
        if(dice.find()&&!(slot==0&&Set.of("Fire Bolt","Ray of Frost","Chill Touch","Shocking Grasp","Eldritch Blast").contains(r.name())))return f;
        int type=heals?5:dmg.indexOf(str(o,"damageInflict.0",""));
        if(type<0||!heals&&!exactlyOne(o.get("damageInflict")))return f;
        int kind,save=0;
        if(heals){kind=3;formula+=sign(mod);}
        else if(exactlyOne(o.get("spellAttack"))&&form==0&&!o.has("savingThrow")&&!r.name().equals("Eldritch Blast")){
            kind=0;
        }else if(exactlyOne(o.get("savingThrow"))&&!o.has("spellAttack")){
            save=SAVE.indexOf(str(o,"savingThrow.0",""));if(save<0)return f;
            if(low.contains("half as much")||low.contains("half damage"))kind=1;
            else if(low.contains("on a failed save")||low.contains("or take ")||low.contains("or takes "))kind=2;
            else return f;
        }else return f;
        if(slot==0&&level>=5){
            if(!formula.matches("1d[0-9]+")||!Set.of("Fire Bolt","Ray of Frost","Chill Touch","Shocking Grasp","Sacred Flame","Mind Sliver","Poison Spray").contains(r.name()))return f;
            formula=(level>=17?4:level>=11?3:2)+formula.substring(1);
        }
        var a=act(title,kind,form,range,size,formula,type,slot,-1);
        a.section="spell";a.save=save;a.dc=8+pb+mod;a.hit=pb+mod;a.cost=f.cost;a.focus=f.focus;
        a.note=shortText((bolt?"僅首段，後續優勢另判 ":"僅首段，附效另判 ")+f.note,186);
        Casting.infer(a,o);
        try{a.validate();return a;}catch(IllegalArgumentException ex){return f;}
    }
    static final Pattern ATTACK=Pattern.compile("\\{@atk(?:r)? (mw|rw|m|r)}.*?\\{@hit ([+-]?[0-9]+)}.*?(?:reach|range) ([0-9]+)(?:/[0-9]+)? (?:ft\\.|feet).*?\\{@damage ([0-9]+d[0-9]+(?: *[+-] *[0-9]+)?)}\\)? +([a-z]+) damage",Pattern.CASE_INSENSITIVE);
    static void simpleAttack(Action f,String raw){
        if(raw.length()>3000||raw.indexOf("{@damage")!=raw.lastIndexOf("{@damage")||raw.contains("{@dc ")||raw.contains("{@condition"))return;
        var m=ATTACK.matcher(raw);
        if(!m.find())return;
        try{
            int type=dmg.indexOf(m.group(5).toLowerCase(Locale.ROOT)),range=n(m.group(3),5,500),hit=n(m.group(2),-50,50);
            if(type<0||range%5!=0)return;
            String dice=Formula.action(m.group(4).replace(" ",""),true);
            f.strike=m.group(1).toLowerCase(Locale.ROOT).startsWith("m")?1:2;
            f.kind=f.shape=0;f.hit=hit;f.type=type;f.range=range/5;f.dice=dice;f.note="僅基礎命中與傷害 · "+f.note;
        }catch(IllegalArgumentException invalid){/* unsupported fields stay narrative */}
    }
    static Actor monster(Row r){
        var a=foundry(r.json(),true);var o=r.json();
        for(int i=0;i<18;i++)a.skills[i]=num(o,"skill."+SKILL.get(i),a.skills[i]);
        for(String k:List.of("resist","immune","vulnerable")){
            var v=o.get(k);if(v==null||!v.isJsonArray())continue;
            for(var e:v.getAsJsonArray())if(e.isJsonPrimitive()){
                int i=dmg.indexOf(e.getAsString());if(i>=0)(k.equals("resist")?a.res:k.equals("immune")?a.immune:a.weak).add(Table.TYPES[i]);
            }
        }
        a.actions.clear();
        for(String key:List.of("action","bonus","reaction","trait","legendary")){
            if(!o.has(key)||!o.get(key).isJsonArray())continue;
            for(var e:o.getAsJsonArray(key)){
                if(!e.isJsonObject()||a.actions.size()>=64)continue;
                var f=act(shortText(str(e,"name",key),32),5,5,0,1,"1d4",0,0,-1);
                f.cost=switch(key){case "bonus"->1;case "reaction"->2;case "action"->0;default->3;};
                f.note=shortText("["+key+"] "+flatten(path(e,"entries")),150);
                if(key.equals("action")&&e.getAsJsonObject().has("entries"))simpleAttack(f,e.getAsJsonObject().get("entries").toString());
                a.actions.add(f);
            }
        }
        a.validate();return a;
    }
    String name="";
    int level=1,casting=-1;
    int[] mastery=new int[18];
    static boolean fits(Row r,Row cl,Row sub,int level){
        if(!Set.of("subclass","classFeature","subclassFeature").contains(r.kind()))return true;
        var o=r.json();
        if(num(o,"level",0)>level)return false;
        if(cl!=null&&(!cl.name().equalsIgnoreCase(str(o,"className",""))||!cl.book().equalsIgnoreCase(str(o,"classSource",cl.book()))))return false;
        if(r.kind().equals("subclassFeature")){
            if(sub==null)return false;
            return str(sub.json(),"shortName",sub.name()).equalsIgnoreCase(str(o,"subclassShortName",""))&&sub.book().equalsIgnoreCase(str(o,"subclassSource",sub.book()));
        }
        return true;
    }
    void prune(){
        Row cl=get("class"),sub=get("subclass");
        if(sub!=null&&!fits(sub,cl,null,level))sub=null;
        Row valid=sub;choices.removeIf(r->!fits(r,cl,valid,level));
    }
    static String section(Action a){
        if(a.section!=null&&!a.section.isEmpty())return a.section;
        if(a.slot>0||a.note.startsWith("[法術 "))return "spell";
        if(a.note.startsWith("[物品 ")||a.note.startsWith("[裝備 ")||a.uses>=0)return "gear";
        return "feature";
    }
    int[] scores={10,10,10,10,10,10};
    final List<Row> choices=new ArrayList<>();
    Actor base;
    Row get(String kind){return choices.stream().filter(r->r.kind().equals(kind)).findFirst().orElse(null);}
    int pb(){return 2+(level-1)/4;}
    int ability(){
        if(casting>=0)return casting;
        var cl=get("class");int k=cl==null?-1:Arrays.asList(stat).indexOf(str(cl.json(),"spellcastingAbility",""));
        return k<0?3:k;
    }
    void toggle(Row r){
        check(!r.kind().equals("monster"),"怪物請由主持人單獨加入");
        if(choices.remove(r))return;
        var old=get(r.kind());
        if(old!=null&&Set.of("class","subclass","race","subrace","background").contains(r.kind()))choices.remove(old);
        check(choices.size()+(base==null?0:base.actions.size())<64,"角卡已達 64 項");
        choices.add(r);
    }
    int modifier(){return base==null?floorDiv(scores[ability()]-10,2):base.mod[ability()];}
    Action convert(Row r){return action(r,modifier(),pb(),level);}
    void setBase(Actor a){
        check(!a.npc,"需為 PC");base=a;name=a.name;level=max(1,a.level);casting=a.casting;choices.clear();
    }
    void configure(String raw){
        String[] parts=raw.strip().split("[ ,，/]+");
        check(parts.length==1||parts.length==7,"輸入等級，或等級及六項能力值");
        int newLevel=n(parts[0],1,20);int[] next=scores.clone();
        if(parts.length==7){
            check(base==null,"FVTT 底卡保留原能力值");
            for(int i=0;i<6;i++)next[i]=n(parts[i+1],1,30);
        }
        level=newLevel;scores=next;
    }
    Actor build(){
        Actor a=base==null?new Actor():G.fromJson(G.toJson(base),Actor.class);a.name=name.isBlank()?"":clean(name,24);
        if(base==null){
            Arrays.fill(a.cap,0);
            for(int i=0;i<6;i++)a.mod[i]=a.saves[i]=floorDiv(scores[i]-10,2);
            for(int i=0;i<18;i++)a.skills[i]=a.mod[ATTR[i]];
            a.speed=0;a.ac=10+a.mod[1];int die=8;
            Row cl=get("class"),race=get("race"),bg=get("background");
            if(cl!=null){
                var c=cl.json();die=num(c,"hd.faces",8);check(die>=4&&die<=20,"生命骰不支援");
                if(c.has("proficiency"))for(var p:c.getAsJsonArray("proficiency")){
                    int k=Arrays.asList(stat).indexOf(p.getAsString());if(k>=0)a.saves[k]=a.mod[k]+pb();
                }
                if(c.has("classTableGroups"))for(var group:c.getAsJsonArray("classTableGroups")){
                    var rows=path(group,"rowsSpellProgression");
                    if(rows==null||!rows.isJsonArray()||rows.getAsJsonArray().size()<level)continue;
                    var row=rows.getAsJsonArray().get(level-1).getAsJsonArray();
                    for(int i=0;i<min(9,row.size());i++)a.cap[i+1]=row.get(i).getAsInt();
                }
            }
            a.max=a.hp=cl==null?0:max(1,die+a.mod[2])+(level-1)*max(1,die/2+1+a.mod[2]);
            if(race!=null){
                var o=race.json();a.speed=num(o,"speed",num(o,"speed.walk",30))/5;speeds(a,o,"speed.");
                if(exactlyOne(o.get("size")))a.stature=switch(str(o,"size.0","M")){case "S"->-1;case "L"->1;case "T"->-2;default->0;};
            }
            if(bg!=null&&exactlyOne(bg.json().get("skillProficiencies"))){
                var skills=path(bg.json(),"skillProficiencies.0");
                if(skills.isJsonObject())for(int i=0;i<SKILL.size();i++)if("true".equals(str(skills,SKILL.get(i),"")))a.skills[i]+=pb();
            }
            a.bio=shortText(String.join(" · ",choices.stream().filter(r->Set.of("race","subrace","class","subclass","background").contains(r.kind())).map(Row::name).toList()),160);
        }
        Profession.level(a,level);a.casting=ability();
        Row job=get("class"),sub=get("subclass");
        if(job!=null&&(base==null||a.profession.isEmpty())){
            Profession.fromBuilder(a,job.name(),job.book(),sub==null?"":sub.name());
        }
        if(base==null){
            a.scores=scores.clone();
            for(int j=0;j<18;j++){
                check(mastery[j]>=0&&mastery[j]<=2,"熟練設定錯誤");
                a.skills[j]=max(a.skills[j],a.mod[ATTR[j]]+pb()*mastery[j]);
            }
        }
        for(var r:choices)a.actions.add(convert(r));
        a.validate();return a;
    }
}
