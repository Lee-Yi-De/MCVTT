package star;
import java.nio.file.*;
import java.util.Arrays;
import static star.Table.*;

/** Offline read-only input. Migrations and saves take place exclusively in a temporary test world. */
class LegacyWorldProbe {
    public static void main(String[] args)throws Exception{
        Path input=Path.of(args[0]);
        byte[] bytes=Files.readAllBytes(input);
        int schema=com.google.gson.JsonParser.parseString(Files.readString(input)).getAsJsonObject().get("schema").getAsInt();
        Path sandbox=Files.createTempDirectory("mcvtt-check");
        try{
            Path campaign=sandbox.resolve("campaign.json");
            Files.write(campaign,bytes);
            Table t=Storage.load(sandbox);
            if(t.schema!=10||!Arrays.equals(bytes,Files.readAllBytes(sandbox.resolve("campaign-schema"+schema+".original.json"))))throw new AssertionError("backup");
            if(schema==7){
                int count=t.actors.size();
                t.enableParty();
                if(t.party==null||!t.order.isEmpty()||t.pending!=null||t.actors.size()!=count)throw new AssertionError("consent migration");
                System.out.println("Pre-consent encounter released, actor count preserved");
            }
            String before=G.toJson(t);
            Storage.save(sandbox,t);
            Table out=Storage.load(sandbox);
            if(!G.fromJson(before,com.google.gson.JsonObject.class).equals(G.fromJson(G.toJson(out),com.google.gson.JsonObject.class)))throw new AssertionError("round trip");
            if(!Arrays.equals(bytes,Files.readAllBytes(input)))throw new AssertionError("source changed");
            System.out.println("Schema "+schema+" -> 10, exact backup, unchanged input, identical reload. Actors="+out.actors.size()+", actions="+out.actors.values().stream().mapToInt(a->a.actions.size()).sum()+", log="+out.log.size());
        }finally{
            try(var files=Files.list(sandbox)){for(var p:files.toList())Files.delete(p);}
            Files.delete(sandbox);
        }
    }
}
