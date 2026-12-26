package star;

import java.util.*;
import net.minecraft.entity.*;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.math.*;
import net.minecraft.util.hit.*;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import static star.Table.*;
import static star.Host.*;
import static star.Adventure.*;

/** Only volunteered combatants are constrained. Never move a player to a campaign anchor. */
public final class Survival {
    static final String TAG="mcvtt_summon_v9";
    static final Set<UUID> granted=new HashSet<>();
    record Anchor(String dim,String id,Vec3d pose){}
    static final Map<UUID,Anchor> anchors=new HashMap<>();
    static final Map<UUID,Nearby> previous=new HashMap<>();
    record Nearby(Map<String,Spot> spots,String actor,boolean frozen,boolean canLift,int left,String movement,int pause){}
    static void reset(){anchors.clear();previous.clear();granted.clear();}
    public static boolean loaned(UUID id){return granted.contains(id);}
    static void flight(ServerPlayerEntity p,boolean allow){
        var b=p.getAbilities();var id=p.getUuid();
        if(p.isCreative()||p.isSpectator()){granted.remove(id);return;}
        if(allow&&!b.allowFlying){b.allowFlying=true;granted.add(id);p.sendAbilitiesUpdate();}
        if(!allow&&granted.remove(id)){
            if(b.flying&&!p.isOnGround()&&p.isAlive())p.addStatusEffect(new net.minecraft.entity.effect.StatusEffectInstance(net.minecraft.entity.effect.StatusEffects.SLOW_FALLING,200,0,false,false));
            b.flying=false;b.allowFlying=false;p.fallDistance=0;p.sendAbilitiesUpdate();
        }
    }
    static void leave(ServerPlayerEntity p){
        anchors.remove(p.getUuid());previous.remove(p.getUuid());flight(p,false);
    }
    static Spot cell(String dim,Vec3d pos){return new Spot(dim,MathHelper.floor(pos.x),MathHelper.floor(pos.y),MathHelper.floor(pos.z));}
    static Spot spot(Entity p){return new Spot(p.getWorld().getRegistryKey().getValue().toString(),p.getBlockX(),p.getBlockY(),p.getBlockZ());}
    static Entity body(MinecraftServer s,Actor a){
        if(a.body.isEmpty())return null;
        UUID id=UUID.fromString(a.body);
        for(var w:s.getWorlds()){
            var e=w.getEntity(id);
            if(e!=null&&e.isAlive()&&e.getCommandTags().contains(TAG))return e;
        }
        return null;
    }
    static void locate(MinecraftServer server){
        table.live.clear();
        if(table.lastSummons==null)table.lastSummons=new HashMap<>();
        if(!table.lastSummons.isEmpty()){
            var bodies=new HashSet<String>();
            for(var a:table.actors.values())if(!a.body.isEmpty())bodies.add(a.body);
            if(table.lastSummons.keySet().retainAll(bodies))dirty=true;
        }
        for(var p:server.getPlayerManager().getPlayerList()){
            Actor a=table.role(p.getUuidAsString(),gm(p));
            if(a!=null&&p.isAlive()&&!p.isSpectator())table.live.put(a.id,spot(p));
        }
        for(Actor a:table.actors.values())if(!a.body.isEmpty()&&!table.secret(a)){
            Entity e=body(server,a);if(e==null)continue;
            var location=spot(e);table.live.put(a.id,location);
            if(!location.equals(table.lastSummons.put(a.body,location)))dirty=true;
            String tag=a.name+" · "+a.hp+"/"+a.max;
            if(e.getCustomName()==null||!e.getCustomName().getString().equals(tag))e.setCustomName(Text.literal(tag));
        }
    }
    static EntityType<? extends MobEntity> modelFor(String name){
        return switch(MonsterStyle.form(name)){
            case "wolf" -> EntityType.WOLF;
            case "spider" -> EntityType.SPIDER;
            case "skeleton" -> EntityType.SKELETON;
            case "bear" -> EntityType.POLAR_BEAR;
            case "zombie" -> EntityType.ZOMBIE;
            case "horse" -> EntityType.HORSE;
            case "rabbit" -> EntityType.RABBIT;
            case "fox" -> EntityType.FOX;
            case "pig" -> EntityType.PIG;
            case "goat" -> EntityType.GOAT;
            case "bat" -> EntityType.BAT;
            default -> EntityType.VILLAGER;
        };
    }
    static void summon(ServerPlayerEntity p,Cmd q){
        Actor a=table.actors.get(q.actor());
        check(q.rev()==table.rev,"角色資料已變更，請再試一次");
        check(Summons.controls(a,p.getUuidAsString(),gm(p))&&(table.party==null||table.party.controls(p.getUuidAsString(),a))&&!table.secret(a)&&RoleCard.link(RoleCard.held(p,q.index())).equals(a.id),"請手持自己的夥伴卡，其他怪物需要 DM 手冊與授權");
        check(p.isAlive()&&!p.isSpectator()&&table.pending==null&&!table.playing.containsValue(a.id),"請先完成裁定或結束扮演");
        check(!table.order.contains(a.id),"參戰怪物請用城主手冊的移動，不能直接移位");
        boolean fresh=a.body.isEmpty();
        place(p,a);table.history.clear();
        table.fresh.clear();table.info((fresh?"召喚 ":"移動 ")+a.name);
        table.rev++;dirty=true;locate(p.getServer());record(p);sync(p.getServer());
    }
    static void place(ServerPlayerEntity p,Actor a){
        var world=p.getServerWorld();
        HitResult hit=p.raycast(12,1f,false);
        check(hit.getType()==HitResult.Type.BLOCK,"請對準 12 格內的方塊表面");
        var block=(BlockHitResult)hit;
        BlockPos pos=block.getBlockPos().offset(block.getSide());
        check(world.getWorldBorder().contains(pos)&&!world.isOutOfHeightLimit(pos),"超出世界範圍");
        var existing=body(p.getServer(),a);
        check(a.body.isEmpty()||existing!=null&&existing.getWorld()==world,"原怪物不在此維度或區塊尚未載入，請先到原地收回");
        EntityType<? extends MobEntity> type=modelFor(a.name);
        MobEntity e=existing instanceof MobEntity m?m:type.create(world);
        check(e!=null,"此處無法生成怪物");
        var size=e.getAttributeInstance(net.minecraft.entity.attribute.EntityAttributes.GENERIC_SCALE);
        if(size!=null)size.setBaseValue(factor(a.stature));
        Vec3d target=Vec3d.ofBottomCenter(pos);
        check(world.isSpaceEmpty(e,e.getBoundingBox().offset(target.subtract(e.getPos()))),"上方或周圍空間不足");
        e.refreshPositionAndAngles(target.x,target.y,target.z,p.getYaw()+180,0);
        e.setAiDisabled(true);e.setPersistent();e.setSilent(true);e.setInvulnerable(true);e.setNoGravity(true);
        e.setCustomName(Text.literal(a.name));e.setCustomNameVisible(true);e.addCommandTag(TAG);
        if(existing==null){
            // ENTITY_LOAD can run synchronously inside spawnEntity. Publish the
            // binding first or the orphan cleanup will delete this new mob.
            String previous=a.body;
            a.body=e.getUuidAsString();
            try{
                check(world.spawnEntity(e)&&!e.isRemoved()&&e.isAlive(),"生成失敗，請確認落點後重試");
            }catch(RuntimeException failure){
                a.body=previous;
                if(!e.isRemoved())e.discard();
                throw failure;
            }
        }
    }
    static Actor combatant(String user){
        for(Actor a:table.actors.values())if(user.equals(a.pilot)&&
            (table.order.contains(a.id)||table.others.values().stream().anyMatch(s->s.order.contains(a.id))))return a;
        return null;
    }
    static void tick(MinecraftServer s){
        if(table==null)return;
        boolean update=ticks%4==0;
        if(update)locate(s);
        var outgoing=new LinkedHashMap<ServerPlayerEntity,Nearby>();
        for(var p:s.getPlayerManager().getPlayerList()){
            String id=p.getUuidAsString();UUID key=p.getUuid();
            Actor locked=combatant(id);
            try(var fight=locked==null?null:Fights.user(table,id)){
            Actor a=table.role(id,gm(p));
            boolean active=!p.isSpectator()&&p.isAlive();
            if(locked!=null&&a==null&&active&&(id.equals(locked.owner)||gm(p)&&locked.owner.isEmpty())){
                table.playing.put(id,locked.id);a=locked;refresh=true;
            }
            flight(p,active&&a!=null&&a.fly>0);
            boolean fly=p.getAbilities().flying,swim=p.isTouchingWater()&&!fly,climb=p.isClimbing()&&!fly&&!swim;
            Actor b=locked!=null?locked:a;
            double budget=b==null?0:allowance(b,fly,swim,climb);
            boolean freeze=false,lift=false;
            if(active&&locked!=null){
                if(p.hasVehicle())p.stopRiding();
                Anchor last=anchors.get(key);
                if(last==null||!last.dim.equals(dim(p))||!last.id.equals(b.id))last=new Anchor(dim(p),b.id,p.getPos());
                var next=p.getPos();var delta=next.subtract(last.pose);
                boolean turn=b.id.equals(table.current())&&table.pending==null&&!table.party.held()&&!Opportunity.waiting(table);
                if(delta.lengthSquared()>1e-10){
                    var step=limitStep(b,turn,delta.x,delta.y,delta.z,fly,swim,climb);
                    // Detect only a legal, short step, before the destination is accepted.
                    if(turn&&Opportunity.enabled(table)&&p.hurtTime==0&&delta.lengthSquared()<=2.25&&
                        (fly||swim||climb||p.isOnGround())&&step.spent()>0){
                        var from=cell(last.dim,last.pose);
                        var to=cell(last.dim,last.pose.add(step.dx(),step.dy(),step.dz()));
                        if(Opportunity.step(table,b,from,to)){
                            turn=false;refresh=true;table.fresh.clear();table.live.put(b.id,from);
                            step=new Step(0,0,0,0,true);
                        }
                    }
                    double spent=step.spent();
                    if(step.clipped()){
                        var back=last.pose.add(step.dx(),step.dy(),step.dz());
                        if(!p.getWorld().isSpaceEmpty(p,p.getBoundingBox().offset(back.subtract(next)))){
                            back=last.pose;spent=0;
                        }
                        var v=p.getVelocity();
                        p.setVelocity(0,!fly&&!swim&&!climb?Math.min(0,v.y):0,0);
                        p.networkHandler.requestTeleport(back.x,back.y,back.z,p.getYaw(),p.getPitch());
                        next=back;
                    }
                    if(spent>0){b.travel+=spent;dirty=true;}
                    last=new Anchor(dim(p),b.id,next);
                    if(update&&table.live.containsKey(b.id))table.live.put(b.id,spot(p));
                }
                freeze=!canMove(b,turn,.0001,budget);
                lift=!fly&&canMove(b,turn,.0001,allowance(b,true,false,false));
                anchors.put(key,last);
            }else anchors.remove(key);
            if(ticks%4!=0||!ServerPlayNetworking.canSend(p,Wire.ID))continue;
            int left=b==null?0:(int)Math.ceil(Math.max(0,(budget-b.travel)*5-1e-6));
            outgoing.put(p,new Nearby(Map.of(),b==null?"":b.id,freeze,lift,left,fly?"飛行":swim?"游泳":climb?"攀爬":"步行",locked==null?0:table.party.seconds()));
            }
        }
        outgoing.forEach((p,status)->{
            var near=new LinkedHashMap<String,Spot>();Spot home=spot(p);
            table.live.forEach((k,v)->{if(home.distance(v)<=160)near.put(k,v);});
            var packet=new Nearby(near,status.actor,status.frozen,status.canLift,status.left,status.movement,status.pause);
            if(!packet.equals(previous.put(p.getUuid(),packet)))send(p,"Y"+G.toJson(packet));
        });
    }
}
