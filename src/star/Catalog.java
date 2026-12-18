package star;

import com.google.gson.*;
import java.util.*;
import static star.Table.*;
import static java.lang.Math.*;

final class Catalog {
    static Action act(String name,int kind,int shape,int range,int size,String dice,int type,int slot,int uses){
        Action f=new Action();f.name=name;f.kind=kind;f.shape=shape;f.range=range;f.size=size;f.dice=dice;f.type=type;f.slot=slot;f.uses=f.left=uses;return f;
    }
    static List<Action> basics(){
        Action ice=act("霜息",1,2,0,3,"3d6",2,1,-1);ice.save=2;
        Action ward=act("星界結界",5,5,0,1,"1d4",0,1,-1);ward.focus=true;ward.note="進入專注。其他效果請由主持人裁定。";
        return List.of(act("星火",0,0,24,1,"2d10",1,0,-1),act("焰星",1,1,30,4,"8d6",1,3,-1),
            ice,act("雷光",1,3,0,20,"8d6",3,3,-1),act("生命之泉",3,4,12,1,"2d6+3",5,2,-1),
            act("治療藥水",3,5,0,1,"2d4+2",5,0,3),act("療癒之語",3,0,12,1,"2d4+3",5,1,-1),
            act("魔能射線",0,0,24,1,"1d10+3",0,0,-1),ward,act("接觸打擊",0,0,1,1,"1d8+2",12,0,-1));
    }
    static Actor hero(String name,String owner){Actor a=new Actor();a.name=name;a.owner=owner;a.actions.addAll(basics());return a;}
    static Actor npc(String name){Actor a=new Actor();a.name=name;a.npc=true;a.team=1;a.max=a.hp=22;a.ac=13;a.actions.add(basics().getLast());a.actions.add(basics().getFirst());return a;}

    static Actor practice(boolean caster){
        Actor a=npc(caster?"燼燈骷髏":"霧牙狼");
        a.actions.clear();a.speed=caster?6:8;a.max=a.hp=caster?18:22;
        a.bio="MCVTT 原創練習怪物，非官方圖鑑數據";
        Action strike=act(caster?"燼火箭":"撕咬",0,0,caster?12:1,1,caster?"1d6+2":"1d8+2",caster?1:11,0,-1);
        strike.hit=4;strike.section="gear";a.actions.add(strike);
        Action special=act(caster?"灰燼爆裂":"霧中低吼",2,caster?1:2,caster?12:0,caster?2:3,"1d4",caster?1:7,0,2);
        special.section="feature";special.save=caster?1:4;special.dc=12;special.trigger=caster?3:2;
        special.note="豁免失敗時附加狀態，持續一個目標回合。";a.actions.add(special);
        a.validate();return a;
    }
    record Card(String name,String tag,String data,boolean actor,String source,String hash){
        Card(String name,String tag,String data,boolean actor){this(name,tag,data,actor,"","");}
        Card{if(source==null)source="";if(hash==null)hash="";}
        boolean matches(String query){
            return (name+" "+tag+" "+source).toLowerCase(Locale.ROOT).contains(query.strip().toLowerCase(Locale.ROOT));
        }
    }
    // Provenance stays in the client catalog. Only converted game data is sent.
    static String source(JsonObject o,String file){
        String kind=o.has("kind")||o.has("max")?"MCVTT":o.has("system")?"FVTT":"外部 JSON";
        String book=shortText(str(o,"system.source.book",str(o,"source","")),48);
        String page=shortText(str(o,"system.source.page",str(o,"page","")),10);
        return kind+(book.isEmpty()?"":" · "+book)+(page.isEmpty()?"":" p."+page)
            +(file.isEmpty()?"":" · "+shortText(file,72));
    }
    static String hash(JsonObject o){
        try{return HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256")
            .digest(o.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8)));}
        catch(java.security.NoSuchAlgorithmException impossible){throw new AssertionError(impossible);}
    }
    static int merge(List<Card> existing,List<Card> batch){
        Set<String> seen=new HashSet<>();
        for(var c:existing)seen.add(c.hash());
        var add=batch.stream().filter(c->c.hash().isEmpty()||seen.add(c.hash())).toList();
        check(existing.size()+add.size()<=2000,"圖鑑最多 2000 筆，請先清空");
        existing.addAll(add);return add.size();
    }
    static JsonElement path(JsonElement e,String key){
        for(String k:key.split("\\.")){
            if(e==null||e.isJsonNull())return null;
            if(e.isJsonObject())e=e.getAsJsonObject().get(k);
            else if(e.isJsonArray()&&!e.getAsJsonArray().isEmpty())e=e.getAsJsonArray().get(0);
            else return null;
        }
        return e;
    }
    static String str(JsonElement o,String k,String fallback){
        JsonElement e=path(o,k);return e!=null&&e.isJsonPrimitive()?e.getAsString():fallback;
    }
    static int num(JsonElement o,String k,int fallback){
        try{return Integer.parseInt(str(o,k,""));}catch(Exception ex){return fallback;}
    }
    static String shortText(String s,int n){s=s.replaceAll("[\\p{Cntrl}§]"," ").strip();return s.substring(0,min(n,s.length()));}
    static final String[] stat={"str","dex","con","int","wis","cha"},skill={"ath","acr","slt","ste","arc","his","inv","nat","rel","ani","ins","med","prc","sur","dec","itm","prf","per"};
    static final List<String> dmg=List.of("force","fire","cold","lightning","poison","radiant","necrotic","psychic","thunder","acid","slashing","piercing","bludgeoning");
    static void speeds(Actor a,JsonElement data,String prefix){
        int[] modes=new int[4];int i=0;
        for(String key:List.of("fly","swim","climb","burrow")){
            String k=prefix+key;
            int value="true".equals(str(data,k,""))?a.speed*5:num(data,k,num(data,k+".number",0));
            modes[i++]=max(0,min(100,value/5));
        }
        a.fly=modes[0];a.swim=modes[1];a.climb=modes[2];a.burrow=modes[3];
    }
    static Actor foundry(JsonObject o,boolean tools){
        Actor a=new Actor();a.name=shortText(str(o,"name","角色"),24);a.npc=tools||"npc".equals(str(o,"type",""));
        JsonElement s=tools?o:o.get("system");
        a.stature=switch(str(s,tools?"size.0":"traits.size","").toLowerCase(Locale.ROOT)){
            case "t","tiny" -> -2;case "s","sm","small" -> -1;case "l","lg","large" -> 1;
            case "h","huge" -> 2;case "g","grg","gargantuan" -> 3;default -> 0;
        };
        a.max=max(1,num(s,tools?"hp.average":"attributes.hp.max",num(s,"attributes.hp.value",10)));
        a.hp=max(0,min(a.max,num(s,"attributes.hp.value",a.max)));
        a.ac=num(s,tools?"ac.0.ac":"attributes.ac.value",num(s,tools?"ac.0":"attributes.ac.flat",10));
        a.speed=max(0,num(s,tools?"speed.walk":"attributes.movement.walk",30)/5);
        speeds(a,s,tools?"speed.":"attributes.movement.");
        if(!tools){
            var prof=new ArrayList<String>();
            for(String key:List.of("armorProf","weaponProf","toolProf","languages")){
                var values=path(s,"traits."+key+".value");
                if(values!=null&&values.isJsonArray())for(var value:values.getAsJsonArray())if(value.isJsonPrimitive())prof.add(value.getAsString());
            }
            a.training=shortText(String.join("、",prof),120);
        }
        int levels=0;
        if(!tools&&o.has("items")&&o.get("items").isJsonArray())for(var entry:o.getAsJsonArray("items"))
            if("class".equals(str(entry,"type","")))levels+=max(0,num(entry,"system.levels",0));
        a.level=min(20,levels);a.casting=Arrays.asList(stat).indexOf(str(s,"attributes.spellcasting",""));
        int pb=num(s,"attributes.prof",2+(max(1,min(20,levels))-1)/4);
        for(int j=0;j<6;j++){
            String k=tools?stat[j]:"abilities."+stat[j]+".value";
            a.scores[j]=num(s,k,0);a.mod[j]=floorDiv(num(s,k,10)-10,2);
            a.saves[j]=num(s,tools?"save."+stat[j]:"abilities."+stat[j]+".save",a.mod[j]+pb*num(s,"abilities."+stat[j]+".proficient",0));
        }
        for(int j=0;j<18;j++)a.skills[j]=num(s,"skills."+skill[j]+".total",a.mod[ATTR[j]]+pb*num(s,"skills."+skill[j]+".value",0));
        for(int j=1;j<=9;j++)a.cap[j]=num(s,"spells.spell"+j+".max",num(s,"spells.spell"+j+".value",0));
        for(String kind:List.of("dr","di","dv")){
            var e=path(s,"traits."+kind+".value");if(e!=null&&e.isJsonArray())for(var v:e.getAsJsonArray()){
                int j=dmg.indexOf(v.getAsString());if(j>=0)(kind.equals("dr")?a.res:kind.equals("di")?a.immune:a.weak).add(TYPES[j]);
            }
        }
        JsonElement items=o.get(tools?"action":"items");
        if(items!=null&&items.isJsonArray())for(JsonElement item:items.getAsJsonArray()){
            if(a.actions.size()>=64)break;
            if(item.isJsonObject())a.actions.add(item(item.getAsJsonObject(),a,s));
        }
        if(!tools){
            List<String> summary=new ArrayList<>();
            if(items!=null&&items.isJsonArray())for(var it:items.getAsJsonArray()){
                String kind=str(it,"type","");
                if(Set.of("class","subclass","race","background").contains(kind)){
                    String row=str(it,"name","")+(kind.equals("class")?" "+num(it,"system.levels",1):"");
                    if(!row.isBlank())summary.add(row);
                }
            }
            a.bio=shortText(String.join(" · ",summary),160);
        }
        a.validate();return a;
    }
    static Action item(JsonObject o){return item(o,null,null);}
    static boolean exactlyOne(JsonElement a){return a!=null&&a.isJsonArray()&&a.getAsJsonArray().size()==1;}
    static Action item(JsonObject o,Actor actor,JsonElement sheet){
        Action f=new Action();f.name=shortText(str(o,"name","動作"),32);f.kind=5;f.shape=5;f.range=0;
        f.section=switch(str(o,"type","")){case "spell"->"spell";case "equipment","container","weapon","consumable","loot","tool","backpack"->"gear";case "feat","race","class","subclass","background"->"feature";default->"";};
        f.note="手動裁定 · "+shortText(str(o,"system.description.value",str(o,"entries.0","")).replaceAll("<[^>]*>"," "),140);
        JsonElement s=o.get("system"),acts=path(s,"activities");
        boolean spell=f.section.equals("spell");
        f.focus="true".equals(str(s,"duration.concentration","false"));
        var props=path(s,"properties");
        if(props!=null&&props.isJsonArray())for(var p:props.getAsJsonArray())if(p.isJsonPrimitive()&&p.getAsString().equals("concentration"))f.focus=true;
        String mode=str(s,"preparation.mode","");
        boolean special=Set.of("atwill","innate","pact","ritual").contains(mode);
        int slot=num(s,"level",0);
        if(slot<0||slot>9)return f;
        if(spell){
            if(acts!=null&&acts.isJsonObject())for(var pair:acts.getAsJsonObject().entrySet()){
                JsonElement target=path(pair.getValue(),"consumption.targets");
                special|="false".equals(str(pair.getValue(),"consumption.spellSlot",""))
                    ||target!=null&&(!target.isJsonArray()||!target.getAsJsonArray().isEmpty());
            }
            if(special){f.note=shortText("費用與效果另判 · "+f.note,200);return f;}
            f.slot=slot;
            if(slot>0){
                JsonElement prep=path(s,"preparation.prepared");
                if(prep==null)prep=path(s,"prepared");
                if(mode.equals("always"))f.preparation="always";
                else if(prep!=null&&prep.isJsonPrimitive()&&prep.getAsJsonPrimitive().isBoolean()&&!prep.getAsBoolean())f.preparation="off";
            }
            f.cost=switch(str(s,"activation.type","action")){case "bonus"->1;case "reaction"->2;case "special","free"->3;default->0;};
        }
        if(acts==null||!acts.isJsonObject()||acts.getAsJsonObject().size()!=1)return f;
        JsonElement v=acts.getAsJsonObject().entrySet().iterator().next().getValue();
        String kind=str(v,"type",""),activation=str(v,"activation.type",str(s,"activation.type","action"));
        f.cost=switch(activation){case "bonus"->1;case "reaction"->2;case "special","free"->3;default->0;};
        if(!Set.of("save","heal","attack","damage").contains(kind))return f;
        JsonElement targets=path(v,"consumption.targets");
        if(targets!=null&&(!targets.isJsonArray()||targets.getAsJsonArray().size()!=0))return f;
        boolean healing=kind.equals("heal");
        if(!healing&&!exactlyOne(path(v,"damage.parts")))return f;
        JsonElement part=path(v,healing?"healing":"damage.parts.0");
        int qty=num(part,"number",0),den=num(part,"denomination",0);
        if(qty<1||qty>40||den<2||den>100||"true".equals(str(part,"custom.enabled","")))return f;
        int ty=healing?5:dmg.indexOf(str(part,"types.0",""));
        if(healing?!str(part,"types.0",str(part,"type","healing")).equals("healing"):ty<0||!exactlyOne(path(part,"types")))return f;
        String bonus=str(part,"bonus","").strip();
        int caster=Arrays.asList(stat).indexOf(str(sheet,"attributes.spellcasting",""));
        if(bonus.isBlank())bonus="0";
        if(bonus.equals("@mod")&&actor!=null&&caster>=0&&"spell".equals(str(o,"type","")))bonus=""+actor.mod[caster];
        if(!bonus.matches("[+-]?\\d{1,2}"))return f;
        JsonElement rangeObj=path("true".equals(str(v,"range.override",""))?v:s,"range");
        JsonElement target=path("true".equals(str(v,"target.override",""))?v:s,"target");
        String units=str(rangeObj,"units","ft");
        int range=switch(units){case "touch"->5;case "self"->0;case "ft",""->num(rangeObj,"value",-1);default->-1;};
        if(range<0||range>500||range%5!=0)return f;
        String shapeName=str(target,"template.type","");
        int shape=switch(shapeName){case "sphere","radius"->1;case "cone"->2;case "line"->3;
            case "","none"->units.equals("self")?5:0;default->-1;};
        if(shape<0||!str(target,"template.units","ft").equals("ft")&&shape>=1&&shape<=3)return f;
        if(shape==3&&num(target,"template.width",5)!=5)return f;
        if((shape==2||shape==3)&&range!=0)return f;
        if(shape==0&&!Set.of("","1").contains(str(target,"affects.count","")))return f;
        int size=shape>=1&&shape<=3?num(target,"template.size",0):5;
        if(size<5||size>150||size%5!=0)return f;
        int type=healing?3:4;
        int ab=0,dc=0,hit=0;
        if(kind.equals("save")){
            String onSave=str(v,"damage.onSave","");
            if(!List.of("half","none").contains(onSave)||!exactlyOne(path(v,"save.ability")))return f;
            ab=Arrays.asList(stat).indexOf(str(v,"save.ability.0",""));
            String method=str(v,"save.dc.calculation","");
            dc=switch(method){case "","flat"->num(v,"save.dc.formula",-1);case "spellcasting"->num(sheet,"attributes.spelldc",-1);default->-1;};
            if(dc<=0||dc>50||ab<0)return f;
            type=onSave.equals("half")?1:2;
        }
        if(kind.equals("attack")){
            if(!"true".equals(str(v,"attack.flat",""))||!"false".equals(str(v,"damage.includeBase","false"))||shape!=0)return f;
            hit=num(v,"attack.bonus",1000);if(hit< -50||hit>50)return f;
            f.strike=switch(str(v,"attack.type.value","")){
                case "melee"->1;case "ranged"->2;default->0;
            };
            type=0;
        }
        f.kind=type;f.shape=shape;f.slot=slot;f.save=ab;f.type=ty;f.dc=dc;f.hit=hit;
        f.range=range/5;f.size=size/5;f.dice=qty+"d"+den+sign(Integer.parseInt(bonus));
        f.note="匯入推算，請核對範圍、費用和附帶效果";f.validate();return f;
    }
    static void parse(JsonElement o,List<Card> cards){parse(o,cards,"");}
    static void parse(JsonElement o,List<Card> cards,String file){
        check(cards.size()<2000,"每批最多 2000 筆");
        if(o.isJsonArray()){for(JsonElement e:o.getAsJsonArray())parse(e,cards,file);return;}
        JsonObject obj=o.getAsJsonObject();
        if(!obj.has("name")){
            int count=cards.size();
            for(String k:List.of("actors","actions","monster","spell","item","feat","data"))if(obj.has(k))parse(obj.get(k),cards,file);
            check(cards.size()>count,"找不到支援的資料");return;
        }
        String type=str(o,"type","");
        if(obj.has("max")||type.equals("character")||type.equals("npc")||obj.has("hp")&&obj.has("ac")){
            Actor a=obj.has("max")?G.fromJson(o,Actor.class):foundry(obj,!obj.has("system"));
            a.validate();cards.add(new Card(a.name,"角色 HP"+a.max+" AC"+a.ac+" · "+a.actions.size()+" 動作",G.toJson(a),true,source(obj,file),hash(obj)));
        }else{
            Action f=obj.has("kind")?G.fromJson(o,Action.class):item(obj);f.validate();
            cards.add(new Card(f.name,KINDS[f.kind]+" "+SHAPES[f.shape]+" "+(f.kind==5?"需裁定":f.dice),G.toJson(f),false,source(obj,file),hash(obj)));
        }
    }
}
