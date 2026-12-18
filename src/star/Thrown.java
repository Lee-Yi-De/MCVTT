package star;
import java.util.*;
import java.nio.file.*;
import java.io.IOException;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.*;
import net.minecraft.util.shape.*;
import net.minecraft.sound.*;
import static star.Table.*;
import static star.Tumble.*;

final class Thrown {
    record Pose(double x,double y,double z,float qx,float qy,float qz,float qw,int face,boolean contact){
        Pose(Body b){this(b.x,b.y,b.z,b.rot.x,b.rot.y,b.rot.z,b.rot.w,b.done()?b.face:0,b.still>0||b.goal!=null||b.vy==0);}
    }
    record Frame(String id,String dim,int sides,Pose[] poses,int result,String name,String zone){}
    static final Map<UUID,Thrown> active=new HashMap<>();
    final String id=UUID.randomUUID().toString(),name,dim,playerId;
    final ServerWorld world;final Body[] bodies;final int sides;int age;
    final Zones.ThrowRoom room;
    final int mode;final String extraRoll;
    Thrown(ServerPlayerEntity p,int n,int choice,String extra,Zones.ThrowRoom room){
        this.room=room;
        playerId=p.getUuidAsString();mode=choice;extraRoll=extra;
        name=p.getGameProfile().getName();world=p.getServerWorld();dim=Host.dim(p);sides=n;
        bodies=new Body[(n==100?2:1)*(mode==0?1:2)];
        double dir=Math.toRadians(p.getYaw()),pitch=Math.toRadians(p.getPitch());
        for(int j=0;j<bodies.length;j++){
            double offset=(j-(bodies.length-1)*.5)*.51;
            double x=p.getX()+Math.cos(dir)*offset,y=p.getEyeY()-.17,z=p.getZ()+Math.sin(dir)*offset;
            double angle=dir-offset*.44+rng.nextDouble(-.025,.025),power=.18+.105*Math.cos(pitch)+rng.nextDouble(0,.045);
            bodies[j]=new Body(n==100?10:n,x,y,z,-Math.sin(angle)*power,.10-.18*Math.sin(pitch),Math.cos(angle)*power,rng);
        }
    }
    static Box bounds(double x,double y,double z){return new Box(x-R,y-R,z-R,x+R,y+R,z+R);}
    static void start(ServerPlayerEntity p,int sides,int mode,String extra,Zones.ThrowRoom room){
        if(active.containsKey(p.getUuid())||!ServerPlayNetworking.canSend(p,Host.Wire.ID))return;
        Thrown die=new Thrown(p,sides,mode,extra,room);
        for(Body b:die.bodies)if(!die.world.isSpaceEmpty(null,bounds(b.x,b.y,b.z))){
            Host.send(p,"E投擲空間不足，請離牆遠一些");return;
        }
        active.put(p.getUuid(),die);
        die.sound(p.getX(),p.getY(),p.getZ(),SoundEvents.ENTITY_SNOWBALL_THROW,.28f,1.42f);
    }
    Tumble.Delta clip(double x,double y,double z,double dx,double dy,double dz){
        var box=bounds(x,y,z);var obstacles=world.getBlockCollisions(null,box.stretch(dx,dy,dz));
        double sy=VoxelShapes.calculateMaxOffset(Direction.Axis.Y,box,obstacles,dy);
        box=box.offset(0,sy,0);double sx=VoxelShapes.calculateMaxOffset(Direction.Axis.X,box,obstacles,dx);
        double sz=VoxelShapes.calculateMaxOffset(Direction.Axis.Z,box.offset(sx,0,0),obstacles,dz);
        return new Tumble.Delta(sx,sy,sz);
    }
    boolean allowed(ServerPlayerEntity p){
        if(!ServerPlayNetworking.canSend(p,Host.Wire.ID))return false;
        var t=Host.table;String id=p.getUuidAsString();
        return room==null?!t.party.apart(playerId,id):room.reaches(t.zones,t.party,playerId,id,ZoneServer.pos(p));
    }
    void sound(double x,double y,double z,SoundEvent sound,float volume,float pitch){
        if(room==null){world.playSound(null,x,y,z,sound,SoundCategory.PLAYERS,volume,pitch);return;}
        for(var p:world.getPlayers()){
            double d=p.squaredDistanceTo(x,y,z);
            if(d<256&&allowed(p))p.playSoundToPlayer(sound,SoundCategory.PLAYERS,volume*(1-(float)Math.sqrt(d)/16),pitch);
        }
    }
    void broadcast(int result){
        Frame msg=new Frame(id,dim,sides,Arrays.stream(bodies).map(Pose::new).toArray(Pose[]::new),result,name,room==null?"":room.id());
        String data="T"+G.toJson(msg);
        for(var player:world.getPlayers())if(player.squaredDistanceTo(bodies[0].x,bodies[0].y,bodies[0].z)<48*48&&allowed(player))Host.send(player,data);
    }
    boolean update(MinecraftServer server){
        if(room!=null&&!Host.table.zones.all.containsKey(room.id()))return true;
        age++;
        for(var b:bodies){
            if(age>160||b.y<world.getBottomY()-1||!world.isChunkLoaded(BlockPos.ofFloored(b.x,b.y,b.z))){
                broadcast(-1);record(server,name+" 的 d"+sides+" 滾出場地，未計點，請重擲");return true;
            }
            b.step(this::clip);
            if(b.bounced)sound(b.x,b.y,b.z,SoundEvents.BLOCK_WOOD_HIT,.38f,1.55f);
        }
        if(Arrays.stream(bodies).anyMatch(b->!b.done())){broadcast(0);return false;}
        int result=sides==100?percent(bodies[0].face,bodies[1].face):bodies[0].face;
        String both="";
        if(mode!=0){
            int second=sides==100?percent(bodies[2].face,bodies[3].face):bodies[1].face;
            both=" ["+result+(mode>0?" ↑ ":" ↓ ")+second+"]";
            result=mode>0?Math.max(result,second):Math.min(result,second);
        }
        broadcast(result);
        var b=bodies[0];sound(b.x,b.y,b.z,SoundEvents.BLOCK_AMETHYST_BLOCK_HIT,.45f,1.28f);
        String extra=sides==100&&mode==0?" ["+(b.face%10)+"0 + "+(bodies[1].face%10)+"]":"";
        record(server,Adventure.plus(new Roll(result,name+" 投擲 d"+sides+both+extra+" ＝ "+result),extraRoll).desc());return true;
    }
    void record(MinecraftServer server,String text){
        if(room!=null){
            ZoneServer.deliver(server,playerId,room.origin(),room.settled(Host.table.zones,text));return;
        }
        Table t=Host.table;t.fresh.clear();t.say(2,playerId,"",text);Host.dirty=true;
        try{Files.writeString(Host.folder.resolve("events.jsonl"),G.toJson(t.fresh.getFirst())+"\n",StandardOpenOption.CREATE,StandardOpenOption.APPEND);}
        catch(IOException fail){System.err.println("MCVTT roll log: "+fail);}
        for(var p:server.getPlayerManager().getPlayerList())if(!t.party.apart(playerId,p.getUuidAsString())&&ServerPlayNetworking.canSend(p,Host.Wire.ID))Host.send(p,"L"+G.toJson(t.fresh));
        t.fresh.clear();
    }
    static void tick(MinecraftServer server){if(Host.table!=null)active.values().removeIf(die->die.update(server));}
    static void clear(){active.clear();}
}
