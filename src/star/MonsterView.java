package star;
import java.util.*;
import com.mojang.authlib.GameProfile;
import net.minecraft.client.network.OtherClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.SkinTextures;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.player.PlayerModelPart;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import static star.Client.*;
import static star.Table.*;

public final class MonsterView {
    static final Map<String,Actor> linked=new HashMap<>();
    static final Map<String,String> forms=new HashMap<>();
    static final Map<String,Puppet> puppets=new HashMap<>();
    static final Map<String,Identifier> outfits=new HashMap<>();
    static void clear(){
        linked.clear();forms.clear();puppets.clear();
        for(var texture:outfits.values())mc().getTextureManager().destroyTexture(texture);
        outfits.clear();
    }
    static void index(){
        linked.clear();forms.clear();
        for(Actor a:view.actors)if(a.npc&&!a.body.isEmpty()){linked.put(a.body,a);forms.put(a.body,MonsterStyle.form(a.name));}
        puppets.keySet().retainAll(linked.keySet());
    }
    static Identifier costume(String form){
        return outfits.computeIfAbsent(form,k->Wardrobe.texture(MonsterStyle.paint(k)));
    }
    static class Puppet extends OtherClientPlayerEntity {
        Identifier skin;
        boolean slim;
        Text label=Text.empty();
        int lastTick=-1;
        Puppet(){super(mc().world,new GameProfile(UUID.randomUUID(),"MCVTT_NPC"));}
        @Override public SkinTextures getSkinTextures(){return skin==null?super.getSkinTextures():Wardrobe.model(skin,slim);}
        @Override public Text getDisplayName(){return label;}
        @Override public boolean isPartVisible(PlayerModelPart part){return part!=PlayerModelPart.CAPE;}
        void follow(LivingEntity e,Actor a){
            if(lastTick!=e.age){
                float stride=(float)Math.min(1,Math.hypot(e.getX()-e.prevX,e.getZ()-e.prevZ)*4);
                limbAnimator.updateLimbs(stride,.45f);lastTick=e.age;
            }
            age=e.age;setPosition(e.getPos());prevX=e.prevX;prevY=e.prevY;prevZ=e.prevZ;
            bodyYaw=e.bodyYaw;prevBodyYaw=e.prevBodyYaw;headYaw=e.headYaw;prevHeadYaw=e.prevHeadYaw;
            setPitch(e.getPitch());prevPitch=e.prevPitch;setYaw(e.getYaw());prevYaw=e.prevYaw;
            label=e.hasCustomName()?e.getCustomName():Text.literal(a.title());setCustomNameVisible(true);
        }
    }
    public static boolean render(LivingEntity mob,float yaw,float tick,MatrixStack matrices,VertexConsumerProvider buffers,int light){
        if(!(mob instanceof MobEntity)||linked.isEmpty()||mob.isInvisible()||mc().world!=mob.getWorld())return false;
        Actor a=linked.get(mob.getUuidAsString());if(a==null)return false;
        Identifier tex=textures.get(a.skin);boolean custom=tex!=null;
        if(!custom){
            String form=forms.get(a.body);
            if(!MonsterStyle.outfit(form))return false;
            tex=costume(form);
        }
        Puppet proxy=puppets.get(a.body);
        if(proxy==null||proxy.getWorld()!=mob.getWorld()){proxy=new Puppet();puppets.put(a.body,proxy);}
        proxy.skin=tex;proxy.slim=custom&&a.slim;proxy.follow(mob,a);
        matrices.push();
        try{
            float scale=(float)factor(a.stature);
            matrices.scale(scale,scale,scale);
            mc().getEntityRenderDispatcher().getRenderer(proxy).render(proxy,yaw,tick,matrices,buffers,light);
        }finally{matrices.pop();}
        return true;
    }
}
