package star;
import java.util.*;
import java.nio.file.*;
import static star.Table.*;
class ArchiveProbe {
    public static void main(String[] args)throws Exception{
        if(args[0].equals("net")){System.out.println("NET "+SourceBook.fetch(Ranges.PARTS[0]).rows.size());return;}
        var p=Path.of(args[0]);var raw=Files.readAllBytes(p);var all=new SourceBook();
        for(var part:Ranges.PARTS){
            var book=SourceBook.unpack(part,Arrays.copyOfRange(raw,part.start(),part.end()+1));
            System.out.println(part.label()+" "+book.rows.size()+" skipped="+book.skipped+" duplicates="+book.duplicates);
            all=all.merge(book);
        }
        var full=SourceBook.read(p);
        if(!full.hashes.equals(all.hashes))throw new AssertionError("range mismatch");
        int npc=0,manual=0,auto=0,failed=0;
        var draft=new CharBuilder();draft.level=5;
        for(var r:all.rows)try{
            if(r.kind().equals("monster")){CharBuilder.monster(r);npc++;continue;}
            var f=draft.convert(r);f.validate();
            if(r.kind().equals("spell")){
                if(f.kind==5)manual++;else auto++;
                if(r.book().equals("XPHB")&&Set.of("Burning Hands","Lightning Bolt","Healing Word","Fireball","Fire Bolt").contains(r.name()))System.out.println(r.name()+" "+f.kind+" "+f.dice+" shape "+f.shape+" size "+f.size+" range "+f.range);
            }
        }catch(Exception ex){if(failed++<3)System.out.println("ERR "+r.kind()+" "+r.name()+" "+ex);}
        var dest=Files.createTempFile("starcheck",".gz");
        try{
            full.save(dest);var check=SourceBook.load(dest);if(!check.hashes.equals(full.hashes))throw new AssertionError("cache");
            System.out.println("CACHE "+Files.size(dest));
        }finally{Files.deleteIfExists(dest);}
        System.out.println("TOTAL "+full.rows.size()+" skipped "+full.skipped+" duplicate "+full.duplicates+" npc "+npc+" spells "+auto+" auto + "+manual+" manual errors "+failed);
        if(failed>0)throw new AssertionError();
    }
}
