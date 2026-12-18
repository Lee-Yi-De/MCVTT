package star;
import java.util.*;
import net.minecraft.item.*;
import net.minecraft.registry.*;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.*;
import net.minecraft.world.World;
import net.minecraft.text.Text;
import net.minecraft.item.tooltip.TooltipType;
import net.fabricmc.fabric.api.event.player.*;
import static star.Table.*;

final class Die extends Item{
    static final int[] SIDES={4,6,8,10,12,20,100};
    static final int[] COLORS={0x75ebc6,0x8bd1ff,0xffb27e,0xb8a0ff,0xff8da9,0xffd871,0x94eeff};
    static final Map<Integer,Die> ITEMS=new LinkedHashMap<>();
    static int color(int n){for(int i=0;i<SIDES.length;i++)if(n==SIDES[i])return COLORS[i];return 0xffffff;}
    final int sides;
    Die(int sides){super(new Item.Settings().maxCount(1));this.sides=sides;}
    static void register(){
        for(int n:SIDES)ITEMS.put(n,Registry.register(Registries.ITEM,Identifier.of("startable","d"+n),new Die(n)));
        UseBlockCallback.EVENT.register((p,w,h,hit)->interact(p,h));
        UseEntityCallback.EVENT.register((p,w,h,e,hit)->interact(p,h));
    }
    static void issue(ServerPlayerEntity p,int n){
        Die die=ITEMS.get(n);check(die!=null,"不支援的骰子");
        var inv=p.getInventory();int slot=inv.getEmptySlot();
        for(int i=0;i<inv.size();i++)if(inv.getStack(i).isOf(die)){Host.send(p,"E已有 d"+n+" · 請查看背包第 "+(i+1)+" 格或副手");return;}
        check(slot>=0,"背包已滿，請先清出空格");
        inv.setStack(slot,new ItemStack(die));inv.markDirty();p.currentScreenHandler.sendContentUpdates();
        Host.send(p,"E已領 d"+n+" · 背包第 "+(slot+1)+" 格，手持右鍵公開投擲");
    }
    static java.util.function.IntConsumer prompt=n->{};
    static ActionResult interact(PlayerEntity p,Hand h){
        ItemStack held=p.getStackInHand(h);
        if(p.isSpectator()||!(held.getItem() instanceof Die die))return ActionResult.PASS;
        if(p.getWorld().isClient)prompt.accept(die.sides);
        return ActionResult.SUCCESS;
    }
    @Override public TypedActionResult<ItemStack> use(World world,PlayerEntity player,Hand hand){
        interact(player,hand);return TypedActionResult.success(player.getStackInHand(hand),world.isClient);
    }
    @Override public void appendTooltip(ItemStack stack,Item.TooltipContext c,List<Text> lines,TooltipType t){
        lines.add(Text.literal("右鍵投擲 · 落定後公開結果").formatted(Formatting.GOLD));
        if(sides==100)lines.add(Text.literal("百分骰 · 十位與個位，00 + 0 為 100").formatted(Formatting.AQUA));
    }
}
