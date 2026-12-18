package star;
import java.nio.file.*;
import java.util.*;
/** Run write on the preceding production JAR and read on this build, in an empty test directory. */
public class WorldBridge {
    public static void main(String[] args)throws Exception{
        Path home=Path.of(args[1]);
        if(args[0].equals("write")){
            Files.createDirectory(home);
            Table t=new Table();t.enableParty();
            t.party.dm.put("a","dm");t.party.bans.put("a",new HashSet<>(List.of("b")));
            var a=Catalog.hero("雪羽","a");a.fly=8;t.add(a,0,0);
            var b=Catalog.hero("晴霜","a");t.add(b,1,0);
            t.playing.put("a",b.id);
            Storage.save(home,t);return;
        }
        Table t=Storage.load(home);t.enableParty();
        if(t.schema!=10||t.actors.size()!=2||!t.party.trusts("a","dm")||!t.party.blocked("a","b")
            ||t.actors.firstEntry().getValue().fly!=8||!t.actors.lastEntry().getValue().name.equals("晴霜")||!t.playing.isEmpty())
            throw new AssertionError("party migration");
        System.out.println("QA two cards, session reset, consent, block and flight OK");
    }
}
