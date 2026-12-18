package star.mixin;
import net.minecraft.client.gui.hud.ChatHud;
import net.minecraft.client.gui.hud.ChatHudLine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(ChatHud.class)
abstract class ChatLinesMixin {
    @Inject(method={"method_1815","addVisibleMessage"},at=@At("HEAD"),cancellable=true,remap=false)
    private void mcvttLines(ChatHudLine line,CallbackInfo ci){
        if(star.NativeChat.hidden(line))ci.cancel();
    }
}
