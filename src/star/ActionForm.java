package star;

import java.util.*;
import static star.Table.*;

/** Editable text remains local until every field has passed validation. */
final class ActionForm {
    final Action draft;
    final String original;
    final Map<String,String> text=new LinkedHashMap<>();
    boolean unlimited;
    ActionForm(Action source){
        original=G.toJson(source);
        draft=G.fromJson(G.toJson(source),Action.class);unlimited=source.uses<0;
        // Old entries inferred the tab from the slot. Editing a spell into a
        // cantrip must not make it disappear from the spell list.
        draft.section=CharBuilder.section(source);
        text.put("名稱",source.name);text.put("骰式",source.dice);text.put("備註",source.note);
        text.put("射程／觸及（呎）",""+(source.range*5));text.put("範圍尺寸（呎）",""+(source.size*5));
        text.put("命中加值",""+source.hit);text.put("豁免 DC",""+source.dc);
        text.put("次數上限",""+(unlimited?1:source.uses));
        text.put("每升一環增加",source.perLevel==null?"":source.perLevel);text.put("效果回合數",""+source.duration);
    }
    void level(int selected){
        check(selected>=0&&selected<=9,"法術環級：請選戲法或 1～9 環");
        draft.slot=selected;
    }
    boolean spell(){return "spell".equals(draft.section);}
    boolean scaling(){return draft.slot>0&&draft.slot<9&&draft.kind!=5;}
    boolean supportsTrigger(){return draft.kind!=3&&draft.kind!=5;}
    String levelLabel(int level,Actor actor){
        if(level==0)return spell()?"戲法 · 不耗法術位":"不耗法術位";
        return level+" 環"+(actor==null?"":"  剩 "+actor.slots[level]+" / "+actor.cap[level]);
    }
    String costHint(Actor actor){
        if(draft.slot==0)return (spell()?"戲法":"這項動作")+"不耗法術位。點「法術環級」可改成 1～9 環。";
        int n=draft.slot;
        String need="每次用 1 格 "+n+" 環"+(n<9?"以上":"")+"法術位";
        if(actor==null)return need;
        int available=Casting.first(actor,draft);
        if(actor.slots[available]<=0)return need+"。目前無位，可先儲存。";
        if(available>n)return need+"。可用 "+available+" 環，剩 "+actor.slots[available]+" 格。";
        return need+"。儲存不扣環位。";
    }
    int number(String key,int min,int max){
        try{return n(text.get(key).strip(),min,max);}
        catch(Exception e){throw new IllegalArgumentException(key+"：請填 "+min+"～"+max+" 的整數");}
    }
    int feet(String key,int min,int max){
        int value=number(key,min,max);check(value%5==0,key+"：請使用 5 呎的倍數");return value/5;
    }
    Action build(){
        Action result=G.fromJson(G.toJson(draft),Action.class);
        result.name=text.get("名稱").strip();result.dice=text.get("骰式").strip();result.note=text.get("備註").strip();
        check(!result.name.isEmpty()&&result.name.length()<=32,"名稱：請填 1～32 字");
        result.range=feet("射程／觸及（呎）",0,500);result.size=feet("範圍尺寸（呎）",5,150);
        result.hit=number("命中加值",-50,50);result.dc=number("豁免 DC",0,50);
        result.uses=unlimited?-1:number("次數上限",0,999);
        if(supportsTrigger()&&result.trigger!=0)result.duration=number("效果回合數",1,10);
        String increment=text.get("每升一環增加").strip().toLowerCase(Locale.ROOT);
        // Keep inactive controls in the draft for switching back. Only the
        // applicable controls are sent to the server.
        result.perLevel=!scaling()||increment.isEmpty()?null:increment;
        if(!supportsTrigger())result.trigger=0;
        if(result.kind==5)result.dice="0";
        try{result.validate();}
        catch(IllegalArgumentException invalid){
            // Isolate an invalid field only if validation failed.
            try{result.dice=Formula.action(result.dice,result.kind==0);}
            catch(IllegalArgumentException e){throw new IllegalArgumentException("骰式："+e.getMessage());}
            try{Casting.validate(result);}
            catch(IllegalArgumentException e){throw new IllegalArgumentException("每升一環增加："+e.getMessage());}
            throw invalid;
        }
        return result;
    }
    String snapshot(){return G.toJson(List.of(draft,text,unlimited));}
    boolean unchanged(Action current){return current!=null&&original.equals(G.toJson(current));}
}
