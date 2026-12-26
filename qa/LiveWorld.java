package star;
import net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint;
import net.minecraft.SharedConstants;
import net.minecraft.Bootstrap;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.*;
import net.minecraft.network.*;
import net.minecraft.network.packet.c2s.common.SyncedClientOptions;
import net.minecraft.server.network.*;
import net.minecraft.resource.*;
import net.minecraft.test.*;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.GameMode;
import net.minecraft.world.GameRules;
import net.minecraft.world.level.storage.LevelStorage;
import java.util.*;
import java.nio.file.*;
import com.mojang.authlib.GameProfile;

public class LiveWorld implements PreLaunchEntrypoint {
 static void ok(boolean b,String s){if(!b)throw new AssertionError(s);System.out.println("QA world PASS "+s);}
 static void summon(TestServer server,ServerPlayerEntity p)throws Exception{
    var world=server.getOverworld();
    for(int z=-1;z<=10;z++)for(int x=-2;x<=2;x++)
       world.setBlockState(new BlockPos(x,70,z),net.minecraft.block.Blocks.STONE.getDefaultState());
    String id=p.getUuidAsString();
    p.refreshPositionAndAngles(.5,71,.5,0,-75);
    var u=Persona.user(p,Map.of(id,"local"));
    var t=Host.table=new Table();t.enableParty();
    var a=Adventure.blank("光羽",id);a.hp=a.max=12;
    Profession.apply(a,"A24|wizard:3");
    var spell=Catalog.act("召喚夥伴",5,5,0,1,"0",0,1,-1);spell.section="spell";
    a.actions.add(spell);t.add(a,0,0);t.play(u,a.id,a.id);
    ok(!u.gm(),"player has no DM book");
    for(int i=0;i<Summons.FORMS.length;i++){
        var q=new Table.Cmd("companion",t.rev,a.id,i,0,0,0,spell.name,"1");
        if(i==0){
            try{Summons.cast(t,u,q,ally->Survival.place(p,ally));throw new AssertionError("sky accepted");}
            catch(IllegalArgumentException expected){
                ok(expected.getMessage().contains("12")&&a.slots[1]==4&&t.actors.size()==1,"sky rejected, no slot spent");
            }
            p.refreshPositionAndAngles(.5,71,.5,0,30);
        }
        var ally=Summons.cast(t,u,q,pet->Survival.place(p,pet));
        Entity entity=Survival.body(server,ally);
        ok(entity!=null&&entity.getType()==Survival.modelFor(Summons.FORMS[i])&&entity.getBlockY()==71&&t.actors.size()==2,
            "placed companion "+Summons.FORMS[i]+" on test platform");
        var start=Survival.spot(entity);
        Route.validate(t,u,ally,List.of(start,start.offset(0,0,1)),start);
        ok(Summons.owned(ally,id)&&a.slots[1]==3-i,"owner route and slot spent");
        entity.discard();ally.body="";
    }
    // Use the same hand-bound command as a sneak + right click.
    var inv=p.getInventory();
    var linked=new ItemStack(RoleCard.ITEM);
    inv.setStack(0,linked);inv.selectedSlot=0;
    var pet=Summons.find(t.actors.values(),id);
    RoleCard.link(linked,pet.id);
    Survival.summon(p,new Table.Cmd("summon",t.rev,pet.id,0,0,0,0,"",""));
    var body=Survival.body(server,pet);
    ok(body!=null&&a.slots[1]==0,"hand-held companion card can place the same ally without a second cast");
    Host.handle(p,Table.G.toJson(new Table.Cmd("recall",t.rev,pet.id,0,0,0,0,"","")));
    ok(body.isRemoved()&&pet.body.isEmpty(),"owner recall through Host.handle");
    var monster=Catalog.npc("霧牙狼");t.issuing=id;t.add(monster,1,0);
    RoleCard.link(linked,monster.id);
    var packet=new Table.Cmd("summon",t.rev,monster.id,0,0,0,0,"","");
    try{Survival.summon(p,packet);throw new AssertionError("monster without DM book");}
    catch(IllegalArgumentException expected){ok(monster.body.isEmpty(),"ordinary monster still needs a DM book");}
    inv.setStack(8,new ItemStack(Guide.DM));Survival.summon(p,packet);
    var wolf=Survival.body(server,monster);
    ok(wolf!=null&&wolf.isAlive(),"DM monster stays alive after ENTITY_LOAD");
    p.refreshPositionAndAngles(.5,71,.5,0,48);
    var oldPos=wolf.getPos();Survival.summon(p,new Table.Cmd("summon",t.rev,monster.id,0,0,0,0,"",""));
    ok(wolf==Survival.body(server,monster)&&!wolf.getPos().equals(oldPos),"same DM card moves the original entity");
    wolf.discard();monster.body="";inv.removeStack(0);inv.removeStack(8);
    t.apply(u,new Table.Cmd("inline",t.rev,a.id,0,0,0,0,"A24|wizard:20","profession"));
    ok(a.level==20&&a.cap[9]==1&&a.slots[1]==0,"20th-level wizard keeps spent slots");
    t.apply(u,new Table.Cmd("rest",t.rev,a.id,0,0,0,0,"",""));
    ok(a.slots[1]==4&&a.slots[9]==1,"owner rest refills slots");
    Storage.save(Host.folder,t);
    Table loaded=Storage.load(Host.folder);
    ok(loaded.actors.get(a.id).profession.equals("A24|wizard:20")&&Summons.find(loaded.actors.values(),id).id.equals(pet.id),"wizard progression and companion link survived disk save");
 }
 public void onPreLaunch(){
   try{
    SharedConstants.createGameVersion();Bootstrap.initialize();
    new Host().onInitialize();
    var repo=LevelStorage.create(Files.createDirectory(Path.of("saves")));
    var ses=repo.createSession("local_album");
    var packs=VanillaDataPackProvider.createManager(ses);
    var task=new TestFunction("album","isolated","isolated",1,0L,true,c->{});
    TestServer server=TestServer.create(Thread.currentThread(),ses,packs,List.of(task),new BlockPos(0,64,0));
    ok(server.setupServer(),"TestServer boot");
    var world=server.getOverworld();
    Host.folder=Files.createDirectory(Path.of("recordings"));
    for(boolean keep:new boolean[]{false,true}){
      world.getGameRules().get(GameRules.KEEP_INVENTORY).set(keep,server);
      GameProfile profile=new GameProfile(UUID.randomUUID(),"LocalQA"+keep);
      ServerPlayerEntity player=server.getPlayerManager().createPlayer(profile,SyncedClientOptions.createDefault());
      player.networkHandler=new ServerPlayNetworkHandler(server,new ClientConnection(NetworkSide.SERVERBOUND),player,ConnectedClientData.createDefault(profile,false));
      world.onPlayerConnected(player);player.changeGameMode(GameMode.SURVIVAL);
      if(!keep)summon(server,player);
      var inv=player.getInventory();
      int[] places={2,18,PlayerInventory.OFF_HAND_SLOT};
      for(int index:places){
         ItemStack card=new ItemStack(RoleCard.ITEM);RoleCard.link(card,"qa"+index);
         ItemStack album=new ItemStack(CardAlbum.ITEM);CardAlbum.write(album,List.of(card));
         inv.setStack(index,album);
      }
      inv.setStack(3,new ItemStack(Items.STONE,3));inv.setStack(4,new ItemStack(RoleCard.ITEM));
      player.kill();
      ok(!player.isAlive(),"player killed, keepInventory="+keep);
      int alb=0,cards=0,stone=0;
      for(var e:world.iterateEntities())if(e instanceof ItemEntity item){
        var s=item.getStack();if(s.isOf(CardAlbum.ITEM))alb++;
        if(s.isOf(RoleCard.ITEM))cards++;if(s.isOf(Items.STONE))stone+=s.getCount();
      }
      System.out.println("QA world drops "+alb+" "+cards+" "+stone);
      ok(alb==0&&cards==1&&stone==3,"only loose card + stone dropped across both trials");
      ServerPlayerEntity fresh=server.getPlayerManager().respawnPlayer(player,false,Entity.RemovalReason.KILLED);
      ok(fresh!=player&&fresh.isAlive(),"new living ServerPlayerEntity");
      var post=fresh.getInventory();
      for(int index:places)ok(CardAlbum.contains(post.getStack(index),"qa"+index),"linked card survived slot "+index);
      ok(post.count(CardAlbum.ITEM)==3,"exactly three albums");
      ok(post.count(Items.STONE)==(keep?3:0)&&post.count(RoleCard.ITEM)==(keep?1:0),"normal drops respect gamerule");
    }
    System.out.println("QA WORLD PASS");System.exit(0);
   }catch(Throwable t){t.printStackTrace();System.exit(1);}
 }
}
