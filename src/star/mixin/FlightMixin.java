package star.mixin;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(PlayerEntity.class)
abstract class FlightMixin {
    @Inject(method={"method_5652","writeCustomDataToNbt"},at=@At("TAIL"),remap=false)
    private void mcvttSaveFlight(NbtCompound tag,CallbackInfo ci){
        PlayerEntity p=(PlayerEntity)(Object)this;
        if(!p.getWorld().isClient&&!p.isCreative()&&!p.isSpectator()&&star.Survival.loaned(p.getUuid())){
            NbtCompound abilities=tag.getCompound("abilities");
            abilities.putBoolean("mayfly",false);abilities.putBoolean("flying",false);
        }
    }
}
