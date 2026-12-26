package star;

import com.google.gson.*;
import java.util.*;
import java.util.random.RandomGenerator;
import static java.lang.Math.*;

public final class Table {
    static final Gson G=new GsonBuilder().disableHtmlEscaping().create();
    static final String[] AB={"力量","敏捷","體質","智力","感知","魅力"};
    static final String[] SK={"運動","特技","巧手","隱匿","奧秘","歷史","調查","自然","宗教","馴獸","洞悉","醫藥","察覺","求生","欺瞞","威嚇","表演","遊說"};
    static final int[] ATTR={0,1,1,1,3,3,3,3,3,4,4,4,4,4,5,5,5,5};
    static final String[] TYPES={"力場","火焰","寒冷","閃電","毒素","光耀","黯蝕","心靈","雷鳴","酸液","揮砍","穿刺","鈍擊"};
    static final String[] SHAPES={"單體","圓形","錐形","直線","方形","自身"};
    static final String[] KINDS={"攻擊","豁免半傷","豁免免傷","治療","直接傷害","敘事"};
    static final String[] COSTS={"動作","附贈","反應","自由"};
    static final String[] DICE={"公開","自己","私骰給 DM","暗骰給 DM"};
    static final String[] STATES={"中毒","倒地","受束縛","昏迷","失明","優勢","劣勢","專注"};
    static final String[] CHANNEL={"場內","場外","系統","密語","旁白"};
    static final RandomGenerator rng=new java.security.SecureRandom();
    static void check(boolean test,String why){if(!test)throw new IllegalArgumentException(why);}
    static int n(String s,int lo,int hi){int v=Integer.parseInt(s);check(v>=lo&&v<=hi,"數值範圍 "+lo+" ~ "+hi);return v;}
    static String clean(String s,int len){
        check(s!=null&&!s.isBlank()&&s.length()<=len&&s.chars().noneMatch(c->c<32||c==167||c==127||c>=0x202a&&c<=0x202e),"文字為空、過長或含控制碼");
        return s.strip();
    }
    static String sign(int v){return (v>=0?"+":"")+v;}
    static int[] nums(String s,int count,int min,int max){
        String[] a=s.strip().split("[,， /]+");check(a.length==count,"需 "+count+" 個數值");
        return Arrays.stream(a).mapToInt(x->n(x,min,max)).toArray();
    }
    static String id(){return UUID.randomUUID().toString().substring(0,12);}
    record Roll(int total,String desc){}
    static Roll roll(String formula,boolean crit){
        return Formula.parse(formula,crit).run(rng);
    }
    static Roll d20(int mod,int mode){
        int a=rng.nextInt(20)+1,b=mode==0?a:rng.nextInt(20)+1;
        int raw=mode>0?max(a,b):min(a,b);
        return new Roll(raw+mod,"[" +a+(mode==0?"":(mode>0?"↑":"↓")+b)+"]"+sign(mod)+"="+(raw+mod));
    }
    static final String[] TRIGGERS={"無","中毒","受束縛","失明"};
    record Timed(String source,String state,int turns,boolean focus){}
    static class Action {
        String section="",perLevel,preparation;
        boolean unprepared(){return "off".equals(preparation);}
        boolean fixed(){return "always".equals(preparation);}
        boolean preparable(){return slot>0&&"spell".equals(CharBuilder.section(this));}
        String name="星芒",dice="1d8+3",note="";
        int shape,kind,range=12,size=1,type,save=1,dc=14,hit=6,slot,uses=-1,left=-1;
        boolean focus;int cost,trigger,duration=1;
        int strike; // 0 infer legacy attacks, 1 explicit melee reach, 2 ranged
        String style(){return strike==1?"近戰":strike==2?"遠程":"自動";}
        String rider(){return trigger==0?"":" · "+TRIGGERS[trigger]+" "+duration+" 回合";}
        void validate(){
            if(section==null)section="";check(Set.of("","spell","gear","feature").contains(section),"分頁錯誤");
            check(strike>=0&&strike<=2,"攻擊類型錯誤");
            check(trigger>=0&&trigger<TRIGGERS.length&&duration>=1&&duration<=10,"戰鬥效果或回合數不正確");
            check(trigger==0||kind!=3&&kind!=5,"治療或手動裁定請將附加狀態設為無");
            name=clean(name,32);dice=Formula.action(dice,kind==0);
            check(cost>=0&&cost<4&&shape>=0&&shape<6&&kind>=0&&kind<6&&range>=0&&range<=100&&size>=1&&size<=30&&type>=0&&type<TYPES.length&&save>=0&&save<6&&dc>=0&&dc<=50&&abs((long)hit)<=50&&slot>=0&&slot<=9&&uses>=-1&&uses<=999&&note!=null&&note.length()<=240&&(note.isEmpty()||clean(note,240)!=null),"動作參數錯誤");
            check(preparation==null||unprepared()||fixed(),"準備狀態錯誤");
            if(!preparable())preparation=null;
            Casting.validate(this);left=uses;
        }
        String label(){return (unprepared()?"[未備] ":fixed()?"[常備] ":"")+(cost==0?"":"["+COSTS[cost]+"] ")+name+(slot>0?" · "+slot+"環":"")+(uses>=0?" ×"+left:"");}
    }
    static class Actor {
        String id=id(),owner="",name="",skin="",bio="";
        String profession="";
        boolean companion;
        boolean npc,hidden,slim,bonus,reaction,stable,dead,deathRolled;
        int passed,failed;
        int fly,swim,climb,burrow;
        boolean enrolled,dashing,dodging,disengaged;
        List<Timed> timed=new ArrayList<>();
        double travel;
        String training="",body="",pilot="",keeper="";
        String title(){return name.isBlank()?"玩家角色":name;}
        void clearWorld(){companion=false;timed=new ArrayList<>();dashing=dodging=disengaged=false;body=pilot="";enrolled=false;travel=0;}
        int level,casting=-1; int[] scores=new int[6];
        String concentrating="",intro="",requester="",portrait="";int layout,stature;
        void resetTurn(){dashing=dodging=disengaged=false;travel=0;walked=used=0;bonus=reaction=deathRolled=false;}
        void resetDeath(){passed=failed=0;dead=stable=deathRolled=false;}
        boolean evading(){return dodging&&conscious()&&!has("受束縛")&&speed+fly+swim+climb>0;}
        boolean saveAdvantage(int ability){return has("優勢")||ability==1&&evading();}
        boolean conscious(){return !dead&&hp>0&&!has("昏迷");}
        String focusName(){return concentrating==null||concentrating.isBlank()?"專注效果":concentrating;}
        void focusOff(){states.remove("專注");concentrating="";}
        String death(int raw){
            check(!npc&&hp==0&&!stable&&!dead,"只有不穩定的倒地玩家可以擲死亡豁免");
            deathRolled=true;
            if(raw==20){hp=1;resetDeath();states.remove("昏迷");return "自然 20，恢復 1 HP";}
            if(raw>=10)passed++;else failed=Math.min(3,failed+(raw==1?2:1));
            if(failed>=3)dead=true;
            if(passed>=3)stable=true;
            return passed+" 成功 / "+failed+" 失敗"+(dead?" · 死亡":stable?" · 穩定":"");
        }
        String heal(int amount){
            int old=hp;if(dead)return "已死亡，需主持人處理";
            hp=Math.min(max,hp+Math.max(0,amount));
            if(hp>0){resetDeath();if(old==0)states.remove("昏迷");}
            return old+"→"+hp;
        }
        void spend(int cost){if(cost==0)used++;else if(cost==1)bonus=true;else if(cost==2)reaction=true;}
        boolean spent(int cost){return switch(cost){case 0->used>0;case 1->bonus;case 2->reaction;default->false;};}
        Actor publicCopy(){
            Actor out=new Actor();
            out.disengaged=disengaged;out.dodging=dodging;out.dashing=dashing;out.enrolled=enrolled;out.fly=fly;out.swim=swim;out.climb=climb;out.id=id;out.stature=stature;out.intro=intro;out.portrait=portrait;out.layout=layout;out.owner=owner;out.npc=npc;out.body=body;out.name=name;out.skin=skin;out.slim=slim;
            out.x=x;out.z=z;out.hp=hp;out.max=max;out.ac=ac;out.speed=speed;out.walked=walked;out.team=team;out.init=init;out.temp=temp;
            out.states=new LinkedHashSet<>(states);for(Timed e:timed)out.states.add(e.state);out.dead=dead;out.stable=stable;out.passed=passed;out.failed=failed;
            out.slots=new int[10];out.cap=new int[10];out.mod=new int[6];out.saves=new int[6];out.skills=new int[18];
            return out;
        }
        int x,z,hp=32,max=32,ac=14,temp,speed=6,walked,init,team,used;
        int[] mod={2,2,1,3,1,0},saves={2,2,1,3,1,0},skills=new int[18],slots={0,4,3,2,0,0,0,0,0,0},cap=slots.clone();
        List<Action> actions=new ArrayList<>();
        Set<String> states=new LinkedHashSet<>(),res=new HashSet<>(),immune=new HashSet<>(),weak=new HashSet<>();
        Actor(){for(int i=0;i<18;i++)skills[i]=mod[ATTR[i]];}
        boolean has(String state){
            if(states.contains(state))return true;
            for(Timed e:timed)if(e.state.equals(state))return true;
            return false;
        }
        String statusText(){
            var list=new ArrayList<String>();
            for(var e:timed)list.add(e.state+"×"+e.turns+(e.focus?"◆":""));
            list.addAll(states);
            return list.isEmpty()?"正常":String.join(" · ",list);
        }
        void validate(){
            check(timed!=null&&timed.size()<=240,"狀態數量不符");
            for(Timed e:timed)check(e!=null&&e.turns>=1&&e.turns<=10&&e.source!=null&&Set.of("中毒","受束縛","失明").contains(e.state),"限時狀態錯誤");
            check(level>=0&&level<=20&&casting>=-1&&casting<6&&scores!=null&&scores.length==6,"角卡等級或屬性欄錯誤");
            for(int v:scores)check(v>=0&&v<=50,"能力值超出範圍");
            check(validSize(stature),"體型超出範圍");check(training!=null&&training.length()<=120&&body!=null&&pilot!=null&&Double.isFinite(travel)&&travel>=0,"角卡移動資料錯誤");
            for(int v:new int[]{fly,swim,climb,burrow})check(v>=0&&v<=100,"速度錯誤");
            if(!training.isEmpty())training=clean(training,120);
            if(!name.isEmpty()||npc)name=clean(name,24);if(intro==null)intro="";if(!intro.isEmpty())intro=clean(intro,160);check(bio!=null&&bio.length()<=160&&max>=(npc?1:0)&&max<=9999&&hp>=0&&hp<=max&&ac>=0&&ac<=60&&speed>=0&&speed<=100,"角色數值超出範圍");
            for(int[] a:new int[][]{mod,saves,skills,cap}) for(int v:a)check(v>=-30&&v<=99,"加值不正確");
            check(mod.length==6&&saves.length==6&&skills.length==18&&cap.length==10&&actions.size()<=64,"欄位數量不正確");
            Profession.validate(this);
            check(!companion||npc&&!owner.isEmpty(),"召喚物必須有主人");
            for(int v:cap)check(v>=0,"法術位不能是負數");
            slots=cap.clone();for(Action a:actions)a.validate();
            for(var set:List.of(res,immune,weak))check(Arrays.asList(TYPES).containsAll(set),"未知傷害屬性");
        }
        int adjust(int v,String type){
            if(immune.contains(type))return 0;
            if(res.contains(type))v/=2;
            return weak.contains(type)?v*2:v;
        }
        int mode(int choice,boolean attack,boolean skill){
            boolean yes=choice>0||has("優勢"), no=choice<0||has("劣勢")||((attack||skill)&&has("中毒"))||(attack&&(has("失明")||has("倒地")||has("受束縛")));
            return yes==no?0:yes?1:-1;
        }
        String hurt(int amount){return hurt(amount,false);}
        String hurt(int amount,boolean critical){return hurt(amount,critical,null);}
        String hurt(int amount,boolean critical,Roll saved){
            check(amount>=0,"傷害不能為負數");
            int old=hp,shield=min(temp,amount);temp-=shield;hp=max(0,hp-amount+shield);
            String extra=shield>0?" 臨時HP抵銷"+shield:"";
            if(has("專注")&&amount>0){
                if(!conscious()){
                    focusOff();extra+=" 專注直接結束";
                }else{
                    int dc=focusDC(amount);
                    Roll con=saved==null?d20(saves[2],mode(0,false,false)):saved;
                    boolean lose=con.total<dc;
                    if(lose)focusOff();
                    extra+=" 專注 DC"+dc+" "+con.desc+(lose?" 失去":" 維持");
                }
            }
            if(!npc&&!dead&&hp==0&&amount>0){
                if(old>0||stable)resetDeath();
                states.add("昏迷");
                if(amount-shield-old>=max)failed=3;
                else if(old==0)failed=min(3,failed+(critical?2:1));
                dead=failed>=3;
                extra+=dead?" 死亡":old>0?" 倒地":" 死亡豁免失敗 "+failed;
            }
            return old+"→"+hp+extra;
        }
    }
    record Entry(long time,int channel,String from,String to,String body,String audience,Set<String> readers) {
        Entry(long time,int channel,String from,String to,String body,String audience){this(time,channel,from,to,body,audience,null);}
        Entry(long time,int channel,String from,String to,String body){this(time,channel,from,to,body,null);}
        boolean visible(String who,boolean gm){
            if(channel==3)return who.equals(from)||who.equals(to);
            if(channel!=2)return true;
            return switch(to==null?"":to){
                case "" -> true;
                case "self" -> who.equals(from);
                case "gm" -> gm||who.equals(from);
                case "blind" -> gm;
                default -> false;
            };
        }
    }
    record Fx(String src,int x,int z,int shape,int size,int type,boolean heal,List<String> targets){}
    static final class View {
        String me,dim,turn;boolean gm,strict,requireApproval,autoSave; SaveAsk ask;int waitingSaves;int ox,oy,oz,round;long rev;
        Map<String,String> playing=Map.of();
        boolean walking;
        List<Submission> inbox;
        List<Actor> actors;List<Entry> log;List<String> order;
        Map<String,String> players;
        Terrain terrain;List<Journal.Page> pages;
        boolean review,busy,prompts; Opportunity.Notice notice;
        Pending pending;
        String scene;List<String> scenes;
        boolean obscured(Actor a){return a.hidden||terrain.dark(a.x,a.z);}
        Actor get(String key){for(Actor a:actors)if(a.id.equals(key))return a;return null;}
        Party.Panel party;
        boolean can(Actor a){return a!=null&&(party==null?gm||me.equals(a.owner):party.controlled().contains(a.id));}
        boolean target(String src,String key){
            return party==null||src.equals(key)||party.targets().getOrDefault(src,Set.of()).contains(key);
        }
    }
    int schema=10;
    transient int fightDepth;
    transient Map<String,Opportunity> windows=new HashMap<>();
    Map<String,Fights.Seat> others=new LinkedHashMap<>();
    Zones zones=new Zones();
    // Server only. Never copied into a View or restored by combat undo.
    Map<String,Adventure.Spot> lastSummons=new HashMap<>();
    Party party;
    transient String issuing="";
    boolean governs(User u,Actor a){return u.gm&&(party==null||party.controls(u.id,a));}
    boolean needsReview(String player){return party==null?requireApproval:party.approval.contains(party.dm.get(player));}
    void enableParty(){
        if(party!=null)return;
        party=new Party();
        // Pre-consent encounters cannot assert consent after migration.
        if(!order.isEmpty()||pending!=null)party.stopped(this);
        for(Actor a:actors.values())a.enrolled=false;
        info("手冊主持已啟用，請在 V → DM 與封鎖 選擇主持人");
    }
    transient Map<String,Adventure.Spot> live=new LinkedHashMap<>();
    // Inventory is external to the board. Restoring a turn must not issue items again.
    Set<String> cardRecipients=new HashSet<>();
    String bindable(User u,String actor){
        Actor a=actors.get(actor);
        check(a!=null&&!secret(a)&&(governs(u,a)||u.id.equals(a.owner)),"只能綁定自己可控制的公開角色");
        return a.id;
    }
    static Actor cardDefault(View v,String link,String last){
        if(!link.isEmpty())return v.get(link);
        Actor old=v.get(last);
        if(v.can(old)&&!v.obscured(old))return old;
        return v.actors.stream().filter(a->v.can(a)&&!v.obscured(a)).findFirst().orElse(null);
    }
    void roleEdit(User u,Cmd q,Actor a,String text,boolean own){
        check(a!=null&&!secret(a),"角色目前不可用");
        switch(q.op){
            case "portraitPut","portraitSide","portraitClear" -> {
                check(own&&q.index>=0&&q.index<3,"只有控制者能變更立繪");
                a.layout=q.index;
                if(q.op.equals("portraitPut")){check(Artwork.valid(text),"立繪格式錯誤");a.portrait=text;}
                if(q.op.equals("portraitClear"))a.portrait="";
                info(a.name+" 更新角色立繪");
            }
            case "cardAsk" -> {
                check(!own&&!a.npc,"請由主持人處理此角色");
                check(a.requester.isEmpty()||!u.online.containsKey(a.requester),"這張卡已有待處理的申請");
                a.requester=u.id;
                say(2,u.id,"gm",u.name+" 申請接手 "+a.name);
                if(!a.owner.isEmpty())say(3,u.id,a.owner,"請開啟 "+a.name+" 的隨身卡，處理 "+u.name+" 的接手申請");
            }
            case "cardWithdraw" -> {check(u.id.equals(a.requester),"沒有你的申請");a.requester="";}
            case "cardAccept","cardDecline" -> {
                check(own&&!a.requester.isEmpty()&&a.requester.equals(q.arg),"申請無效或你沒有權限");
                String user=a.requester;
                if(q.op.equals("cardAccept")){
                    check(u.online.containsKey(user),"申請人已離線");
                    a.owner=user;info(a.name+" 由 "+u.online.get(user)+" 接手");
                }else say(2,user,"gm",a.name+" 的交接申請已退回");
                a.requester="";
            }
            case "cardName" -> {
                check(own,"沒有編輯權限");String name=clean(text,24);
                info(a.name+" 更名為 "+name);a.name=name;
            }
            case "cardIntro" -> {
                check(own,"沒有編輯權限");a.intro=text.isEmpty()?"":clean(text,160);
                info(a.name+" 更新公開介紹");
            }
            case "cardShare" -> {
                check(own,"沒有發言權限");check(!a.intro.isEmpty(),"先編輯公開介紹");
                say(0,u.id,"",speaking(u,a)+"  "+a.intro);
            }
            case "cardFork" -> {
                check(u.gm,"獨立複製由主持人操作");
                Actor b=G.fromJson(G.toJson(a),Actor.class);b.clearWorld();b.keeper="";b.id=id();b.requester="";b.owner="";
                b.name=clean(text,24);b.resetTurn();b.init=0;
                // add() validates and would replenish the source's per-day uses.
                int[] slots=b.slots.clone();int[] uses=b.actions.stream().mapToInt(f->f.left).toArray();
                add(b,a.x,a.z);b.slots=slots;
                for(int j=0;j<uses.length;j++)b.actions.get(j).left=uses[j];
            }
        }
    }
    Terrain terrain=new Terrain();
    Journal journal=new Journal();
    record Submission(String key,String sender,String name,Actor sheet,String target){
        boolean addition(){return target!=null&&!target.isEmpty();}
    }
    LinkedHashMap<String,Submission> inbox=new LinkedHashMap<>();
    static Actor prepare(String json,String owner,boolean hide){
        check(json.getBytes(java.nio.charset.StandardCharsets.UTF_8).length<=28500,"角色檔過大");
        Actor b=G.fromJson(json,Actor.class);
        check(b!=null,"沒有角色資料");
        b.clearWorld();b.keeper="";b.id=id();b.requester="";b.portrait="";b.layout=0;b.owner=owner;b.skin="";b.hidden=hide;b.states=new LinkedHashSet<>();
        b.resetDeath();b.resetTurn();b.focusOff();b.temp=b.init=0;b.team=b.npc?1:0;b.x=b.z=0;
        b.validate();
        return b;
    }
    void submit(User u,String data){
        check(!u.gm,"主持人可直接匯入");
        check(!inbox.containsKey(u.id)&&inbox.size()<8,"已有待審角色或清單已滿，請先撤回");
        Actor b=prepare(data,u.id,false);check(!b.npc,"只能送出玩家角色");
        check(G.toJson(b).getBytes(java.nio.charset.StandardCharsets.UTF_8).length<=24576,"送審角色請控制在 24 KiB 內");
        Submission s=new Submission(UUID.randomUUID().toString(),u.id,u.name,b,"");
        inbox.put(u.id,s);say(2,u.id,"gm","[申請] "+u.name+" 送審 "+b.name);
    }
    void requestAction(User u,Actor target,String data){
        check(!u.gm&&target!=null&&!target.npc&&!secret(target)&&u.id.equals(target.owner),"僅能為自己控制的 PC 申請");
        check(!inbox.containsKey(u.id)&&inbox.size()<8,"已有待審申請，請先撤回");
        check(target.actions.size()<64&&data.length()<=4096,"動作已滿或資料過大");
        Action action=G.fromJson(data,Action.class);action.validate();
        var b=new Actor();b.owner=u.id;b.name=target.name;b.actions.add(action);
        var s=new Submission(UUID.randomUUID().toString(),u.id,u.name,b,target.id);
        inbox.put(u.id,s);say(2,u.id,"gm","[申請] "+u.name+" 為 "+target.name+" 申請 "+action.name);
    }
    void reviewCard(User u,Cmd q){
        var s=inbox.values().stream().filter(it->it.key.equals(q.arg)).findFirst().orElseThrow(()->new IllegalArgumentException("申請已失效"));
        check(q.op.equals("withdraw")?u.id.equals(s.sender):u.gm,"無權處理這份申請");
        if(q.op.equals("approve")){
            if(!s.addition())add(s.sheet,q.x,q.z);
            else{
                var target=actors.get(s.target);
                check(target!=null&&!secret(target)&&!target.npc&&target.owner.equals(s.sender)&&target.name.equals(s.sheet.name),"角色或控制權已變更，請退回重送");
                check(target.actions.size()<64&&s.sheet.actions.size()==1,"動作已滿或申請不正確");
                Action f=s.sheet.actions.getFirst();f.validate();target.actions.add(f);
                info(target.name+" 取得 "+f.name);
            }
        }
        inbox.remove(s.sender);
        say(2,s.sender,"gm","[申請] "+s.name+" · "+s.sheet.name+switch(q.op){
            case "withdraw" -> " 已撤回";case "approve" -> s.addition()?" 已核准新增動作":" 已核准，控制權已交給申請者";default -> " 已退回";
        });
    }
    boolean review;
    Pending pending;
    String scene="初始場景";
    LinkedHashMap<String,String> scenes=new LinkedHashMap<>();
    LinkedHashMap<String,Actor> actors=new LinkedHashMap<>();
    List<String> order=new ArrayList<>();
    List<Entry> log=new ArrayList<>();
    Map<String,String> skins=new HashMap<>();
    String dim="";int ox,oy,oz,round;boolean strict,requireApproval,autoSave;long rev;
    static final String[] SIZES={"微型","小型","中型","大型","巨型","超巨型"};
    static final double[] RATIOS={0.45,0.72,1,1.55,2.2,3};
    static boolean validSize(int size){return size>=-2&&size<=3;}
    static double factor(int size){check(validSize(size),"無效體型");return RATIOS[size+2];}
    static String sizeLabel(int size){return SIZES[size+2]+" ×"+factor(size);}
    // Live player bindings never persist in campaign snapshots, item data or undo history.
    transient Map<String,String> playing=new HashMap<>();
    transient Set<String> walking=new HashSet<>();
    Actor role(String id,boolean gm){
        String key=playing.get(id);
        Actor a=key==null?null:actors.get(key);
        return a!=null&&!secret(a)&&(id.equals(a.owner)||gm&&a.owner.isEmpty())?a:null;
    }
    void play(User u,String key,String held){
        check(key!=null&&!key.isBlank()&&key.equals(held),"請手持綁定這名角色的角卡");
        Actor a=actors.get(key);
        check(a!=null&&!secret(a)&&(u.id.equals(a.owner)||u.gm&&a.owner.isEmpty()),"僅限自己的公開角色或尚未分配的主持角色");
        check((!a.companion&&a.body.isEmpty()&& !a.name.isBlank()),"請先命名玩家角色，怪物請以 Shift＋右鍵召喚");
        check(order.stream().noneMatch(k->!key.equals(k)&&u.id.equals(actors.get(k).pilot)),"請先退出先攻");
        check(order.stream().noneMatch(k->k.equals(key)&&!actors.get(k).pilot.isEmpty()&&!actors.get(k).pilot.equals(u.id)),"已有參戰角色，請先退出先攻");
        check(!playing.containsValue(key)||key.equals(playing.get(u.id)),"這名角色正在扮演中");
        playing.put(u.id,key);walking.remove(u.id);
    }
    void leave(String id){playing.remove(id);walking.remove(id);}
    static String label(Actor a,String pl){return a==null?pl:a.name+" ("+pl+")";}
    String speaking(User u,Actor a){return role(u.id,u.gm)==a?label(a,u.name):a.name;}
    Cmd step(User u){
        Actor a=role(u.id,u.gm);
        check(a!=null&&walking.contains(u.id),"請先開啟扮演與走位");
        check(dim.equals(u.dim),"走位需在戰棋桌所在維度");
        int x=u.x-ox,z=u.z-oz;
        check(Terrain.valid(x,z),"走出戰棋桌範圍");
        if(a.x==x&&a.z==z)return null;
        check(terrain.clear(a.x,a.z,x,z),"路徑有牆或迷霧");
        return new Cmd("move",rev,a.id,x,z,0,0,"","");
    }
    transient Fx effect;
    transient List<Entry> fresh=new ArrayList<>();
    transient ArrayDeque<String> history=new ArrayDeque<>();
    void addTimed(Actor source,Actor target,Action f){
        String state=TRIGGERS[f.trigger];
        int turns=f.duration;
        for(var it=target.timed.iterator();it.hasNext();){
            var old=it.next();
            if(old.state.equals(state)&&old.source.equals(source.id)&&old.focus==f.focus){
                turns=max(turns,old.turns);it.remove();
            }
        }
        target.timed.add(new Timed(source.id,state,turns,f.focus));
        info(target.title()+" · "+state+" "+turns+" 回合"+(f.focus?"（專注）":""));
    }
    void endEffects(Actor target){
        var active=new ArrayList<Timed>();
        for(var e:target.timed){
            if(e.turns>1)active.add(new Timed(e.source,e.state,e.turns-1,e.focus));
            else info(target.title()+" · "+e.state+" 計時到期");
        }
        target.timed=active;
    }
    void pruneEffects(String replacing){
        for(Actor target:actors.values()){
            if(!target.timed.isEmpty()&&Fights.elsewhere(this,target.id))continue;
            for(var it=target.timed.iterator();it.hasNext();){
                var e=it.next();Actor src=actors.get(e.source);
                if(!order.contains(target.id)||!order.contains(e.source)||src==null||e.focus&&(e.source.equals(replacing)||!src.has("專注"))){
                    it.remove();
                    if(!secret(target))info(target.title()+" · "+e.state+" 效果解除");
                }
            }
        }
    }
    void withdraw(Actor a){
        boolean acting=current().equals(a.id);
        if(acting)Opportunity.clear(this);else Opportunity.answered(this,a.id);
        String first=leader();
        a.enrolled=false;a.pilot="";a.resetTurn();order.remove(a.id);
        if(order.isEmpty())round=0;
        else if(acting){
            if(first.equals(current()))round++;
            Actor next=actors.get(current());next.resetTurn();
            info("第 "+round+" 輪 · "+next.title()+" 行動");
        }
    }
    String current(){return order.isEmpty()?"":order.getFirst();}
    View view(String who,boolean gm,Map<String,String> online){
        try(var fight=Fights.user(this,who)){return viewHere(who,gm,online);}
    }
    View viewHere(String who,boolean gm,Map<String,String> online){
        View v=new View();v.me=who;v.gm=gm;v.strict=strict;v.requireApproval=requireApproval;v.rev=rev;v.ox=ox;v.oy=oy;v.oz=oz;v.dim=dim;v.players=online;v.round=round;
        v.inbox=inbox.values().stream().filter(sub->gm&&(party==null||party.trusts(sub.sender,who))||who.equals(sub.sender)).toList();
        v.terrain=gm?terrain:terrain.playerCopy();v.pages=journal.visible(gm);
        v.autoSave=autoSave;
        v.playing=new HashMap<>();
        playing.forEach((player,key)->{
            Actor b=actors.get(key);
            if(b!=null&&!secret(b)&&online.containsKey(player)&&(player.equals(b.owner)||b.owner.isEmpty()))
                v.playing.put(player,key);
        });
        v.walking=walking.contains(who)&&v.playing.containsKey(who);
        if(pending!=null&&pending.waiting()&&(party==null||!party.holdingAction(this))){
            Action f=actors.get(pending.source).actions.get(pending.index);
            for(Result r:pending.outcomes)if(r.waiting){
                Actor actor=actors.get(r.target);v.waitingSaves++;
                if(v.ask==null&&who.equals(actor.owner)){
                    boolean focus=pending.focusStage;
                    int ability=focus?2:f.save,damage=focus?r.adjusted():0;
                    String spell=focus?(actor.id.equals(pending.source)&&f.focus?f.name:actor.focusName()):f.name+Casting.suffix(f,pending.level(f));
                    v.ask=new SaveAsk(pending.token,r.target,actor.name,spell,ability,focus?focusDC(damage):f.dc,
                        actor.saves[ability],ability==1&&actor.has("受束縛"),damage,actor.saveAdvantage(ability),actor.has("劣勢"));
                }
            }
        }
        v.review=review;v.busy=pending!=null;v.pending=gm?pending:null;
        v.scene=scene;v.scenes=gm?List.copyOf(scenes.keySet()):List.of();
        if(party==null)v.actors=actors.values().stream().filter(a->gm||!secret(a)).map(a->{
            if(gm||who.equals(a.owner))return a;
            Actor limited=a.publicCopy();if(who.equals(a.requester))limited.requester=who;return limited;
        }).toList();
        v.order=order.stream().filter(k->gm||!secret(actors.get(k))).toList();
        v.turn=gm||v.order.contains(current())?current():"";
        if(party==null)v.log=log.stream().filter(e->e.visible(who,gm)).toList();
        else{
            v.party=party.panel(this,who,gm);
            v.prompts=party.prompts.contains(party.lead.isEmpty()?who:party.lead);
            v.notice=Opportunity.notice(this,who,gm);
            v.log=party.lines(log,who,gm);
            v.pending=gm&&party.judge(this,who)?pending:null;
            v.scenes=List.of();
            v.terrain=terrain.playerCopy();
            String master=gm?who:v.party.director();
            v.requireApproval=party.approval.contains(master);
            v.autoSave=party.auto.contains(master);v.review=party.review.contains(master);
            v.pages=party.notes.getOrDefault(master,new Journal()).visible(gm);
            v.actors=actors.values().stream().filter(a->v.can(a)||!secret(a)).map(a->{
                if(v.can(a))return a;
                Actor b=a.publicCopy();
                if(Fights.elsewhere(this,b.id)){b.enrolled=false;b.init=0;}
                if(who.equals(a.requester))b.requester=who;return b;
            }).toList();
        }
        return v;
    }
    void say(int ch,String who,String to,String body){say(ch,who,to,body,false);}
    void say(int ch,String who,String to,String body,boolean encounter){
        String recipient=null;
        if(party!=null&&ch==2&&("blind".equals(to)||"gm".equals(to))){
            recipient=party.dm.getOrDefault(who,who);
            if(body.startsWith("[主持] "))recipient=who;
        }
        Set<String> readers=null;
        if(encounter&&party!=null&&!party.lead.isEmpty()){
            recipient=party.lead;
            readers=new HashSet<>();readers.add(recipient);
            for(var item:party.dm.entrySet())if(party.trusts(item.getKey(),recipient))readers.add(item.getKey());
        }
        Entry e=new Entry(System.currentTimeMillis(),ch,who,to,body,recipient,readers);log.add(e);fresh.add(e);
        if(log.size()>120)log.removeFirst();
    }
    void info(String s){say(2,party==null?"":issuing,"",s,true);}
    void gmInfo(String s){say(2,party==null?"":issuing,"blind","[主持] "+s);}
    boolean secret(Actor a){return a.hidden||terrain.dark(a.x,a.z);}
    void dice(User u,String visibility,String body){
        String scope=switch(visibility){
            case "","0"->"";case "1"->"self";case "2"->"gm";case "3"->"blind";default->throw new IllegalArgumentException("未知擲骰模式");
        };
        if(scope.isEmpty()){say(2,party==null?"":u.id,"",body);return;}
        if(party!=null&&(scope.equals("blind")||scope.equals("gm")))check(u.gm||party.dm.containsKey(u.id),"請先在 V → DM 與封鎖 選擇 DM");
        say(2,u.id,scope,"["+DICE[Integer.parseInt(visibility)]+"] "+body);
    }
    static double dist(Actor a,int x,int z){return hypot(a.x-x,a.z-z);}
    static boolean inside(Actor a,Action f,int x,int z,int px,int pz){
        double dx=x-a.x,dz=z-a.z,d=hypot(dx,dz),u=px-a.x,w=pz-a.z;
        if(f.shape==5)return u==0&&w==0;
        if(f.shape==0)return px==x&&pz==z;
        if(f.shape==1)return hypot(px-x,pz-z)<=f.size;
        if(f.shape==4)return max(abs(px-x),abs(pz-z))<=f.size;
        if(d==0)return false;
        double along=(dx*u+dz*w)/d,side=abs(dx*w-dz*u)/d;
        return along>0&&along<=f.size+1e-8&&side<=(f.shape==2?along/2:0.5)+1e-8;
    }
    static List<Actor> targets(Collection<Actor> all,Actor a,Action f,int x,int z){
        return all.stream().filter(t->!t.hidden&&inside(a,f,x,z,t.x,t.z)).toList();
    }
    static String problem(Actor a,Action f,int x,int z,List<Actor> ts,int level){
        if(level<f.slot||level>9||f.slot==0&&level!=0)return "施法環級錯誤";
        if(f.unprepared())return "請先到角色卡的法術頁準備此法術";
        if(a.hidden)return "先由主持人公開棋子";
        if(f.focus&&!a.conscious())return "昏迷或 0 HP 時無法開始專注";
        if(f.shape<=1||f.shape==4)if(dist(a,x,z)>f.range)return "超出射程";
        if(f.shape==5&&(a.x!=x||a.z!=z))return "請指定自己";
        if(ts.isEmpty())return "範圍內沒有目標";
        if(level>0&&a.slots[level]<=0)return "法術位不足";
        if(f.left==0)return "已用盡";
        return "";
    }
    static int focusDC(int damage){return min(30,max(10,damage/2));}
    record SaveAsk(String token,String target,String name,String spell,int ability,int dc,int bonus,boolean restrained,
                   int focusDamage,boolean advantage,boolean disadvantage){
        int mode(int choice){return saveMode(choice,advantage,disadvantage||restrained);}
    }
    static int saveMode(int choice,boolean up,boolean down){
        up|=choice>0;down|=choice<0;
        return up==down?0:up?1:-1;
    }
    static int saveMode(Actor actor,int ability,int choice){
        return saveMode(choice,actor.saveAdvantage(ability),actor.has("劣勢")||ability==1&&actor.has("受束縛"));
    }
    static int attackMode(Actor a,Actor t,int choice){
        boolean up=a.has("優勢")||t.has("受束縛")||t.has("失明")||t.has("昏迷");
        boolean down=a.has("劣勢")||a.has("中毒")||a.has("倒地")||a.has("失明")||a.has("受束縛")||t.evading()&&!t.has("失明");
        return saveMode(choice,up,down);
    }
    static final class Result {
        String target,detail;Roll focusRoll;int amount,override;boolean crit,miss,waiting,saved;
        Result(String target){this.target=target;}
        int adjusted(){return switch(override){case 1->amount/2;case 2->0;case 3->2*amount;default->amount;};}
    }
    static final class Pending {
        String judge="",room="";boolean wantsReview,automatic,opportunity;String token=UUID.randomUUID().toString();
        boolean waiting(){return outcomes.stream().anyMatch(r->r.waiting);}
        String source,heading,shared="";int index,x,z,castSlot;boolean focusStage;
        int level(Action f){return castSlot==0?f.slot:castSlot;}
        List<Result> outcomes=new ArrayList<>();
    }
    static boolean melee(Action f){
        return f.kind==0&&f.shape==0&&f.cost==0&&f.slot==0&&f.range>=1&&(f.strike==1||f.strike==0&&f.range<=2)&&!CharBuilder.section(f).equals("spell");
    }
    void resolve(Actor a,int index,int x,int z,int choice,Map<String,String> online,String arg,Adventure.Cast world,boolean reaction){
        Action f=a.actions.get(index);
        int level=Casting.parse(f,arg);
        String dice=Casting.dice(f,level);
        if(world==null)check(terrain.aim(a,f,x,z),"落點被牆或迷霧阻擋，或未指定方向");
        List<Actor> ts=world==null?terrain.pick(actors.values(),a,f,x,z):Adventure.verify(this,a,f,world);String err=problem(a,f,x,z,ts,level);check(err.isEmpty(),err);
        if(reaction){
            Actor target=ts.getFirst();
            check(melee(f)&&order.contains(a.id)&&ts.size()==1&&target.id.equals(current())&&target.team!=a.team&&
                !target.disengaged&&target.conscious()&&a.conscious()&&!a.reaction&&!a.has("失明"),"借機攻擊需要可見、未撤離且正在行動的敵人，以及可用的反應和近戰武器");
        }
        Pending job=new Pending();job.opportunity=reaction;job.source=a.id;job.index=index;job.castSlot=level;job.x=x;job.z=z;
        if(party!=null){
            String judge=order.contains(a.id)?party.lead:party.group(a);
            if(!party.lead.isEmpty())check(party.lead.equals(judge),"請先完成本團戰鬥再使用其他團的角色");
            check(!others.containsKey(judge),"該角色所屬的場次正在進行");
            job.room=judge;
            if(party.books.contains(judge)&&party.controls(judge,a)&&ts.stream().allMatch(v->party.controls(judge,v)))job.judge=judge;
            job.wantsReview=party.review.contains(job.judge);
            job.automatic=party.auto.contains(job.judge);
        }else{job.wantsReview=review;job.automatic=autoSave;}
        job.heading=a.name+(reaction?" 借機攻擊 · ":" 使用 ")+f.name+Casting.suffix(f,level)+" → "+ts.size()+" 名";
        Roll shared=f.kind==0||f.kind==5?null:roll(dice,false);
        if(shared!=null&&world!=null)shared=Adventure.plus(shared,world.damage());
        if(shared!=null)job.shared=(f.kind==3?"治療":TYPES[f.type])+" "+shared.desc;
        for(Actor t:ts){
            Result outcome=new Result(t.id);job.outcomes.add(outcome);
            String s=t.name+"  ";
            if(f.kind==5){outcome.detail=s+f.note;continue;}
            if(f.kind==3){outcome.detail=s+"治療";outcome.amount=max(0,shared.total);continue;}
            int amount;
            if(f.kind==0){
                int bonus=attackMode(a,t,choice);
                Roll hit=d20(f.hit,bonus);int nat=hit.total-f.hit;if(world!=null)hit=Adventure.plus(hit,world.extra());
                s+="命中 "+hit.desc+" vs AC"+t.ac;
                if(nat==1||nat!=20&&hit.total<t.ac){outcome.miss=true;outcome.detail=s+" 未命中";continue;}
                outcome.crit=nat==20||t.has("昏迷")&&(world==null?dist(a,t.x,t.z):live.get(a.id).distance(live.get(t.id)))<=1;
                Roll dmg=roll(dice,outcome.crit);if(world!=null)dmg=Adventure.plus(dmg,world.damage());s+=" "+dmg.desc;amount=dmg.total;
            }else{
                amount=shared.total;
                if(f.kind==1||f.kind==2){
                    outcome.amount=amount;
                    if(!job.automatic&&!t.npc&&!t.owner.isEmpty()&&online.containsKey(t.owner)&&!(t.has("昏迷")&&f.save<2)){
                        outcome.waiting=true;outcome.detail=t.name+" · 等待 "+AB[f.save]+" 豁免 DC"+f.dc;
                    }else finishSave(outcome,t,f,0,"");
                    continue;
                }
            }
            outcome.amount=t.adjust(max(0,amount),TYPES[f.type]);outcome.detail=s+" "+TYPES[f.type];
        }
        pending=job;
        if(job.waiting())info(job.heading+"（等待玩家豁免）");
        else if(job.wantsReview)info(job.heading+"（等待主持人裁定）");else commit(online);
    }
    void finishSave(Result r,Actor target,Action f,int mode,String extra){
        Roll die=Adventure.plus(d20(target.saves[f.save],saveMode(target,f.save,mode)),extra);
        boolean automatic=target.has("昏迷")&&f.save<2;
        boolean pass=die.total>=f.dc&&!automatic;
        r.saved=pass;
        int damage=pass?(f.kind==1?r.amount/2:0):r.amount;
        r.amount=target.adjust(max(0,damage),TYPES[f.type]);r.waiting=false;
        r.detail=target.name+"  "+AB[f.save]+" "+(automatic?"自動失敗":die.desc+" vs DC"+f.dc+(pass?" 成功":" 失敗"))+" "+TYPES[f.type];
    }
    void answerSave(User u,Cmd q){
        check(pending!=null&&pending.token.equals(q.arg)&&pending.waiting(),"此豁免已處理");
        boolean all=q.op.equals("saveAll");
        check(!all||u.gm,"只有主持人能代擲所有豁免");
        Action f=actors.get(pending.source).actions.get(pending.index);int rolled=0;
        for(Result r:pending.outcomes)if(r.waiting&&(all||r.target.equals(q.actor))){
            Actor b=actors.get(r.target);
            check(u.gm||u.id.equals(b.owner),"只能擲自己角色的豁免");
            int choice=all?0:q.mode;
            if(pending.focusStage){
                r.focusRoll=Adventure.plus(d20(b.saves[2],saveMode(b,2,choice)),q.text);
                r.waiting=false;
            }else finishSave(r,b,f,choice,q.text);
            rolled++;
            if(!u.id.equals(b.owner))r.detail+=" [主持人代擲]";
        }
        check(rolled>0,"此目標已完成豁免");
        if(!pending.waiting()){
            if((party==null?review:pending.wantsReview)&&!pending.focusStage)info("豁免完成，等待主持人裁定");
            else commit(u.online);
        }
    }
    // The damage is final after DM review. Queue concentration before mutating any sheet.
    static boolean needsFocus(Pending job,Action f,Actor target,Result row){
        return !row.miss&&f.kind!=3&&f.kind!=5&&row.adjusted()>0&&target.conscious()
            &&(target.has("專注")||f.focus&&target.id.equals(job.source))
            &&row.adjusted()<target.hp+target.temp;
    }
    boolean promptFocus(Pending job,Action f,Map<String,String> online){
        if(job.focusStage||(party==null?autoSave:job.automatic))return false;
        for(Result r:job.outcomes){
            Actor t=actors.get(r.target);
            if(!t.npc&&!t.owner.isEmpty()&&online.containsKey(t.owner)&&needsFocus(job,f,t,r))r.waiting=true;
        }
        if(!job.waiting())return false;
        job.focusStage=true;
        job.token=UUID.randomUUID().toString();
        info(job.heading+"（等待專注豁免）");
        return true;
    }
    void commit(Map<String,String> online){
        Pending job=pending;check(job!=null,"沒有待裁定的動作");check(!job.waiting(),"尚有玩家未擲豁免");
        Actor a=actors.get(job.source);Action f=a.actions.get(job.index);
        int level=job.level(f);
        if(promptFocus(job,f,online))return;
        if(level>0){
            check(level>=f.slot&&level<=9&&f.slot>0&&a.slots[level]>0,"施法環位不符，請取消後重新選擇");
            a.slots[level]--;
        }
        if(f.left>0)f.left--;
        if(f.focus){
            check(a.conscious(),"昏迷或倒地至 0 HP 時無法開始專注");
            if(a.has("專注"))info(a.name+" 結束原有專注");
            pruneEffects(a.id);a.states.add("專注");a.concentrating=f.name;
        }
        a.spend(job.opportunity?2:f.cost);
        info(a.name+(job.opportunity?" 借機攻擊 · ":" 使用 ")+f.label()+Casting.suffix(f,level)+" → "+job.outcomes.size()+" 名"+(level>0?"（"+level+"環剩 "+a.slots[level]+"）":""));
        if(!job.shared.isEmpty())info(job.shared);
        List<String> ids=new ArrayList<>();
        for(Result row:job.outcomes){
            Actor t=actors.get(row.target);
            if(row.miss||f.kind==5){info(row.detail);continue;}
            int value=row.adjusted();String mark=switch(row.override){case 1->" [裁定半效]";case 2->" [裁定無效]";case 3->" [裁定加倍]";default->"";};
            info(row.detail+mark+" "+value+" HP "+(f.kind==3?t.heal(value):t.hurt(value,row.crit,row.focusRoll)));
            boolean trigger=f.trigger>0&&!row.saved&&row.override!=2&&order.contains(t.id)&&order.contains(a.id);
            if(trigger)addTimed(a,t,f);
            if(value>0||trigger)ids.add(t.id);
        }
        effect=new Fx(a.id,job.x,job.z,f.shape,f.size,f.type,f.kind==3,ids);pending=null;
    }
    record Frame(LinkedHashMap<String,Actor> actors,List<String> order,int round,Terrain terrain,String dim,int ox,int oy,int oz){}
    Frame frame(){return new Frame(actors,order,round,terrain,dim,ox,oy,oz);}
    void mount(Frame f){actors=f.actors;order=f.order;round=f.round;terrain=f.terrain;dim=f.dim;ox=f.ox;oy=f.oy;oz=f.oz;}
    record Snapshot(Frame frame,boolean strict,boolean requireApproval,boolean autoSave,boolean review,Pending pending,Journal journal,String scene,LinkedHashMap<String,Submission> inbox,String leader){}
    String snapshot(){return G.toJson(new Snapshot(frame(),strict,requireApproval,autoSave,review,pending,journal,scene,inbox,party==null?null:party.lead));}
    void restore(String data){
        Snapshot s=G.fromJson(data,Snapshot.class);mount(s.frame);strict=s.strict;requireApproval=s.requireApproval;autoSave=s.autoSave;review=s.review;pending=s.pending;journal=s.journal;scene=s.scene;inbox=s.inbox;if(party!=null&&s.leader!=null)party.lead=s.leader;
    }
    void swapScene(String label,boolean create,User user){
        label=clean(label,28);check(!scene.equals(label),"已在這個場景");
        check(create?!scenes.containsKey(label)&&scenes.size()<11:scenes.containsKey(label),"名稱重複、場景不存在或已達 12 個");
        Frame to=create?new Frame(new LinkedHashMap<>(),new ArrayList<>(),0,new Terrain(),user.dim,user.x,user.y,user.z):
            G.fromJson(scenes.get(label),Frame.class);
        String old=G.toJson(frame());
        // Persist movement and initiative locally. Bring updated PC stats to existing PCs in the destination.
        var carry=actors.values().stream().filter(a->!a.npc&&!secret(a)).toList();
        if(create){
            for(Actor a:carry){Actor copy=G.fromJson(G.toJson(a),Actor.class);copy.init=0;copy.resetTurn();to.actors.put(a.id,copy);}
        }else for(Actor a:carry){
            Actor b=to.actors.get(a.id);if(b==null||b.npc)continue;
            Actor next=G.fromJson(G.toJson(a),Actor.class);next.x=b.x;next.z=b.z;next.hidden=b.hidden;next.init=b.init;
            next.walked=b.walked;next.used=b.used;next.bonus=b.bonus;next.reaction=b.reaction;next.deathRolled=b.deathRolled;
            to.actors.put(a.id,next);
        }
        scenes.remove(label);scenes.put(scene,old);scene=label;mount(to);
        info("轉場 · "+scene);
    }
    void place(Actor a,int x,int z){
        check(abs(x)<=100&&abs(z)<=100,"超出戰棋桌範圍");
        check(actors.values().stream().noneMatch(t->t!=a&&t.x==x&&t.z==z&&secret(t)==secret(a)),"位置已佔用");
        a.x=x;a.z=z;
    }
    void add(Actor a,int x,int z){
        if(party!=null&&a.owner.isEmpty())a.keeper=issuing;
        check(actors.size()<40,"棋子上限 40");a.validate();
        for(int r=0;r<=8;r++)for(int i=-r;i<=r;i++)for(int j=-r;j<=r;j++){
            int px=x+i,pz=z+j;
            if(!terrain.blocked(px,pz)&&(a.hidden||!terrain.dark(px,pz))&&actors.values().stream().noneMatch(t->t.x==px&&t.z==pz&&(a.hidden||!secret(t)))){
                a.x=px;a.z=pz;actors.put(a.id,a);if(secret(a))gmInfo(a.name+" 在幕後待命");else info(a.name+" 加入戰局");return;
            }
        }
        throw new IllegalArgumentException("周圍沒有空位");
    }
    void sample(String who,int x,int z){
        check(actors.isEmpty(),"試跑只能用在空桌");
        Actor hero=Catalog.hero("星使",who);add(hero,x,z);
        for(int i=0;i<4;i++){
            Actor b=Catalog.npc(i==3?"旅伴":("霧影 "+(i+1)));
            b.team=i==3?0:1;if(i==1)b.res.add("火焰");
            add(b,x+new int[]{4,6,5,3}[i],z+new int[]{0,1,-2,2}[i]);
        }
        info("試跑｜點選星使 → 焰星 → 點地定位 → 確認。霧影 2 有火焰抗性。");
    }
    record User(String id,String name,boolean gm,String dim,int x,int y,int z,Map<String,String> online){}
    record Cmd(String op,long rev,String actor,int x,int z,int index,int mode,String text,String arg){}
    // GM batch checks use a snapshot of explicit token ids. Never infer selection on the server.
    void group(Cmd q){
        String[] chosen=q.text.split(",",-1);
        int split=q.arg.indexOf('|');
        int[] options=nums(split<0?q.arg:q.arg.substring(0,split),3,-1,60);
        String add=split<0?"":q.arg.substring(split+1);
        int skill=q.index,dc=options[0],status=options[1],privateRoll=options[2];
        check(chosen.length<=40&&chosen.length>0&&new HashSet<>(List.of(chosen)).size()==chosen.length,
            "請指定不同的角色");
        check(skill>=0&&skill<30&&dc>=1&&dc<=50&&status>=-1&&status<STATES.length-1&&(privateRoll==0||privateRoll==1),"批次檢定設定錯誤");
        check(privateRoll==0||status==-1,"秘密檢定不能自動公開狀態");
        for(String key:chosen)check(actors.containsKey(key)&&!secret(actors.get(key)),"名單已變動，請重新選擇");
        int successes=0;
        String title=skill<18?SK[skill]:AB[skill%6]+(skill<24?"豁免":"檢定");
        for(String key:chosen){
            Actor b=actors.get(key);
            int bonus=skill<18?b.skills[skill]:skill<24?b.saves[skill-18]:b.mod[skill-24];
            boolean isSave=skill>=18&&skill<24;
            int how=b.mode(q.mode,false,!isSave);
            if(isSave)how=saveMode(b,skill-18,q.mode);
            Roll d=Adventure.plus(d20(bonus,how),add);
            boolean automatic=b.has("昏迷")&&(skill==18||skill==19);
            boolean pass=!automatic&&d.total>=dc;
            if(pass)successes++;
            String message=b.name+" · "+title+" DC"+dc+" "+(automatic?"自動失敗":d.desc+(pass?" 通過":" 失敗"));
            if(!pass&&status>=0){
                b.states.add(STATES[status]);message+=" → "+STATES[status];
                if(b.has("昏迷")&&b.has("專注")){b.focusOff();message+=" · 專注結束";}
            }
            if(privateRoll==1)gmInfo(message);else info(message);
        }
        String summary=title+" DC"+dc+" · "+chosen.length+" 位，通過 "+successes+"，失敗 "+(chosen.length-successes);
        if(privateRoll==1)gmInfo(summary);else info(summary);
    }
    void setSkin(Actor a,String text){
        if(text.isEmpty()){a.skin="";return;}
        check(text.length()==21848&&Base64.getDecoder().decode(text).length==16384,"皮膚格式不符");
        String key=UUID.nameUUIDFromBytes(text.getBytes(java.nio.charset.StandardCharsets.US_ASCII)).toString();
        check(skins.containsKey(key)||skins.size()<100,"已達 100 張 Skin，請先清理");
        skins.put(key,text);a.skin=key;
    }
    String checkResult(Actor a,int i,int mode,String text){
        check(i>=0&&i<30&&mode>=-1&&mode<=1,"檢定種類或優劣勢錯誤");
        String label=i<18?SK[i]:AB[i%6]+(i<24?"豁免":"檢定");
        return a.name+" · "+label+"  "+Adventure.plus(d20(i<18?a.skills[i]:i<24?a.saves[i%6]:a.mod[i%6],
            i>=18&&i<24?saveMode(a,i-18,mode):a.mode(mode,false,true)),text).desc();
    }
    void apply(User u,Cmd q){
        try(var fight=Fights.user(this,u.id)){applyHere(u,q);}
    }
    void applyHere(User u,Cmd q){
        fresh.clear();effect=null;
        check(q!=null&&q.op!=null&&q.text!=null&&q.arg!=null&&q.actor!=null&&q.arg.length()<100,"格式不正確");
        issuing=u.id;
        if(party!=null)party.guard(this,u,q);
        Actor a=actors.get(q.actor);boolean own=a!=null&&(governs(u,a)||!secret(a)&&a.owner.equals(u.id));
        int x=q.x,z=q.z,i=q.index,m=q.mode;
        check(x>=-100&&x<=100&&z>=-100&&z<=100&&m>=-1&&m<=1,"範圍錯誤");
        String text=q.text.strip();
        if(q.op.equals("chat")){
            check(i==0||i==1||i==3||i==4&&u.gm,"頻道不可用");
            if(i==0)check(own&&!secret(a),"先選一名自己的公開角色");
            if(i==3)check(u.online.containsKey(q.arg),"對方不在線上");
            String tag=i==0?speaking(u,a):i==4?"主持人":u.name;
            say(i,u.id,i==3?q.arg:"",tag+(i==3?" → "+u.online.get(q.arg):"")+"  "+clean(text,240));return;
        }
        if(q.op.equals("roll")){dice(u,q.arg,u.name+"  "+roll(text,false).desc);return;}
        if(q.op.equals("check")){
            check(own&&i>=0&&i<30,"請選自己的公開角色");
            dice(u,secret(a)?"3":q.arg,checkResult(a,i,m,text));return;
        }
        boolean answering=q.op.equals("saveAnswer")||q.op.equals("saveAll");
        check(answering||q.rev==rev,"戰局已變更，請重新確認");
        if(party!=null&&q.op.equals("passReaction")){
            Opportunity.answered(this,q.actor);rev++;return;
        }
        if(party!=null&&q.op.equals("promptMode")){
            check(u.gm&&(party.lead.isEmpty()||party.lead.equals(u.id)),"僅限本場 DM");
            if(!party.prompts.add(u.id))party.prompts.remove(u.id);
            windows.remove(u.id);rev++;return;
        }
        if(party!=null&&Set.of("autoSave","review","admission","newPage","pageTitle","pageBody","pageSecret","publish","dropPage").contains(q.op)){
            check(u.gm,"請攜帶 DM 手冊");
            if(Set.of("review","autoSave","admission").contains(q.op)){
                var set=q.op.equals("review")?party.review:q.op.equals("autoSave")?party.auto:party.approval;
                if(!set.add(u.id))set.remove(u.id);
            }else party.notes.computeIfAbsent(u.id,k->new Journal()).edit(q.op,q.arg,text);
            rev++;return;
        }
        boolean during=pending!=null;
        if(during)check(answering||u.gm&&Set.of("decide","commit","reject").contains(q.op),"等待主持人裁定，暫停棋局操作");
        if(q.op.equals("undo")){
            check(u.gm&&!history.isEmpty(),"沒有可復原的操作");Opportunity.clear(this);restore(history.removeLast());info("主持人復原上一次棋局操作");rev++;return;
        }
        String old=snapshot(),after;List<Entry> previousLog=new ArrayList<>(log);
        boolean transfer=q.op.equals("scene")||q.op.equals("newScene");
        var prevScenes=transfer?new LinkedHashMap<>(scenes):null;

        try{
            switch(q.op){
                case "saveAnswer","saveAll" -> answerSave(u,q);
                case "portraitPut","portraitClear","portraitSide","cardAsk","cardWithdraw","cardAccept","cardDecline","cardName","cardIntro","cardShare","cardFork" -> roleEdit(u,q,a,text,own);
                case "submit" -> submit(u,text);
                case "requestAction" -> requestAction(u,a,text);
                case "myImport" -> {
                    check(u.gm||party!=null&&!needsReview(u.id),"玩家請先送交 DM 審核");
                    if(party!=null)check(actors.values().stream().filter(b->!b.npc&&b.owner.equals(u.id)).count()<8,"個人角色已達 8 名");
                    var pc=prepare(text,u.id,false);check(!pc.npc,"請選 PC");add(pc,x,z);
                }
                case "withdraw","approve","decline" -> reviewCard(u,q);
                case "prepareSpell" -> {
                    check(own&&i>=0&&i<a.actions.size(),"請選擇自己的法術");
                    check(!order.contains(a.id)||u.gm,"先攻期間請由主持人調整準備清單");
                    Action f=a.actions.get(i);
                    check(f.preparable()&&!f.fixed()&&f.name.equals(q.arg),"法術已更換或不可切換");
                    check(text.equals("on")||text.equals("off"),"準備狀態錯誤");
                    boolean off=text.equals("off");
                    check(f.unprepared()!=off,"準備狀態已更新");
                    f.preparation=off?"off":null;
                    String msg=a.name+(off?" 取消準備 ":" 準備 ")+f.name;
                    if(secret(a)||u.gm&&a.owner.isEmpty())gmInfo(msg);
                    else say(2,a.owner,"gm",msg);
                }
                case "dropFocus" -> {
                    check(own&&a.has("專注"),"請選擇自己仍在專注的角色");
                    a.focusOff();
                    if(!secret(a))info(a.name+" 主動結束專注");
                }
                case "death" -> {
                    check(own&&!secret(a),"請選自己的公開角色");
                    if(order.contains(a.id))check((u.gm||current().equals(a.id))&&!a.deathRolled,"本回合無法再擲死亡豁免");
                    Roll r=d20(0,m),sum=Adventure.plus(r,text);
                    info(a.name+" 死亡豁免 "+sum.desc+" "+a.death(r.total==1||r.total==20?r.total:sum.total>=10?10:2));
                }
                case "rest" -> {
                    check(own&&!secret(a)&&(!a.npc||u.gm),"只能替自己的角色長休");
                    check(!order.contains(a.id),"請先退出先攻，再長休");
                    check(!a.dead,"死亡角色需要先復活");
                    a.resetDeath();a.focusOff();a.hp=a.max;a.temp=0;a.slots=a.cap.clone();
                    a.states.clear();a.timed.clear();for(Action f:a.actions)if(f.slot>0)f.left=f.uses;
                    info(a.title()+" 已長休 · 回復生命和法術位，解除狀態");
                }
                case "inline","custom" -> {
                    check(own&&!secret(a)&&(u.gm||!a.npc&&(!needsReview(u.id)||q.op.equals("inline")&&q.arg.equals("fly"))&&!order.contains(a.id)),"先攻中或審核模式請由 DM 修改");
                    if(q.op.equals("inline"))Adventure.edit(a,q.arg,i,text,u.gm);
                    else{
                        Action f=G.fromJson(text,Action.class);f.validate();
                        if(i<0){check(a.actions.size()<64,"已達 64 項");a.actions.add(f);}
                        else{
                            Action prior=a.actions.get(i);check(prior.name.equals(q.arg),"項目已變更");
                            if(f.uses>=0&&prior.uses>=0)f.left=max(0,f.uses-(prior.uses-prior.left));
                            a.actions.set(i,f);
                        }
                    }
                    say(2,u.id,"gm",u.name+" 編輯 "+a.title()+" · "+(q.op.equals("custom")?a.actions.get(i<0?a.actions.size()-1:i).name:q.arg));
                }
                case "enroll" -> {
                    check(own&&!secret(a)&&order.isEmpty()&&(a.enrolled||a.conscious()&&live.containsKey(a.id)),"請先扮演有 HP 的角色或召喚怪物");
                    check(u.gm||Summons.owned(a,u.id)||a==role(u.id,false),"請先扮演這張卡");
                    if(a.enrolled){a.enrolled=false;info(a.title()+" 取消先攻登記");}
                    else{
                        Roll r=Adventure.plus(d20(a.mod[1],a.mode(m,false,true)),text);
                        a.init=r.total;a.enrolled=true;info(a.title()+" 先攻 "+r.desc);
                    }
                }
                case "beginLive" -> {
                    check(u.gm&&order.isEmpty(),"限 DM 在戰鬥外開始");
                    for(Actor b:actors.values())if(b.enrolled&&(party==null||party.controls(u.id,b))){
                        check(live.containsKey(b.id)&&b.conscious()&&!secret(b),b.title()+" 不在場或無法參戰");
                        b.pilot=playing.entrySet().stream().filter(e->e.getValue().equals(b.id)).map(Map.Entry::getKey).findFirst().orElse("");
                        if(party!=null)Fights.eligible(this,b,u.id);
                        b.enrolled=false;b.resetTurn();order.add(b.id);
                    }
                    check(!order.isEmpty(),"請先讓參戰角色骰先攻");
                    order.sort(comparator());round=1;strict=true;if(party!=null)party.lead=u.id;info("開始戰鬥 · "+actors.get(current()).title());
                }
                case "release" -> {
                    check(u.gm&&a!=null,"限 DM");withdraw(a);info(a.title()+" 已退出先攻");
                }
                case "hero" -> {
                    check(u.gm||!needsReview(u.id),"請在圖鑑送審角色，或請主持人分配");
                    check(party==null&&u.gm||actors.values().stream().filter(t->!t.npc&&t.owner.equals(u.id)).count()<8,"個人角色已達 8 名");
                    check(u.gm||order.stream().noneMatch(k->u.id.equals(actors.get(k).pilot)),"參戰中請先完成遭遇");
                    add(Adventure.blank(text.isBlank()?"":clean(text,24),u.id),x,z);
                }
                case "look" -> {
                    check(own&&!secret(a)&&validSize(i),"無權變更體型或外觀");
                    check(m==0||m==1,"手臂樣式錯誤");
                    a.stature=i;a.slim=m==1;
                    if(!text.isEmpty())setSkin(a,text);
                    else if(q.arg.equals("clear"))a.skin="";
                    info(a.name+" 更新外觀 · "+sizeLabel(i));
                }
                case "skin" -> {
                    check(own,"無權設定");setSkin(a,text);a.slim=i==1;
                }
                case "move","use","castLive","opportunity" -> {
                    boolean reaction=q.op.equals("opportunity");
                    boolean real=q.op.equals("castLive")||reaction;
                    check(own,"請選自己的角色");
                    if(real||q.op.equals("use"))check(i>=0&&i<a.actions.size(),"請重新選擇動作");
                    if(real)check((u.gm&&a.npc||Summons.owned(a,u.id)&&!a.body.isEmpty()||a==role(u.id,u.gm))&&!secret(a),"請先扮演這名角色");
                    if(real&&order.contains(a.id))check(!a.dead,"死亡角色無法行動");
                    boolean locked=real?order.contains(a.id):strict&&!order.isEmpty()&&!u.gm;
                    
                    if(!real&&order.contains(a.id)&&!a.pilot.isEmpty())check(false,"請使用本尊移動和世界瞄準");
                    if(locked)check((reaction||current().equals(a.id)||!q.op.equals("move")&&a.actions.get(i).cost==2)&&a.hp>0&&!a.has("昏迷"),"非本回合或角色無法行動");
                    if(q.op.equals("move")){
                        int cost=max(abs(a.x-x),abs(a.z-z));
                        if(locked)check(!a.has("受束縛")&&cost+a.walked<=a.speed,"無法移動或超出步數");
                        if(!u.gm)check(terrain.clear(a.x,a.z,x,z),"路徑有牆或迷霧，請分段移動");
                        check(!terrain.blocked(x,z)&&(!order.contains(a.id)||!terrain.dark(x,z)),"無法進入該格");
                        boolean wasSecret=secret(a);place(a,x,z);if(!order.isEmpty())a.walked+=cost;
                        if(!wasSecret&&!secret(a))info(a.name+" 移動 "+cost*5+" 呎");
                    }else{
                        check(!locked||!a.spent(reaction?2:a.actions.get(i).cost),"本回合此類動作已用完");
                        Adventure.Cast cast=real?G.fromJson(text,Adventure.Cast.class):null;
                        check(!real||cast!=null,"缺少落點");
                        resolve(a,i,real?a.x:x,real?a.z:z,m,u.online,reaction?"":q.arg,cast,reaction);
                    }
                }
                case "dash","dodge","disengage" -> {
                    check(own&&current().equals(a.id)&&a.conscious()&&!a.spent(0),"需要自己的回合及未使用的動作");
                    check(!a.has("受束縛")&&a.speed+a.fly+a.swim+a.climb>0,"無法移動時不可疾走或閃避");
                    a.spend(0);
                    if(q.op.equals("disengage")){a.disengaged=true;info(a.title()+" 撤離 · 本回合免於借機攻擊");}
                    else if(q.op.equals("dash")){a.dashing=true;info(a.title()+" 疾走 · 本回合移動額度加倍");}
                    else{a.dodging=true;info(a.title()+" 閃避 · 持續至下回合開始");}
                }
                case "next" -> {
                    check(!order.isEmpty()&&(u.gm||u.id.equals(actors.get(current()).owner)),"無權結束回合");
                    actors.get(current()).disengaged=false;endEffects(actors.get(current()));
                    Collections.rotate(order,-1);if(current().equals(leader()))round++;
                    Actor b=actors.get(current());b.resetTurn();info("第 "+round+" 輪 · "+b.name);
                }
                default -> {
                    check(u.gm,"限主持人");
                    switch(q.op){
                        case "group" -> group(q);
                        case "newScene","scene" -> swapScene(text,q.op.equals("newScene"),u);
                        case "newPage","pageTitle","pageBody","pageSecret","publish","dropPage" -> journal.edit(q.op,q.arg,text);
                        case "autoSave" -> {autoSave=!autoSave;info(autoSave?"法術豁免自動擲骰":"法術豁免交給玩家擲骰");}
                        case "review" -> {review=!review;info(review?"動作將先送交主持人裁定":"自動結算已啟用");}
                        case "decide" -> {
                            check(during,"沒有待裁定的行動");
                            check(!pending.waiting(),"請先等玩家擲完豁免");Result row=pending.outcomes.get(i);check(!row.miss,"未命中無需改傷害");row.override=(row.override+1)%4;
                        }
                        case "reject" -> {check(during,"沒有待裁定的行動");pending=null;info("主持人取消該動作，未消耗任何資源");}
                        case "commit" -> commit(u.online);
                        case "paint" -> {
                            int[] corner=nums(text,2,-100,100);terrain.paint(i,x,z,corner[0],corner[1]);
                            for(Actor b:actors.values()){
                                check(!terrain.blocked(b.x,b.z),"牆內有棋子，請先移開");
                                check(!order.contains(b.id)||!terrain.dark(b.x,b.z),"先攻中的角色不可被迷霧覆蓋");
                            }
                        }
                        case "stage" -> {Actor b=Catalog.npc(clean(text,24));b.hidden=true;add(b,x,z);}
                        case "anchor" -> {dim=u.dim;ox=u.x;oy=u.y;oz=u.z;info("戰棋桌已移到主持人腳下");}
                        case "demo" -> sample(u.id,x,z);
                        case "adventure" -> Frost.start(this,u.id);
                        case "npc" -> add(Catalog.npc(clean(text,24)),x,z);
                        case "import" -> add(prepare(text,"",i==1),x,z);
                        case "start" -> {
                            order.clear();
                            for(Actor b:actors.values())if(!secret(b)&&b.hp>0){
                                b.init=d20(b.mod[1],0).total;b.resetTurn();order.add(b.id);
                            }
                            check(!order.isEmpty(),"沒有公開且存活的角色");
                            order.sort(comparator());round=1;info("先攻開始 · "+actors.get(current()).name);
                        }
                        case "stop" -> {round=0;order.clear();for(Actor b:actors.values())if(party==null||party.controls(u.id,b)&&!Fights.elsewhere(this,b.id)){b.pilot="";b.enrolled=false;b.resetTurn();}info("戰鬥結束");}
                        case "admission" -> {requireApproval=!requireApproval;info(requireApproval?"角色須由主持人核准或分配":"開放玩家自建角色");}
                        case "strict" -> {strict=!strict;info(strict?"開啟回合限制":"自由裁定");}
                        default -> {
                            check(a!=null,"先選一名角色");
                            switch(q.op){
                                case "copyNpc" -> {
                                    check(a.npc,"請先選擇 NPC");
                                    Actor copy=G.fromJson(G.toJson(a),Actor.class);
                                    copy.clearWorld();copy.id=id();copy.requester="";copy.hidden=true;copy.owner="";copy.hp=copy.max;copy.temp=copy.init=0;
                                    copy.resetTurn();copy.resetDeath();copy.states.clear();copy.focusOff();
                                    copy.name=clean(text.isEmpty()?a.name:text,24);
                                    add(copy,a.x,a.z);
                                }
                                case "joinCombat" -> {
                                    check(!order.isEmpty()&&!order.contains(a.id),"尚未開戰或已在先攻中");
                                    check(!secret(a)&&a.hp>0,"僅能加入已公開且有生命值的角色");
                                    a.pilot=playing.entrySet().stream().filter(e->e.getValue().equals(a.id)).map(Map.Entry::getKey).findFirst().orElse("");String now=current();if(party!=null)Fights.eligible(this,a,u.id);a.init=Adventure.plus(d20(a.mod[1],m),text).total;a.resetTurn();
                                    order.add(a.id);order.sort(comparator());Collections.rotate(order,-order.indexOf(now));
                                    info(a.name+" 加入戰鬥 · 先攻 "+a.init+"，繼續由 "+actors.get(now).name+" 行動");
                                }
                                case "remove" -> {withdraw(a);actors.remove(a.id);if(!secret(a))info("移除棋子");}
                                case "hide" -> {check(!order.contains(a.id),"請先結束先攻");a.hidden=!a.hidden;if(!secret(a))info(a.name+" 現身");}
                                case "owner" -> {check(u.online.containsKey(q.arg)||q.arg.isEmpty(),"對方不在線上");a.owner=q.arg;a.keeper=u.id;a.requester="";}
                                case "rename" -> a.name=clean(text,24);
                                case "team" -> a.team=a.team==0?1:0;
                                case "hp" -> {int d=n(text,-9999,9999);if(d<0){
                                    boolean focusing=a.has("專注");String outcome=a.hurt(-d);
                                    if(focusing&&!secret(a))info(a.name+" · 主持人扣血 "+(-d)+" · "+outcome);
                                }else{a.heal(d);}}
                                case "stats" -> {int[] p=nums(text,5,0,9999);check(p[0]>0&&p[1]<=p[0]&&p[2]<=60&&p[3]<=100,"數值超出範圍");a.max=p[0];a.hp=p[1];a.ac=p[2];a.speed=p[3];a.temp=p[4];if(a.hp>0){a.resetDeath();a.states.remove("昏迷");}else a.focusOff();}
                                case "mod" -> {Arrays.fill(a.scores,0);a.mod=nums(text,6,-30,50);for(int j=0;j<18;j++)a.skills[j]=a.mod[ATTR[j]];}
                                case "saves" -> a.saves=nums(text,6,-30,50);
                                case "skills" -> a.skills=nums(text,18,-30,50);
                                case "slots" -> {int[] p=nums(text,9,0,99);if(!Arrays.equals(p,Arrays.copyOfRange(a.cap,1,10)))Profession.manual(a);System.arraycopy(p,0,a.cap,1,9);a.slots=a.cap.clone();}
                                case "slotEdit" -> {
                                    check(i>0&&i<=9,"請指定 1 至 9 環");
                                    int[] p=nums(text,2,0,99);check(p[0]<=p[1],"剩餘法術位不可超過上限");
                                    if(a.cap[i]!=p[1])Profession.manual(a);a.slots[i]=p[0];a.cap[i]=p[1];
                                }
                                case "spellStep" -> {
                                    check(i>=0&&i<a.actions.size(),"請重新選擇法術");
                                    Action spell=a.actions.get(i);
                                    check(spell.slot>0&&spell.slot<9&&spell.kind!=5,"僅能設定 1–8 環數值法術");
                                    check(spell.name.equals(q.arg),"法術已更換，請重新選擇");
                                    spell.perLevel=text.isBlank()||text.equals("0")?null:text.toLowerCase(Locale.ROOT);
                                    Casting.validate(spell);
                                }
                                case "sheetLevel" -> {check(i>=0&&i<6,"施法能力錯誤");Profession.level(a,n(text,1,20));a.casting=i;}
                                case "sheetScore" -> {
                                    check(i>=0&&i<6,"能力編號錯誤");int score=n(text,1,30);
                                    int value=floorDiv(score-10,2),diff=value-a.mod[i];
                                    a.scores[i]=score;a.mod[i]=value;a.saves[i]+=diff;
                                    for(int j=0;j<18;j++)if(ATTR[j]==i)a.skills[j]+=diff;
                                    check(a.saves[i]>=-30&&a.saves[i]<=99&&Arrays.stream(a.skills).allMatch(z1->z1>=-30&&z1<=99),"加值超出範圍");
                                }
                                case "give" -> {check(a.actions.size()<64,"動作已滿");Action f=G.fromJson(text,Action.class);f.validate();a.actions.add(f);}
                                case "forget" -> a.actions.remove(i);
                                case "edit" -> {Action f=G.fromJson(text,Action.class);f.validate();a.actions.set(i,f);}
                                case "status" -> {
                                    String st=STATES[i];
                                    if(st.equals("專注")&&!a.has(st))check(a.conscious(),"昏迷或 0 HP 時無法開始專注");
                                    if(a.has(st)){a.states.remove(st);a.timed.removeIf(e->e.state.equals(st));if(st.equals("專注"))a.focusOff();}
                                    else a.states.add(st);
                                    if(a.has("昏迷")&&a.has("專注")){a.focusOff();if(!secret(a))info(a.name+" 昏迷，專注結束");}
                                }
                                case "res" -> {String t=TYPES[i];if(a.res.remove(t))a.immune.add(t);else if(a.immune.remove(t))a.weak.add(t);else if(!a.weak.remove(t))a.res.add(t);}
                                default -> throw new IllegalArgumentException("未知操作");
                            }
                            if(!secret(a)&&!Set.of("remove","copyNpc","joinCombat").contains(q.op))info("主持人 · "+a.name+" "+switch(q.op){
                                case "status" -> STATES[i]+(a.has(STATES[i])?" 生效":" 結束");
                                case "hp","stats" -> "HP "+a.hp+"/"+a.max+" 臨時 "+a.temp;
                                case "slotEdit" -> i+"環法術位 "+a.slots[i]+"/"+a.cap[i];
                                case "spellStep" -> a.actions.get(i).name+" · "+(a.actions.get(i).perLevel==null?"升環效果另判":"每環 +"+a.actions.get(i).perLevel);
                                case "give" -> "取得 "+a.actions.getLast().name;default -> "資料更新";});
                        }
                    }
                }
            }
            pruneEffects("");
            Set<Long> occupied=new HashSet<>();
            for(Actor b:actors.values())if(!secret(b))check(occupied.add((long)Terrain.cell(b.x,b.z)),"現身位置重疊，請先移動幕後棋子");
            after=snapshot();check(after.getBytes(java.nio.charset.StandardCharsets.UTF_8).length<360000,"棋局資料已滿，請精簡動作");
        }catch(RuntimeException bad){restore(old);if(transfer)scenes=prevScenes;log=previousLog;fresh.clear();effect=null;throw bad;}
        if(party!=null){
            if(q.op.equals("opportunity"))Opportunity.answered(this,q.actor);
            if(Set.of("beginLive","next","stop","undo").contains(q.op)||order.isEmpty())Opportunity.clear(this);
            if(q.op.equals("beginLive"))party.lead=u.id;
            if(order.isEmpty())party.lead="";
        }
        if(during&&pending==null&&!q.op.equals("reject")&&history.isEmpty()){
            JsonObject prior=JsonParser.parseString(old).getAsJsonObject();prior.remove("pending");history.addLast(prior.toString());
        }
        if(transfer)history.clear();
        else if(!during&&!old.equals(after)){history.addLast(old);if(history.size()>15)history.removeFirst();}
        else if(q.op.equals("reject")&&!history.isEmpty())history.removeLast();
        if(!others.isEmpty())history.clear();
        if(!old.equals(after)||transfer||q.op.equals("use")||q.op.equals("castLive"))rev++;
    }
    Comparator<String> comparator(){return Comparator.<String>comparingInt(k->actors.get(k).init).reversed().thenComparing(k->k);}
    String leader(){return order.stream().min(comparator()).orElse("");}
}
