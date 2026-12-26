package qa;
import net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint;
import net.minecraft.SharedConstants;
import net.minecraft.Bootstrap;
import net.minecraft.recipe.Recipe;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.nio.file.*;
import net.minecraft.registry.*;
import net.minecraft.util.Identifier;
import java.util.*;
public final class Check implements PreLaunchEntrypoint{
 public void onPreLaunch(){
  try{
   SharedConstants.createGameVersion();
   Bootstrap.initialize();
   star.MovementCheck.run();
   Class.forName("star.ActionEditor",false,getClass().getClassLoader());
   Class.forName("star.ActionEditor$Choices",false,getClass().getClassLoader());
   Class<?> cls=Class.forName("star.Host");
   ((net.fabricmc.api.ModInitializer)cls.getConstructor().newInstance()).onInitialize();
   star.AlbumCheck.run();
   star.ManualCheck.run();
   star.HomeCheck.run();
   star.SpellCheck.run();
   star.HandbookCheck.run();
   Class.forName("net.minecraft.class_3222",false,getClass().getClassLoader());
   for(String n:List.of("star.Opportunity","star.ReactionDialog","star.Fights","star.Fights$Seat","star.ReportScreen","star.MonsterView","star.ZoneScreen","star.ZoneChat","net.minecraft.class_922","net.minecraft.class_338","net.minecraft.class_408","star.Client","star.CharacterSheet","star.RollDialog","star.Aim","star.Handbook","star.Trail","star.WalkGrid","star.March","star.AimPanel","star.QuickActions","star.Guide","star.Survival","net.minecraft.class_743","net.minecraft.class_1657"))
      Class.forName(n,false,getClass().getClassLoader());
   System.out.println("QA mixins and main registered");
   int count=0;
   for(Path p:Files.list(Path.of("../../../resources/data/startable/recipe")).sorted().toList()){
     var json=JsonParser.parseString(Files.readString(p));
     var r=Recipe.CODEC.parse(JsonOps.INSTANCE,json).getOrThrow();
     if(!p.endsWith("copy_card.json")){
       var id=Identifier.of(json.getAsJsonObject().getAsJsonObject("result").get("id").getAsString());
       if(!Registries.ITEM.containsId(id))throw new AssertionError(id);
     }
     System.out.println("QA "+p.getFileName()+" "+r.getClass().getName());count++;
   }
   if(count!=12)throw new AssertionError(count);
   System.out.println("QA PASSED"); System.exit(0);
  }catch(Throwable e){e.printStackTrace();System.exit(1);}
 }
}
