package star;
import java.nio.file.*;
import static star.Zones.*;
import static star.Table.*;
public class RoomBridge {
    public static void main(String[] args)throws Exception{
        Path root=Path.of(args[1]);
        if(args[0].equals("write")){
            Files.createDirectory(root);
            var t=new Table();t.enableParty();t.party.dm.put("a","dm");
            t.zones.create("a","Alice","小酒館",new Cell("world",-1,0),new Cell("world",1,1));
            Actor actor=Catalog.hero("霜","a");t.add(actor,0,0);actor.travel=2.25;actor.pilot="a";actor.reaction=true;
            t.order.add(actor.id);t.round=4;t.party.lead="dm";Storage.save(root,t);return;
        }
        var t=Storage.load(root);var a=t.actors.get(t.current());
        if(!t.zones.list("b",new Cell("world",0,1),null).zones().getFirst().name().equals("小酒館")
            ||a.travel!=2.25||!a.reaction||t.round!=4||!t.party.lead.equals("dm")||!a.pilot.equals("a"))
            throw new AssertionError("encounter and zone continuity");
        System.out.println("QA region, leader, pilot, round, travel and reaction OK");
    }
}
