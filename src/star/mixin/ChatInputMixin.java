package star.mixin;
import net.minecraft.client.gui.screen.ChatScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(ChatScreen.class)
abstract class ChatInputMixin {
    @Inject(method={"method_44056","sendMessage"},at=@At("HEAD"),cancellable=true,remap=false)
    private void mcvttInput(String text,boolean history,CallbackInfo ci){
        if(star.NativeChat.route(text,history))ci.cancel();
    }
}
