package star;

import java.nio.file.*;
import java.util.*;
import static star.Table.*;

/** Optional offline integration check. No third-party data is included in the project. */
class CastingProbe {
    public static void main(String[] args)throws Exception{
        var book=SourceBook.load(Path.of(args[0]));
        int auto=0,scaled=0,total=0;var seen=new HashSet<String>();
        for(var r:book.rows)if(r.kind().equals("spell")){
            total++;
            var f=CharBuilder.action(r,3,4,7);f.validate();
            if(f.kind!=5)auto++;
            if(f.perLevel!=null){
                scaled++;
                for(int i=f.slot;i<=9;i++)Formula.action(Casting.dice(f,i),f.kind==0);
            }
            if(Set.of("PHB","XPHB").contains(r.book())&&Set.of("Fireball","Cure Wounds","Healing Word","Guiding Bolt").contains(r.name())){
                String next=Casting.dice(f,f.slot+1);
                System.out.println(r.book()+" "+r.name()+" "+f.dice+" -> "+next+" / "+f.kind);
                if(f.perLevel!=null)seen.add(r.book()+" "+r.name());
                if(r.name().equals("Fireball")&&!next.equals("9d6"))throw new AssertionError(r.book());
            }
        }
        System.out.println("Cached spell rows="+total+" auto="+auto+" linear scaling="+scaled+" examples="+seen.size());
    }
}
