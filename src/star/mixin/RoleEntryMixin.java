package star.mixin;

import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.util.SkinTextures;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PlayerListEntry.class)
abstract class RoleEntryMixin {
    @Inject(method={"method_52810","getSkinTextures"},at=@At("HEAD"),cancellable=true,remap=false)
    private void starTableTexture(CallbackInfoReturnable<SkinTextures> out){
        var skin=star.Wardrobe.skin(((PlayerListEntry)(Object)this).getProfile().getId());
        if(skin!=null)out.setReturnValue(skin);
    }
    @Inject(method={"method_2971","getDisplayName"},at=@At("HEAD"),cancellable=true,remap=false)
    private void starTableTab(CallbackInfoReturnable<Text> out){
        var name=star.Wardrobe.tab(((PlayerListEntry)(Object)this).getProfile());
        if(name!=null)out.setReturnValue(name);
    }
}
