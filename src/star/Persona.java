package star;

import net.minecraft.entity.attribute.*;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Box;
import java.util.*;
import java.util.function.Function;
import static star.Table.*;
import static star.Host.*;

/** Server-side role sessions. No profile, UUID, base attribute or player NBT is replaced. */
public final class Persona {
    private static final Identifier BODY=Identifier.of("startable","card_size");
    static Function<UUID,String> clientName=k->null;
    static final Set<String> delayed=new HashSet<>();
    public static Text name(PlayerEntity p,Text vanilla){
        if(p.getGameProfile()==null)return null;
        String name;
        if(p.getWorld().isClient)name=clientName.apply(p.getUuid());
        else{
            if(table==null||!(p instanceof ServerPlayerEntity sp)||!table.playing.containsKey(p.getUuidAsString()))return null;
            Actor a=table.role(p.getUuidAsString(),gm(sp));
            name=a==null?null:label(a,p.getGameProfile().getName());
        }
        return name==null?null:Text.literal(name).setStyle(vanilla.getStyle());
    }
    static double multiplier(ServerPlayerEntity p){
        var attr=p.getAttributeInstance(EntityAttributes.GENERIC_SCALE);
        var current=attr==null?null:attr.getModifier(BODY);
        return current==null?1:1+current.value();
    }
    static boolean fits(ServerPlayerEntity p,double requested){
        double change=requested/multiplier(p);
        if(change<=1.00001)return true;
        double radius=p.getWidth()*change*.5;
        Box box=new Box(p.getX()-radius,p.getY()+.00001,p.getZ()-radius,
            p.getX()+radius,p.getY()+change*p.getHeight(),p.getZ()+radius);
        return p.getWorld().isSpaceEmpty(p,box);
    }
    static void scale(ServerPlayerEntity p,double requested){
        var attr=p.getAttributeInstance(EntityAttributes.GENERIC_SCALE);
        if(attr==null)return;
        String id=p.getUuidAsString();
        if(Math.abs(multiplier(p)-requested)<.00001){delayed.remove(id);return;}
        if(!fits(p,requested)){
            if(delayed.add(id))send(p,"E空間不足，移到開闊處後會自動調整身高");
            return;
        }
        delayed.remove(id);attr.removeModifier(BODY);
        if(requested!=1)attr.addTemporaryModifier(new EntityAttributeModifier(BODY,requested-1,EntityAttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        p.calculateDimensions();
    }
    static User user(ServerPlayerEntity p,Map<String,String> users){
        return new User(p.getUuidAsString(),p.getGameProfile().getName(),gm(p),dim(p),p.getBlockX(),p.getBlockY(),p.getBlockZ(),users);
    }
    static boolean handle(ServerPlayerEntity p,User u,Cmd q){
        String id=u.id();Actor a=table.actors.get(q.actor());
        switch(q.op()){
            case "play","playPack" -> {
                check(q.rev()==table.rev&&a!=null&&!table.secret(a),"角卡已變更，請重新開啟");
                check(!p.isSpectator()&&p.isAlive(),"請在可行動時扮演");
                String held;
                if(q.op().equals("playPack")){
                    check(a.owner.equals(id)&&!a.npc&&p.getInventory().contains(stack->a.id.equals(RoleCard.link(stack))),"請將自己的實體角卡放在背包");
                    held=a.id;
                }else held=RoleCard.link(RoleCard.held(p,q.index()));
                check(fits(p,factor(a.stature)),"空間不夠，請到開闊處再扮演");
                table.play(u,q.actor(),held);scale(p,factor(a.stature));
                sync(p.getServer());send(p,"R"+a.id);
            }
            case "unplay" -> {
                check(Survival.combatant(id)==null,"請先退出先攻");table.leave(id);scale(p,1);sync(p.getServer());
                send(p,delayed.contains(id)?"E已恢復本人，移至開闊處即可恢復身高":"E已恢復本人");
            }
            case "look" -> {
                for(var other:p.getServer().getPlayerManager().getPlayerList())
                    if(q.actor().equals(table.playing.get(other.getUuidAsString())))
                        check(fits(other,factor(q.index())),"角色周圍不夠高或不夠寬，請移至空地再儲存");
                return false;
            }
            default -> {return false;}
        }
        return true;
    }
    static boolean reconcile(ServerPlayerEntity p,boolean inventory){
        String id=p.getUuidAsString();
        boolean was=table.playing.containsKey(id);
        if(!was&&!delayed.contains(id))return false;
        Actor a=table.role(id,gm(p));
        if(was&&(a==null||!p.isAlive()||p.isSpectator()||
            inventory&&Survival.combatant(id)==null&&!p.getInventory().contains(s->a.id.equals(RoleCard.link(s))))){
            table.leave(id);scale(p,1);send(p,"E角色或角卡已不可用，結束扮演");return true;
        }
        scale(p,a==null?1:factor(a.stature));return false;
    }
    static void tick(MinecraftServer server){
        if(table==null||ticks%5!=0||table.playing.isEmpty()&&delayed.isEmpty())return;
        for(var p:server.getPlayerManager().getPlayerList())if(reconcile(p,ticks%20==0))refresh=true;
    }
}
