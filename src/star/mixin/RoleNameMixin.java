package star.mixin;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PlayerEntity.class)
abstract class RoleNameMixin {
    @Inject(method={"method_5476","getDisplayName"},at=@At("RETURN"),cancellable=true,remap=false)
    private void starTableName(CallbackInfoReturnable<Text> out){
        Text label=star.Persona.name((PlayerEntity)(Object)this,out.getReturnValue());
        if(label!=null)out.setReturnValue(label);
    }
}
