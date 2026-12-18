package star.mixin;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(LivingEntityRenderer.class)
abstract class MonsterMixin {
    @Inject(method={"method_4054","render(Lnet/minecraft/entity/LivingEntity;FFLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V"},at=@At("HEAD"),cancellable=true,remap=false)
    private void mcvttMonster(LivingEntity mob,float yaw,float tick,MatrixStack matrices,VertexConsumerProvider buffers,int light,CallbackInfo ci){
        if(star.MonsterView.render(mob,yaw,tick,matrices,buffers,light))ci.cancel();
    }
}
