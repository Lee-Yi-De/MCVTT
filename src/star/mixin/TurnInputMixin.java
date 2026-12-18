package star.mixin;
import net.minecraft.client.input.KeyboardInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(KeyboardInput.class)
abstract class TurnInputMixin {
    @Inject(method={"method_3129","tick"},at=@At("TAIL"),remap=false)
    private void mcvttStopInput(boolean slow,float multiplier,CallbackInfo ci){
        if(!star.Client.still())return;
        var input=(KeyboardInput)(Object)this;
        input.movementSideways=input.movementForward=0;
        if(!star.Client.canLift())input.jumping=false;
        input.pressingBack=input.pressingForward=input.pressingLeft=input.pressingRight=false;
    }
}
