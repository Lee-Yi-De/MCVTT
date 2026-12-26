package star.mixin;
import java.util.Map;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.world.GameRules;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import star.CardAlbum;

/** Only skip albums in vanilla's death drop pass. Q, trading and containers
 * remain vanilla, and vanilla's keepInventory path is left alone. */
@Mixin(PlayerEntity.class)
abstract class AlbumDeathMixin {
    @Unique private Map<Integer,ItemStack> mcvtt$heldBooks;
    @Inject(method={"method_16078","dropInventory"},at=@At("HEAD"),remap=false)
    private void mcvtt$beforeDrops(CallbackInfo ci){
        if((Object)this instanceof ServerPlayerEntity p&&!p.getWorld().getGameRules().getBoolean(GameRules.KEEP_INVENTORY))
            mcvtt$heldBooks=CardAlbum.detach(p.getInventory());
    }
    @Inject(method={"method_16078","dropInventory"},at=@At("RETURN"),remap=false)
    private void mcvtt$afterDrops(CallbackInfo ci){
        if(mcvtt$heldBooks!=null){
            CardAlbum.restore(((PlayerEntity)(Object)this).getInventory(),mcvtt$heldBooks);
            mcvtt$heldBooks=null;
        }
    }
}
