package star;
import static star.Table.*;
import java.util.Locale;

/** A negative channel leaves vanilla input untouched. */
record ChatRoute(int channel,String body) {
    static ChatRoute parse(String raw,int current,boolean gm){
        String s=raw.strip(), low=s.toLowerCase(Locale.ROOT);
        if(s.isEmpty())return new ChatRoute(-1,s);
        String[] names={"/ic","/ooc","/r","/roll","/narrate"};
        for(int k=0;k<names.length;k++){
            String p=names[k];
            if((low.equals(p)||low.startsWith(p+" "))&&(k!=4||gm))
                return new ChatRoute(k==3?2:k,s.substring(p.length()).strip());
        }
        if(s.startsWith("/")||current!=0&&current!=1&&!(current==4&&gm))current=-1;
        return new ChatRoute(current,s);
    }
    static String actor(View v,String chosen){
        String id=v.playing.getOrDefault(v.me,chosen);
        Actor a=v.get(id);
        return v.can(a)&&!v.obscured(a)?id:"";
    }
    static boolean report(Entry e,String me,int filter){
        if(e.channel()!=2)return false;
        return switch(filter){
            case 0 -> true;
            case 1 -> me.equals(e.from());
            case 2 -> e.to()!=null&&!e.to().isEmpty();
            default -> false;
        };
    }
    static boolean visible(int filter,int channel){
        return filter<0||filter==channel||filter==0&&channel==4||channel==3;
    }
}
