package star;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.*;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.registry.*;
import net.minecraft.text.Text;
import net.minecraft.util.*;
import net.minecraft.world.World;
import java.util.function.Consumer;
import java.util.List;

final class Guide extends Item {
    static Consumer<List<String>> read=pages->{};
    final List<String> pages;
    Guide(List<String> pages){super(new Item.Settings().maxCount(1));this.pages=pages;}
    static final Guide PLAYER=new Guide(TutorialPages.PLAYER);
    static final Guide DM=new Guide(TutorialPages.DM);
    @Override public void appendTooltip(ItemStack stack,Item.TooltipContext ctx,List<Text> lines,TooltipType type){
        lines.add(Text.literal(this==DM?"對空氣按右鍵開啟主持選單，點「DM 教學」":"對空氣按右鍵，選一個主題看操作步驟").formatted(Formatting.GOLD));
        lines.add(Text.literal(this==DM?"手持右鍵點自己的怪物可直接指揮":"建角、收卡、發言、擲骰與戰鬥").formatted(Formatting.GRAY));
    }
    static void register(){
        net.fabricmc.fabric.api.event.player.UseEntityCallback.EVENT.register((player,world,hand,entity,hit)->{
            if(!player.getStackInHand(hand).isOf(DM)||player.isSpectator())return ActionResult.PASS;
            if(player instanceof net.minecraft.server.network.ServerPlayerEntity sp)Host.manual(sp,entity);
            return ActionResult.SUCCESS;
        });
        net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.register((player,world,hand,hit)->{
            if(!player.getStackInHand(hand).isOf(DM)||player.isSpectator())return ActionResult.PASS;
            if(player instanceof net.minecraft.server.network.ServerPlayerEntity sp)Host.manual(sp,null);
            return ActionResult.SUCCESS;
        });
        Registry.register(Registries.ITEM,Identifier.of("startable","player_guide"),PLAYER);
        Registry.register(Registries.ITEM,Identifier.of("startable","dm_guide"),DM);
    }
    public TypedActionResult<ItemStack> use(World w,PlayerEntity p,Hand h){
        if(this==DM){if(p instanceof net.minecraft.server.network.ServerPlayerEntity sp)Host.manual(sp,null);}
        else if(w.isClient)read.accept(pages);
        return TypedActionResult.success(p.getStackInHand(h),w.isClient);
    }
}
