package star.mixin;
import net.minecraft.client.gui.hud.ChatHud;
import net.minecraft.client.gui.DrawContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import star.ZoneChat;
@Mixin(ChatHud.class)
abstract class ZoneHudMixin {
    @Inject(method={"method_1805","render"},at=@At("HEAD"),cancellable=true,remap=false)
    private void mcvttRegion(DrawContext g,int tick,int x,int y,boolean focused,CallbackInfo ci){
        ChatHud h=ZoneChat.alternate((ChatHud)(Object)this);
        if(h!=null){h.render(g,tick,x,y,focused);ci.cancel();}
    }
    @Inject(method={"method_1802","scroll"},at=@At("HEAD"),cancellable=true,remap=false)
    private void mcvttScroll(int delta,CallbackInfo ci){
        ChatHud h=ZoneChat.alternate((ChatHud)(Object)this);
        if(h!=null){h.scroll(delta);ci.cancel();}
    }
    @Inject(method={"method_1820","resetScroll"},at=@At("HEAD"),remap=false)
    private void mcvttTop(CallbackInfo ci){
        ChatHud h=ZoneChat.alternate((ChatHud)(Object)this);if(h!=null)h.resetScroll();
    }
    @Inject(method={"method_1808","clear"},at=@At("HEAD"),remap=false)
    private void mcvttClear(boolean history,CallbackInfo ci){ZoneChat.wipe((ChatHud)(Object)this);}
    @Inject(method={"method_1816","getTextStyleAt"},at=@At("HEAD"),cancellable=true,remap=false)
    private void mcvttStyle(double x,double y,CallbackInfoReturnable<net.minecraft.text.Style> ci){
        if(ZoneChat.alternate((ChatHud)(Object)this)!=null)ci.setReturnValue(null);
    }
    @Inject(method={"method_44723","getIndicatorAt"},at=@At("HEAD"),cancellable=true,remap=false)
    private void mcvttIndicator(double x,double y,CallbackInfoReturnable<net.minecraft.client.gui.hud.MessageIndicator> ci){
        if(ZoneChat.alternate((ChatHud)(Object)this)!=null)ci.setReturnValue(null);
    }
    @Inject(method={"method_27146","mouseClicked"},at=@At("HEAD"),cancellable=true,remap=false)
    private void mcvttMouse(double x,double y,CallbackInfoReturnable<Boolean> ci){
        if(ZoneChat.alternate((ChatHud)(Object)this)!=null)ci.setReturnValue(false);
    }
}
