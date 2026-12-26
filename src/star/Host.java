package star;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.fabricmc.fabric.api.networking.v1.*;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.io.IOException;
import java.util.*;
import static star.Table.*;

public final class Host implements ModInitializer {
    public record Wire(String data) implements CustomPayload {
        static final Id<Wire> ID=new Id<>(Identifier.of("startable","board_v23"));
        static final PacketCodec<RegistryByteBuf,Wire> CODEC=PacketCodec.ofStatic(
            (b,w)->b.writeByteArray(w.data.getBytes(StandardCharsets.UTF_8)),
            b->new Wire(new String(b.readByteArray(850000),StandardCharsets.UTF_8)));
        public Id<Wire> getId(){return ID;}
    }
    static final Map<String,Artwork.Upload> uploads=new HashMap<>();
    static final Map<String,Integer> artRates=new HashMap<>();
    static Table table;
    static Path folder;
    static boolean dirty;
    static int ticks;static boolean refresh;
    static final Map<String,Delta.Cache> sent=new HashMap<>();
    static final Map<String,Integer> rates=new HashMap<>();
    static boolean gm(ServerPlayerEntity p){
        return !p.isSpectator()&&p.isAlive()&&p.getInventory().contains(stack->stack.isOf(Guide.DM));
    }
    static void roster(MinecraftServer s){
        var books=new HashSet<String>();var admins=new HashSet<String>();
        for(var p:s.getPlayerManager().getPlayerList()){
            if(gm(p)&&ServerPlayNetworking.canSend(p,Wire.ID))books.add(p.getUuidAsString());
            if(p.hasPermissionLevel(2)||s.isHost(p.getGameProfile()))admins.add(p.getUuidAsString());
        }
        var party=table.party;
        if(!books.equals(party.books)||!admins.equals(party.admins))refresh=true;
        party.books=books;party.admins=admins;
    }
    static void manual(ServerPlayerEntity p,net.minecraft.entity.Entity e){
        if(table==null||!gm(p)||!ServerPlayNetworking.canSend(p,Wire.ID))return;
        roster(p.getServer());handle(p,"?");
        if(e!=null){
            for(Actor a:table.actors.values())if(a.body.equals(e.getUuidAsString())&&e.getCommandTags().contains(Survival.TAG)){
                if(!table.party.controls(p.getUuidAsString(),a)){send(p,"E請選擇自己的召喚物");return;}
                if(March.cancel(p,a))return;
                send(p,"H"+a.id);return;
            }
        }
        send(p,"H");
    }
    static String dim(ServerPlayerEntity p){return p.getWorld().getRegistryKey().getValue().toString();}
    static Map<String,String> online(MinecraftServer s){
        Map<String,String> list=new LinkedHashMap<>();
        for(var p:s.getPlayerManager().getPlayerList())if(ServerPlayNetworking.canSend(p,Wire.ID))list.put(p.getUuidAsString(),p.getGameProfile().getName());
        return list;
    }
    static void send(ServerPlayerEntity p,String s){ServerPlayNetworking.send(p,new Wire(s));}
    static void sync(MinecraftServer s){
        if(table==null)return;roster(s);var users=online(s);
        for(var player:s.getPlayerManager().getPlayerList())Persona.reconcile(player,false);
        for(var p:s.getPlayerManager().getPlayerList()){
            String id=p.getUuidAsString();if(!users.containsKey(id))continue;
            View v=table.view(id,gm(p),users);
            var cache=sent.computeIfAbsent(id,k->new Delta.Cache());
            for(Actor a:v.actors)if(!a.skin.isEmpty()&&cache.skins.add(a.skin)&&table.skins.containsKey(a.skin))send(p,"S"+a.skin+table.skins.get(a.skin));
            send(p,cache.packet(v,table.party.lines(table.fresh,id,gm(p)),refresh));
            if(table.effect!=null&&(!(table.order.contains(table.effect.src())||Fights.elsewhere(table,table.effect.src()))||v.order.contains(table.effect.src()))&&table.actors.containsKey(table.effect.src())&&!table.party.apart(id,table.party.owner(table.actors.get(table.effect.src()))))send(p,"F"+G.toJson(table.effect));
        }
        table.effect=null;table.fresh.clear();
    }
    static void load(MinecraftServer s){
        ZoneServer.clear();March.reset();Survival.reset();folder=s.getSavePath(WorldSavePath.ROOT).resolve("startable");table=null;dirty=false;Persona.delayed.clear();sent.clear();rates.clear();RoleCard.claimed.clear();uploads.clear();artRates.clear();
        try{
            table=Storage.load(folder);
            if(table.party==null){table.enableParty();dirty=true;}
            if(table==null||table.actors==null||table.log==null)throw new IOException("Bad campaign");
        }catch(Exception e){table=null;System.err.println("MCVTT load failed; writes disabled: "+e);}
    }
    static void save(){
        if(table==null||!dirty)return;
        try{
            Storage.save(folder,table);
            dirty=false;
        }catch(IOException e){System.err.println("MCVTT save failed: "+e);}
    }
    static void handle(ServerPlayerEntity p,String data){
        MinecraftServer s=p.getServer();String id=p.getUuidAsString();
        if(table==null){send(p,"E讀取棋局失敗，已停止寫入。請檢查伺服器日誌");return;}
        if((data.startsWith("U")?artRates.merge(id,1,Integer::sum)>24:rates.merge(id,1,Integer::sum)>12)||data.length()>30000){send(p,"E操作太快或資料過大，請稍候再試");return;}
        roster(s);
        if(data.startsWith("Z")){ZoneServer.handle(p,data.substring(1));return;}
        if(data.equals("?")){
            var cache=sent.computeIfAbsent(id,k->new Delta.Cache());
            View v=table.view(id,gm(p),online(s));
            for(Actor a:v.actors)if(!a.skin.isEmpty()&&cache.skins.add(a.skin)&&table.skins.containsKey(a.skin))send(p,"S"+a.skin+table.skins.get(a.skin));
            send(p,cache.packet(v,List.of(),true));return;
        }
        long before=table.rev;String openAfter="";
        try(var fight=Fights.user(table,id)){
            Cmd cmd;

            User u=new User(id,p.getGameProfile().getName(),gm(p),dim(p),p.getBlockX(),p.getBlockY(),p.getBlockZ(),online(s));
            if(data.startsWith("P")){
                var a=table.actors.get(data.substring(1));
                check(a!=null&&!table.secret(a)&&Artwork.valid(a.portrait),"立繪目前不可見");
                byte[] raw=Artwork.read(folder,a.portrait);send(p,"P"+a.portrait+Base64.getEncoder().encodeToString(raw));return;
            }
            if(data.startsWith("U")){
                String[] f=data.substring(1).split(":",4);
                String key=table.bindable(u,f[0]);Actor a=table.actors.get(key);
                check(table.pending==null,"請先完成待裁定的動作");
                var upload=uploads.computeIfAbsent(id,k->new Artwork.Upload());
                byte[] raw=upload.append(key,Integer.parseInt(f[1]),Integer.parseInt(f[2]),f[3],a.portrait);
                if(raw==null)return;
                uploads.remove(id);
                cmd=new Cmd("portraitPut",table.rev,key,0,0,upload.side,0,Artwork.save(folder,raw),"");
            }else{
                cmd=G.fromJson(data,Cmd.class);
                check(!"portraitPut".equals(cmd.op()),"請使用立繪上傳介面");
            }
            if("album".equals(cmd.op())){CardAlbum.handle(p,cmd);return;}
            if(Set.of("trustDM","inviteDM","declineDM","blockDM","unblockDM","revokeDM").contains(cmd.op())){
                check(cmd.rev()==table.rev,"戰局已變更，請重新確認");
                table.party.change(table,u,cmd.op(),cmd.arg());
                dirty=true;refresh=true;record(p);sync(s);save();
                send(p,"E"+switch(cmd.op()){case "inviteDM"->"已送出邀請";case "trustDM"->"已同意主持，可隨時撤回";case "blockDM"->"已封鎖並撤銷授權";case "unblockDM"->"已解除封鎖，尚未授權";default->"已更新主持關係";});return;
            }
            if("exitHold".equals(cmd.op())){
                table.party.exitHold(table,u,cmd);dirty=true;record(p);sync(s);table.fresh.clear();return;
            }
            table.issuing=id;table.party.guard(table,u,cmd);
            if("march".equals(cmd.op())){March.start(p,cmd);return;}
            if(March.conflicts(u,cmd)&&!("opportunity".equals(cmd.op())&&Opportunity.waiting(table)))
                throw new IllegalArgumentException("怪物移動中，請稍候");
            if("summon".equals(cmd.op())){Survival.summon(p,cmd);return;}
            if("companion".equals(cmd.op())){
                check(p.isAlive()&&!p.isSpectator(),"請以存活角色施法");
                var ally=Summons.cast(table,u,cmd,a->Survival.place(p,a));
                dirty=true;Survival.locate(s);record(p);sync(s);send(p,"E已召喚 "+ally.name+" · B → 召喚物可指揮");return;
            }
            if("throw".equals(cmd.op())){
                var item=Die.ITEMS.get(cmd.index());
                check(item!=null&&!p.isSpectator()&&p.isAlive()&&(p.getMainHandStack().isOf(item)||p.getOffHandStack().isOf(item)),"請持有對應的骰子");
                check(cmd.mode()>=-1&&cmd.mode()<=1&&cmd.text()!=null&&cmd.text().length()<=48,"額外骰式錯誤");
                if(!cmd.text().isBlank())Formula.parse(cmd.text(),false);
                Thrown.start(p,cmd.index(),cmd.mode(),cmd.text(),table.zones.capture(cmd.arg(),ZoneServer.pos(p)));return;
            }
            if("dieGive".equals(cmd.op())){Die.issue(p,cmd.index());return;}
            if(RoleCard.manage(p,table,u,cmd)||Persona.handle(p,u,cmd))return;
            net.minecraft.item.ItemStack physical=null;
            boolean template="template".equals(cmd.op());
            boolean imported="cardImport".equals(cmd.op());
            boolean createAndBind=imported||"cardCreate".equals(cmd.op());
            if(template){
                check(u.gm()&&p.getInventory().getEmptySlot()>=0,"需為 DM 且背包有空格");
                Actor npc=prepare(cmd.text(),"",false);check(npc.npc,"請選怪物模板");
                cmd=new Cmd("import",cmd.rev(),"",0,0,0,0,cmd.text(),"");
            }
            if(createAndBind){
                physical=RoleCard.held(p,cmd.index());
                check(RoleCard.link(physical).isEmpty(),"請使用空白角色卡");
                cmd=new Cmd(imported?"myImport":"hero",cmd.rev(),cmd.actor(),cmd.x(),cmd.z(),0,0,cmd.text(),"");
            }
            if("cardAsk".equals(cmd.op())||"cardFork".equals(cmd.op())){
                physical=RoleCard.held(p,cmd.index());
                check(!cmd.actor().isBlank()&&RoleCard.link(physical).equals(cmd.actor()),"請手持這名角色的卡片");
            }
            if("cardAccept".equals(cmd.op())){
                var actor=table.actors.get(cmd.actor());
                check(actor!=null&&(u.gm()||u.id().equals(actor.owner))&&actor.requester.equals(cmd.arg()),"申請已變更");
                var target=s.getPlayerManager().getPlayer(UUID.fromString(cmd.arg()));
                check(target!=null&&CardAlbum.carries(target.getInventory(),actor.id),"申請人需在線且背包或角卡冊中仍持有這張卡");
            }
            if(Set.of("castLive","opportunity","enroll","beginLive").contains(cmd.op()))Survival.locate(s);
            if("start".equals(cmd.op()))throw new IllegalArgumentException("請改由世界頁開始已登記的先攻");
            if("use".equals(cmd.op())||"move".equals(cmd.op()))throw new IllegalArgumentException("請由角色卡在世界中使用");
            check(!Zones.retired(cmd.op()),"已移除桌面場景，請直接使用 Minecraft 世界");
            var beforeActor=table.actors.get(cmd.actor());
            if("joinCombat".equals(cmd.op())){Survival.locate(s);check(table.live.containsKey(cmd.actor()),"請先扮演或召喚");}
            if("recall".equals(cmd.op())){
                check(cmd.rev()==table.rev&&Summons.controls(beforeActor,id,gm(p))&&!table.secret(beforeActor)&&!beforeActor.body.isEmpty()&&table.pending==null&&!table.order.contains(cmd.actor()),"請先退出先攻並完成結算");
                var e=Survival.body(s,beforeActor);if(e!=null)e.discard();
                beforeActor.body="";beforeActor.enrolled=false;table.history.clear();table.rev++;dirty=true;table.fresh.clear();table.info("收回 "+beforeActor.name);record(p);sync(s);return;
            }
            if(("owner".equals(cmd.op())||"cardAccept".equals(cmd.op()))&&table.order.contains(cmd.actor()))throw new IllegalArgumentException("參戰期間請先退出先攻再交接");
            if(("remove".equals(cmd.op())||"hide".equals(cmd.op()))&&beforeActor!=null)check(beforeActor.body.isEmpty(),"請先收回怪物");
            table.apply(u,cmd);
            if(template){RoleCard.issue(p,table,false,table.actors.lastEntry().getKey());}


            if("portraitPut".equals(cmd.op()))send(p,"E已發布 · 立繪與版面已同步");
            if(createAndBind||"cardFork".equals(cmd.op())){
                var copy=table.actors.lastEntry().getValue();
                RoleCard.write(p,physical,copy.id);
                openAfter=copy.id;
            }
            if((cmd.op().equals("check")||cmd.op().equals("roll"))&&!table.fresh.isEmpty()&&table.fresh.getFirst().to().equals("blind")&&!u.gm())
                send(p,"E暗骰完成，結果僅主持人可見");
            if("look".equals(cmd.op()))send(p,"W"+cmd.actor());
        }catch(IOException io){send(p,"E立繪檔案無法讀寫，請檢查世界資料夾");return;
        }catch(RuntimeException bad){
            String msg=bad.getClass()==IllegalArgumentException.class?bad.getMessage():"請確認格式、數值與選取的角色";
            send(p,"E"+msg);
            if(msg!=null&&msg.contains("戰局已變更")){
                var cache=sent.computeIfAbsent(id,k->new Delta.Cache());
                send(p,cache.packet(table.view(id,gm(p),online(s)),List.of(),true));
            }
            return;
        }
        dirty=true;
        record(p);
        if(table.rev!=before){sync(s);if(!openAfter.isEmpty())send(p,"B"+openAfter);}
        else for(var other:s.getPlayerManager().getPlayerList()){
            if(!ServerPlayNetworking.canSend(other,Wire.ID))continue;
            var lines=table.party.lines(table.fresh,other.getUuidAsString(),gm(other));
            if(!lines.isEmpty())send(other,"L"+G.toJson(lines));
        }
    }
    static void record(ServerPlayerEntity p){
        if(!table.fresh.isEmpty())try{
            StringBuilder lines=new StringBuilder();for(Entry e:table.fresh)lines.append(G.toJson(e)).append('\n');
            Files.writeString(folder.resolve("events.jsonl"),lines,StandardOpenOption.CREATE,StandardOpenOption.APPEND);
        }catch(IOException e){if(p!=null)send(p,"E事件記錄寫入失敗");}
    }
    public void onInitialize(){
        RoleCard.register();Die.register();Guide.register();CardAlbum.register();
        net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents.modifyEntriesEvent(net.minecraft.registry.RegistryKey.of(net.minecraft.registry.RegistryKeys.ITEM_GROUP,Identifier.ofVanilla("tools_and_utilities"))).register(entries->{
            entries.add(RoleCard.ITEM);entries.add(CardAlbum.ITEM);entries.add(Guide.PLAYER);entries.add(Guide.DM);
            for(int n:Die.SIDES)entries.add(Die.ITEMS.get(n));
        });
        PayloadTypeRegistry.playC2S().register(Wire.ID,Wire.CODEC);
        PayloadTypeRegistry.playS2C().register(Wire.ID,Wire.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Wire.ID,(w,c)->c.server().execute(()->handle(c.player(),w.data())));
        ServerLifecycleEvents.SERVER_STARTED.register(Host::load);
        ServerLifecycleEvents.SERVER_STOPPING.register(s->{for(var p:s.getPlayerManager().getPlayerList())Survival.leave(p);save();});
        ServerEntityEvents.ENTITY_LOAD.register((e,w)->{
            if(e.getCommandTags().contains(Survival.TAG))w.getServer().execute(()->{
                if(table!=null&&table.actors.values().stream().noneMatch(a->e.getUuidAsString().equals(a.body)))e.discard();
            });
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(s->{Thrown.clear();save();table=null;});
        ServerTickEvents.END_SERVER_TICK.register(s->{
            if(table!=null){
                if(ticks%10==0)roster(s);
                if(!table.windows.isEmpty()){
                    for(String dm:List.copyOf(table.windows.keySet()))try(var seat=new Fights(table,dm)){
                        if(!dm.equals(table.party.lead)){table.windows.remove(dm);continue;}
                        if(Opportunity.pulse(table)){refresh=true;table.fresh.clear();}
                    }
                }
                March.tick(s);if(ticks%5==0)ZoneServer.update(s);
                if(ticks%20==0){
                    var events=new ArrayList<Entry>();
                    for(String dm:Fights.keys(table))try(var fight=new Fights(table,dm)){
                    if(table.party.presence(table)){
                        dirty=refresh=true;events.addAll(table.fresh);
                    }
                    if(table.pending!=null&&!table.party.holdingAction(table)){
                        var job=table.pending;
                        boolean vanished=job.judge.isEmpty()?job.outcomes.stream().anyMatch(r->r.waiting&&!online(s).containsKey(table.actors.get(r.target).owner)):
                            !table.party.books.contains(job.judge);
                        if(vanished){table.pending=null;table.history.clear();table.rev++;dirty=refresh=true;}
                    }
                    }
                    if(!events.isEmpty()){table.fresh.clear();table.fresh.addAll(events);record(null);}
                }
            }
            Thrown.tick(s);Persona.tick(s);Survival.tick(s);if(refresh){sync(s);refresh=false;}
            if(++ticks%20==0){
                for(var p:s.getPlayerManager().getPlayerList()){
                    var cache=sent.get(p.getUuidAsString());if(cache!=null&&cache.gm!=gm(p))refresh=true;
                }
                rates.clear();artRates.clear();save();
            }});
        ServerPlayConnectionEvents.JOIN.register((handler,sender,s)->{
            ServerPlayerEntity p=handler.player;sent.remove(p.getUuidAsString());
            if(table!=null&&table.dim.isEmpty()&&gm(p)){table.dim=dim(p);table.ox=p.getBlockX();table.oy=p.getBlockY();table.oz=p.getBlockZ();dirty=true;}
            if(table!=null&&ServerPlayNetworking.canSend(p,Wire.ID))RoleCard.issue(p,table,true,"");
            refresh=true;
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler,s)->{ZoneServer.leave(handler.player.getUuidAsString());Survival.leave(handler.player);if(table!=null)table.leave(handler.player.getUuidAsString());Persona.delayed.remove(handler.player.getUuidAsString());sent.remove(handler.player.getUuidAsString());uploads.remove(handler.player.getUuidAsString());refresh=true;});
    }
}
