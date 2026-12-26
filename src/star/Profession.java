package star;

import java.util.*;
import static star.Table.*;

/** Compact, validated class choices. An empty string is an unassigned legacy
 * character. Never infer a class by parsing free-form biography text. */
final class Profession {
    private Profession(){}
    enum Rate {FULL, HALF, ARTIFICER, THIRD, NONE, MANUAL}
    enum Job {
        WIZARD("法師",Rate.FULL,3), SORCERER("術士",Rate.FULL,5),
        CLERIC("牧師",Rate.FULL,4), DRUID("德魯伊",Rate.FULL,4),
        BARD("吟遊詩人",Rate.FULL,5), WARLOCK("魔契師",Rate.MANUAL,5),
        PALADIN("聖騎士",Rate.HALF,5), RANGER("遊俠",Rate.HALF,4),
        FIGHTER("戰士",Rate.NONE,-1), ROGUE("遊蕩者",Rate.NONE,-1),
        BARBARIAN("野蠻人",Rate.NONE,-1), MONK("武僧",Rate.NONE,-1),
        KNIGHT("戰士・奧法騎士",Rate.THIRD,3), TRICKSTER("遊蕩者・詭術師",Rate.THIRD,3),
        ARTIFICER("奇械師",Rate.ARTIFICER,3), OTHER("自訂職業",Rate.MANUAL,-1);

        final String label;
        final Rate rate;
        final int ability;
        Job(String label,Rate rate,int ability){this.label=label;this.rate=rate;this.ability=ability;}
        Job base(){return this==KNIGHT?FIGHTER:this==TRICKSTER?ROGUE:this;}
        int minimum(){return rate==Rate.THIRD?3:1;}
        String id(){return name().toLowerCase(Locale.ROOT);}
        static Job identify(String name){
            for(Job job:values())if(job.name().equalsIgnoreCase(name)||job.label.equals(name))return job;
            return switch(name){
                case "契術師","邪術師","邪术师"->WARLOCK;
                case "工匠","煉金術師","奇械师"->ARTIFICER;
                case "盜賊","遊蕩者","游荡者"->ROGUE;
                case "戰士","战士"->FIGHTER;
                case "圣骑士","聖武士","圣武士"->PALADIN;
                case "游俠","游侠"->RANGER;
                case "法师"->WIZARD;
                case "术士"->SORCERER;
                case "牧师"->CLERIC;
                case "德鲁伊"->DRUID;
                case "吟游诗人"->BARD;
                case "野蛮人"->BARBARIAN;
                default->OTHER;
            };
        }
    }
    record Career(Job job,int level){}
    record Plan(boolean modern,boolean automatic,List<Career> classes){
        Plan {
            classes=List.copyOf(classes);
            check(!classes.isEmpty()&&classes.size()<=Job.values().length,"請先選擇職業");
            Set<Job> seen=EnumSet.noneOf(Job.class);
            int sum=0;
            for(Career item:classes){
                check(seen.add(item.job.base()),"職業重複，請直接調整等級");
                check(item.level>=item.job.minimum()&&item.level<=20,"職業等級不符");
                check(!automatic||item.job.rate!=Rate.MANUAL,"魔契師或自訂職業請保留手填法術位");
                sum+=item.level;
            }
            check(sum<=20,"職業合計不可超過 20 級");
        }
        int total(){return classes.stream().mapToInt(Career::level).sum();}
        int ability(){return classes.stream().mapToInt(c->c.job.ability).filter(i->i>=0).findFirst().orElse(-1);}
        String encode(){
            var join=new StringJoiner(",",(automatic?"A":"M")+(modern?"24|":"14|"),"");
            for(var c:classes)join.add(c.job.id()+":"+c.level);
            return join.toString();
        }
        int casterLevel(){
            // One source of spellcasting uses its own class progression even
            // when the character also has non-casting classes.
            int sources=0,full=0,half=0,third=0,solo=0;
            for(var c:classes){
                int n=c.level;
                switch(c.job.rate){
                    case FULL -> {full+=n;solo=n;}
                    case HALF -> {
                        if(!modern&&n==1)continue;
                        half+=n;solo=(n+1)/2;
                    }
                    case ARTIFICER -> {full+=(n+1)/2;solo=(n+1)/2;}
                    case THIRD -> {third+=n/3;solo=(n+2)/3;}
                    default -> {continue;}
                }
                sources++;
            }
            return sources<=1?solo:full+(half+(modern?1:0))/2+third;
        }
        int[] capacity(){
            check(automatic,"手填角色保留既有法術位");
            String row=PROGRESSION[casterLevel()];
            int[] result=new int[10];
            for(int i=0;i<row.length();i++)result[i+1]=row.charAt(i)-'0';
            return result;
        }
    }
    // Each digit gives the number of slots at spell levels 1 upwards.
    private static final String[] PROGRESSION={
        "","2","3","42","43","432","433","4331","4332","43331","43332",
        "433321","433321","4333211","4333211","43332111","43332111",
        "433321111","433331111","433332111","433332211"
    };
    static Plan decode(String raw){
        check(raw!=null&&raw.length()<=200&&raw.length()>=7&&Set.of("A14|","A24|","M14|","M24|").contains(raw.substring(0,4)),"職業格式錯誤");
        var items=new ArrayList<Career>();
        for(String item:raw.substring(4).split(",",-1)){
            String[] parts=item.split(":",-1);
            check(parts.length==2&&parts[1].matches("[1-9][0-9]?"),"請輸入 1 至 20 的整數");
            Job j=Arrays.stream(Job.values()).filter(k->k.id().equals(parts[0])).findFirst().orElseThrow(()->new IllegalArgumentException("無法識別職業"));
            items.add(new Career(j,n(parts[1],1,20)));
        }
        return new Plan(raw.charAt(1)=='2',raw.charAt(0)=='A',items);
    }
    static void validate(Actor a){
        check(a.profession!=null,"職業資料錯誤");
        if(a.profession.isEmpty())return;
        Plan p=decode(a.profession);
        check(!a.npc&&a.level==p.total(),"職業合計與角色等級不符");
        check(!p.automatic||Arrays.equals(a.cap,p.capacity()),"職業與自動法術位不符");
    }
    static String describe(Actor a){
        if(a.profession.isEmpty())return "";
        var names=new StringJoiner("／");
        for(var c:decode(a.profession).classes)names.add(c.job.label+" "+c.level);
        return names.toString();
    }
    static void manual(Actor a){
        if(a.profession.startsWith("A"))a.profession="M"+a.profession.substring(1);
    }
    static int remaining(int cap,int left,int newCap){
        return Math.clamp(newCap-(cap-left),0,newCap);
    }
    static void apply(Actor a,String raw){
        check(!a.npc,"怪物請直接編輯數值");
        // Removing the last class keeps any custom or expended slots intact.
        if(raw!=null&&raw.matches("none:(?:[0-9]|1[0-9]|20)")){
            a.level=n(raw.substring(5),0,20);a.profession="";return;
        }
        Plan p=decode(raw);
        if(p.automatic){
            int[] newCap=p.capacity(),left=a.slots.clone();
            for(int i=1;i<=9;i++)left[i]=remaining(a.cap[i],a.slots[i],newCap[i]);
            a.cap=newCap;a.slots=left;
        }
        if(a.casting==-1)a.casting=p.ability();
        a.level=p.total();a.profession=p.encode();
    }
    static void level(Actor a,int newLevel){
        check(newLevel>=0&&newLevel<=20,"等級須在 0 到 20 之間");
        if(a.profession.isEmpty()||newLevel==a.level){a.level=newLevel;return;}
        Plan p=decode(a.profession);
        check(p.classes.size()==1,"請到「職業 Lv」調整各兼職的等級");
        check(newLevel>0,"要清除職業請到「職業 Lv」移除");
        var updated=new Career(p.classes.getFirst().job,newLevel);
        apply(a,new Plan(p.modern,p.automatic,List.of(updated)).encode());
    }
    static void fromBuilder(Actor a,String name,String book,String subclass){
        Job job=Job.identify(name);
        if(a.level>=3){
            if(job==Job.FIGHTER&&Set.of("eldritch knight","奧法騎士","奥法骑士").contains(subclass.toLowerCase(Locale.ROOT)))job=Job.KNIGHT;
            if(job==Job.ROGUE&&Set.of("arcane trickster","詭術師","诡术师").contains(subclass.toLowerCase(Locale.ROOT)))job=Job.TRICKSTER;
        }
        var classes=List.of(new Career(job,a.level));
        boolean modern=book.equalsIgnoreCase("XPHB")||book.equalsIgnoreCase("dnd2024");
        boolean auto=job.rate!=Rate.MANUAL;
        if(auto){
            int[] computed=new Plan(modern,true,classes).capacity();
            // An explicit non-standard table takes precedence over defaults.
            if(Arrays.stream(a.cap).allMatch(n->n==0)||Arrays.equals(computed,a.cap))a.cap=computed;
            else auto=false;
        }
        a.profession=new Plan(modern,auto,classes).encode();
    }
}
